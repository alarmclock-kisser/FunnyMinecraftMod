package de.funnymod.teleport;

import com.mojang.serialization.Codec;
import de.funnymod.FunnyMod;
import de.funnymod.abyss.AbyssChunkGenerator;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
    /** Tracks which 16x16 chunks the player has actually visited (for discovered area overlay) */
    private static final AttachmentType<List<Long>> VISITED_CHUNKS = AttachmentRegistry.createPersistent(FunnyMod.id("visited_chunks"),Codec.LONG.listOf());
    private static final int MAX_SAMPLES_PER_TICK=64;
    private static final ArrayDeque<TileCapture> PENDING_TILES=new ArrayDeque<>();
    private static final Set<TileAddress> QUEUED_TILES=new HashSet<>();
    private record TileAddress(ServerLevel world,int x,int z) {}
    private static final class TileCapture {
        final TileAddress address; final byte[] colors=new byte[256]; int cursor;
        TileCapture(TileAddress address){this.address=address;}
    }
    static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(PadAtlas::captureTiles);
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{PENDING_TILES.clear();QUEUED_TILES.clear();});
    }
    static List<Long> pads(ServerLevel world) { return world.getAttachedOrElse(PADS,List.of()); }
    static void change(ServerLevel world, BlockPos pos, boolean add) {
        var list = new ArrayList<>(pads(world)); Long key=pos.asLong();
        if (add ? !list.contains(key) && list.add(key) : list.remove(key)) world.setAttached(PADS,List.copyOf(list));
        if (!add) rename(world,pos,"");
    }
    
    /** Track which chunks the player has visited for discovered area overlay */
    static void trackVisited(ServerLevel world, ServerPlayer player) {
        // Only track if player is in a valid state
        if (!player.isAlive() || player.isSpectator()) return;
        
        // CRITICAL: For MultiWorld levels, we need to use the actual level object
        var visited = new ArrayList<>(world.getAttachedOrElse(VISITED_CHUNKS, List.of()));
        int chunkX = player.getBlockX() >> 4;
        int chunkZ = player.getBlockZ() >> 4;
        long chunkKey = ((long)chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
        
        // Log first few visits for debugging
        if (visited.isEmpty() && chunkX != 0 && chunkZ != 0) {
            FunnyMod.LOGGER.info("[PadAtlas] Tracking first chunk visit in {}: chunk={}:{}", 
                world.dimension().identifier(), chunkX, chunkZ);
        }
        
        if (!visited.contains(chunkKey)) {
            visited.add(chunkKey);
            // Limit to prevent unbounded growth (keep last 10000 chunks)
            if (visited.size() > 10000) {
                visited = new ArrayList<>(visited.subList(visited.size() - 10000, visited.size()));
            }
            world.setAttached(VISITED_CHUNKS, List.copyOf(visited));
            
            // Log every 100th chunk for debugging
            if (visited.size() % 100 == 0) {
                FunnyMod.LOGGER.info("[PadAtlas] Tracked {} chunks in {} (latest: {}:{})", 
                    visited.size(), world.dimension().identifier(), chunkX, chunkZ);
            }
        }
    }
    
    static boolean isChunkVisited(ServerLevel world, int chunkX, int chunkZ) {
        var visited = world.getAttachedOrElse(VISITED_CHUNKS, List.of());
        long chunkKey = ((long)chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
        return visited.contains(chunkKey);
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
    /** Queue nearby terrain in small main-thread slices so pad placement stays responsive. */
    static void record(ServerLevel world, BlockPos pos) {
        var saved=world.getAttachedOrElse(TILES,Map.of());
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            int x=(pos.getX()>>4)+dx,z=(pos.getZ()>>4)+dz;
            String tileKey=key(x,z);
            if(saved.containsKey(tileKey))continue;
            var address=new TileAddress(world,x,z);
            if(QUEUED_TILES.add(address))PENDING_TILES.addLast(new TileCapture(address));
        }
    }
    private static void captureTiles(MinecraftServer server) {
        int remaining=MAX_SAMPLES_PER_TICK;
        while(remaining>0 && !PENDING_TILES.isEmpty()) {
            TileCapture capture=PENDING_TILES.removeFirst(); TileAddress address=capture.address;
            ServerLevel world=address.world(); String tileKey=key(address.x(),address.z());
            if(world.getServer()!=server || world.getAttachedOrElse(TILES,Map.of()).containsKey(tileKey)) {
                QUEUED_TILES.remove(address); continue;
            }
            LevelChunk chunk=world.getChunkSource().getChunkNow(address.x(),address.z());
            if(chunk==null) {QUEUED_TILES.remove(address);continue;}
            int start=capture.cursor,end=Math.min(start+remaining,256);
            for(int i=start;i<end;i++) {
                capture.colors[i]=sample(world,chunk,address.x()*16+(i&15),address.z()*16+(i>>4));
            }
            capture.cursor=end;
            remaining-=end-start;
            if(capture.cursor<256) {
                PENDING_TILES.addLast(capture);
            } else {
                QUEUED_TILES.remove(address);
                var tiles=new HashMap<>(world.getAttachedOrElse(TILES,Map.of()));
                if(!tiles.containsKey(tileKey)) {
                    tiles.put(tileKey,Base64.getEncoder().encodeToString(capture.colors));
                    world.setAttached(TILES,Map.copyOf(tiles));
                }
            }
        }
    }
    private static byte sample(ServerLevel world, LevelChunk chunk, int x,int z) {
        if(world.getChunkSource().getGenerator() instanceof AbyssChunkGenerator abyss
                && abyss.surfaceOpeningMapSample(x,z,1))return 0;
        int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15);
        if(y<=chunk.getMinY())return 0;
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
        final ServerLevel world; Map<String,String> saved; final Map<String,byte[]> decoded=new HashMap<>();
        final Map<SampleKey,Integer> sampledColors=new HashMap<>();
        final Map<String,LevelChunk> loadedChunks=new HashMap<>(); final Set<String> missingChunks=new HashSet<>();
        final AbyssChunkGenerator abyss;
        private static final int ABYSS_OPENING_COLOR=0x8b55b5;
        private record SampleKey(int x,int z,int spacing) {}
        View(ServerLevel world){this.world=world; saved=world.getAttachedOrElse(TILES,Map.of());
            this.abyss=world.getChunkSource().getGenerator() instanceof AbyssChunkGenerator generator?generator:null;}
        void beginRender() {
            Map<String,String> current=world.getAttachedOrElse(TILES,Map.of());
            if(current!=saved) {
                saved=current;
                decoded.entrySet().removeIf(entry->entry.getValue().length!=256 && saved.containsKey(entry.getKey()));
            }
            missingChunks.clear();
        }
        boolean hasAbyssOpening(){
            // Prüfe ob der Generator ein Abyss-Generator ist UND ob die Welt tatsächlich Abyss-Chunks hat
            // Wir prüfen ob mindestens ein Chunk in der Nähe geladen ist und Abyss-Terrain hat
            if(abyss==null)return false;
            
            // Prüfe ob die Welt Abyss-Chunks hat (nicht Skylands oder andere Generatoren)
            // Die Abyss-Welt sollte ein sehr tiefer DimensionType haben (minY < -1000)
            var dimensionType=world.dimensionType();
            if(dimensionType.minY()>-1000)return false;
            
            return true;
        }
        int rgb(int x,int z){return rgb(x,z,1);}
        int rgb(int x,int z,int sampleSpacing){
            int spacing=Math.max(1,sampleSpacing); var sampleKey=new SampleKey(x,z,spacing);
            Integer cached=sampledColors.get(sampleKey); if(cached!=null)return cached;
            if(abyss!=null && abyss.surfaceOpeningMapSample(x,z,spacing)) {
                sampledColors.put(sampleKey,ABYSS_OPENING_COLOR);return ABYSS_OPENING_COLOR;
            }
            int cx=x>>4,cz=z>>4;String chunkKey=key(cx,cz);LevelChunk chunk=loadedChunks.get(chunkKey);
            if(chunk==null && !missingChunks.contains(chunkKey)) {
                chunk=world.getChunkSource().getChunkNow(cx,cz);
                if(chunk==null)missingChunks.add(chunkKey);else loadedChunks.put(chunkKey,chunk);
            }
            int pixel;
            if(chunk!=null) pixel=sample(world,chunk,x,z)&255;
            else {var bytes=decoded.computeIfAbsent(chunkKey,k->saved.containsKey(k)?Base64.getDecoder().decode(saved.get(k)):new byte[0]);
                if(bytes.length!=256) return 0x34383e; pixel=bytes[(x&15)+(z&15)*16]&255;}
            int rgb=pixel==0?0x15233a:MapColor.getColorFromPackedId(pixel)&0xffffff;
            sampledColors.put(sampleKey,rgb);return rgb;
        }
    }
}
