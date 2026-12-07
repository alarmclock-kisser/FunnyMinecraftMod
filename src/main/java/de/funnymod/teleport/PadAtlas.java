package de.funnymod.teleport;

import com.mojang.serialization.Codec;
import de.funnymod.FunnyMod;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import java.util.*;

/** World-owned index and 16x16 map tiles. Looking at the atlas never generates chunks. */
final class PadAtlas {
    private static final AttachmentType<List<Long>> PADS = AttachmentRegistry.createPersistent(FunnyMod.id("teleporters"),Codec.LONG.listOf());
    static final int NAME_LIMIT=40;
    private static final AttachmentType<Map<String,String>> NAMES = AttachmentRegistry.createPersistent(FunnyMod.id("teleporter_names"),Codec.unboundedMap(Codec.STRING,Codec.string(1,NAME_LIMIT)));
    private static final AttachmentType<Map<String,String>> TILES = AttachmentRegistry.createPersistent(FunnyMod.id("teleporter_terrain"),Codec.unboundedMap(Codec.STRING,Codec.STRING));
    static void initialize() {}
    static List<Long> pads(ServerLevel world) { return world.getAttachedOrElse(PADS,List.of()); }
    static void change(ServerLevel world, BlockPos pos, boolean add) {
        var list = new ArrayList<>(pads(world)); Long key=pos.asLong();
        if (add ? !list.contains(key) && list.add(key) : list.remove(key)) world.setAttached(PADS,List.copyOf(list));
        if (!add) rename(world,pos,"");
    }
    static String coordinates(BlockPos pos){return pos.getX()+", "+pos.getY()+", "+pos.getZ();}
    static String name(ServerLevel world,BlockPos pos){return world.getAttachedOrElse(NAMES,Map.of()).getOrDefault(Long.toString(pos.asLong()),coordinates(pos));}
    static void rename(ServerLevel world,BlockPos pos,String value){
        String key=Long.toString(pos.asLong());var old=world.getAttachedOrElse(NAMES,Map.of());
        if(value.isBlank() || value.equals(coordinates(pos)))value=null;
        if(Objects.equals(value,old.get(key)))return;
        var names=new HashMap<>(old);if(value==null)names.remove(key);else names.put(key,value);
        if(names.isEmpty())world.removeAttached(NAMES);else world.setAttached(NAMES,Map.copyOf(names));
    }
    private static String key(int x,int z) { return x+":"+z; }
    static void record(ServerLevel world, BlockPos pos) {
        var old = world.getAttachedOrElse(TILES,Map.of()); var tiles=new HashMap<>(old);
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            int x=(pos.getX()>>4)+dx,z=(pos.getZ()>>4)+dz;
            var chunk=world.getChunkSource().getChunkNow(x,z); if(chunk==null) continue;
            var bytes=new byte[256]; for(int i=0;i<256;i++) bytes[i]=sample(world,chunk,x*16+(i&15),z*16+(i>>4));
            tiles.put(key(x,z),Base64.getEncoder().encodeToString(bytes));
        }
        if (!tiles.equals(old)) world.setAttached(TILES,Map.copyOf(tiles));
    }
    private static byte sample(ServerLevel world, LevelChunk chunk, int x,int z) {
        int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15);
        var at=new BlockPos.MutableBlockPos();
        while(y>=world.getMinY()) {
            at.set(x,y,z); var color=chunk.getBlockState(at).getMapColor(world,at);
            if(color!=MapColor.NONE) {
                int north=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,Math.max(0,(z&15)-1));
                return color.getPackedId(y>north?MapColor.Brightness.HIGH:y<north?MapColor.Brightness.LOW:MapColor.Brightness.NORMAL);
            }
            y--;
        }
        return 0;
    }
    static final class View {
        final ServerLevel world; final Map<String,String> saved; final Map<String,byte[]> decoded=new HashMap<>();
        View(ServerLevel world){this.world=world; saved=world.getAttachedOrElse(TILES,Map.of());}
        int rgb(int x,int z){
            int cx=x>>4,cz=z>>4; var chunk=world.getChunkSource().getChunkNow(cx,cz); int pixel;
            if(chunk!=null) pixel=sample(world,chunk,x,z)&255;
            else {var key=key(cx,cz); var bytes=decoded.computeIfAbsent(key,k->saved.containsKey(k)?Base64.getDecoder().decode(saved.get(k)):new byte[0]);
                if(bytes.length!=256) return 0x34383e; pixel=bytes[(x&15)+(z&15)*16]&255;}
            return pixel==0?0x15233a:MapColor.getColorFromPackedId(pixel)&0xffffff;
        }
    }
}
