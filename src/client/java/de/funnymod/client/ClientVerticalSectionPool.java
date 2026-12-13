package de.funnymod.client;

import de.funnymod.abyss.AbyssChunkSectionPool;
import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shares immutable all-air sections outside the streamed vertical chunk window. */
public final class ClientVerticalSectionPool {
    private static final int COMPACT_PACKET_MAGIC = 0x46564D31; // FVM1
    private static final Logger LOGGER=LoggerFactory.getLogger("VerticalChunkStreamingClient");
    private static final AtomicBoolean LOGGED_FIRST_ABYSS_PACKET=new AtomicBoolean();
    private static final Map<Object, LevelChunkSection> EMPTY_BY_REGISTRY = new WeakHashMap<>();
    private static final Set<LevelChunkSection> SHARED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<LevelChunkSection> DEFAULT_SHARED=
            Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static final ThreadLocal<PacketReadState> PACKET_READ=new ThreadLocal<>();
    private static final ThreadLocal<BiomePacketReadState> BIOME_PACKET_READ=new ThreadLocal<>();

    private ClientVerticalSectionPool() {}

    public static VerticalChunkStreaming.Window windowFor(Level level,double fallbackY){
        var player=Minecraft.getInstance().player;
        double y=player!=null && player.level()==level?player.getY():fallbackY;
        return windowAtCamera(level,y);
    }

    public static VerticalChunkStreaming.Window windowAtCamera(Level level,double y){
        if(level.getHeight()<=512)return new VerticalChunkStreaming.Window(level.getMinY(),level.getMaxY()+1);
        if(level.getHeight()<=1_024){
            int cameraSection=Math.floorDiv((int)Math.floor(y),16);
            // Slide by 8 sections (128 blocks), not every camera section.
            int firstSection=Math.floorDiv(cameraSection-20,8)*8;
            return new VerticalChunkStreaming.Window(firstSection*16,(firstSection+40)*16);
        }
        return VerticalChunkStreaming.windowAt(y,level.getMinY(),level.getMaxY()+1);
    }

    public static synchronized boolean isShared(LevelChunkSection section) {
        return SHARED.contains(section) || AbyssChunkSectionPool.isShared(section);
    }

    public static synchronized LevelChunkSection newEmpty(ClientLevel level) {
        return new LevelChunkSection(PalettedContainerFactory.create(level.registryAccess()));
    }

    private static synchronized LevelChunkSection sharedEmpty(ClientLevel level) {
        Object registry = level.registryAccess();
        return EMPTY_BY_REGISTRY.computeIfAbsent(registry, key -> {
            var section = newEmpty(level);
            SHARED.add(section);
            DEFAULT_SHARED.add(section);
            return section;
        });
    }

    public static void shareOutsideBeforeConstructionCompletes(LevelChunk chunk){
        compactOutsideWindow(chunk);
    }

    public static void beginPacketRead(LevelChunk chunk,FriendlyByteBuf buffer){
        if(!(chunk.getLevel() instanceof ClientLevel level) || level.getHeight()<=1_024){
            PACKET_READ.remove();return;
        }
        double fallbackY=level.getMaxY();
        var window=windowFor(level,fallbackY);
        boolean compactPayload=false;
        int payloadStart=buffer.readerIndex();
        if(buffer.readableBytes()>=Integer.BYTES*3 && buffer.readInt()==COMPACT_PACKET_MAGIC){
            int minY=buffer.readInt();
            int maxY=buffer.readInt();
            if(minY>=level.getMinY() && maxY<=level.getMaxY()+1 && maxY>minY){
                window=new VerticalChunkStreaming.Window(minY,maxY);
                compactPayload=true;
            }else{
                buffer.readerIndex(payloadStart);
            }
        }else{
            buffer.readerIndex(payloadStart);
        }
        int firstSectionY=chunk.getMinY()>>4;
        int firstIndex=Math.max(0,Math.floorDiv(window.minY(),16)-firstSectionY);
        var sections=chunk.getSections();
        int endIndex=Math.min(sections.length,Math.floorDiv(window.maxY()-1,16)-firstSectionY+1);
        var shared=sharedEmpty(level);
        for(int i=0;i<sections.length;i++){
            if(i<firstIndex || i>=endIndex)sections[i]=shared;
            else if(isShared(sections[i]))sections[i]=newEmpty(level);
        }
        PACKET_READ.set(new PacketReadState(chunk,level,window,firstSectionY,compactPayload));
    }

    public static void endPacketRead(){
        PacketReadState state=PACKET_READ.get();
        if(state!=null && state.level.getHeight()>1_024
                && LOGGED_FIRST_ABYSS_PACKET.compareAndSet(false,true)){
            int first=Math.max(0,Math.floorDiv(state.window.minY(),16)-state.firstSectionY);
            int end=Math.min(state.chunk.getSections().length,
                    Math.floorDiv(state.window.maxY()-1,16)-state.firstSectionY+1);
            int occupied=0;
            for(int i=first;i<end;i++)if(!state.chunk.getSections()[i].hasOnlyAir())occupied++;
            LOGGER.info("Tall chunk decoded on client: chunk {}, compact={}, Y {}..{}, non-air sections {}/{}",
                    state.chunk.getPos(),state.compactPayload,state.window.minY(),state.window.maxY(),occupied,Math.max(0,end-first));
        }
        PACKET_READ.remove();
    }

    public static void beginBiomePacketRead(LevelChunk chunk){
        if(!(chunk.getLevel() instanceof ClientLevel level) || level.getHeight()<=1_024){
            BIOME_PACKET_READ.remove();return;
        }
        double fallbackY=level.getMaxY();
        var window=windowFor(level,fallbackY);
        BIOME_PACKET_READ.set(new BiomePacketReadState(chunk,level,window,chunk.getMinY()>>4));
    }

    /** Decode out-of-window biomes into one throwaway section instead of detaching 1,251 sections. */
    public static void readBiomePacketSection(LevelChunk chunk,LevelChunkSection section,FriendlyByteBuf buffer){
        BiomePacketReadState state=BIOME_PACKET_READ.get();
        if(state==null || state.chunk!=chunk){section.readBiomes(buffer);return;}
        int index=state.nextIndex++;
        if(state.window.containsSection(state.firstSectionY+index)){
            detachSectionForMutation(chunk,index);
            chunk.getSections()[index].readBiomes(buffer);
        }else{
            state.discard.readBiomes(buffer);
        }
    }

    public static void endBiomePacketRead(){BIOME_PACKET_READ.remove();}

    /** Skip decoding the server's canonical empty payload for out-of-window sections. */
    public static boolean skipPacketSection(LevelChunkSection section,FriendlyByteBuf buffer){
        PacketReadState state=PACKET_READ.get();
        if(state==null || state.probing || !state.canSkip)return false;
        int index=state.nextIndex++;
        if(state.window.containsSection(state.firstSectionY+index))return false;

        // The current server protocol omits these section payloads entirely.
        if(state.compactPayload)return true;

        if(state.emptyPayloadBytes>0){
            buffer.skipBytes(state.emptyPayloadBytes);
            return true;
        }

        int start=buffer.readerIndex();
        state.probing=true;
        LevelChunkSection decoded=newEmpty(state.level);
        try{
            decoded.read(buffer);
        }finally{
            state.probing=false;
        }
        state.emptyPayloadBytes=buffer.readerIndex()-start;
        if(!decoded.hasOnlyAir()){
            // A client/server window transition can be one packet apart. Keep
            // unexpected real data, then let vanilla decode the remaining slots.
            state.chunk.getSections()[index]=decoded;
            state.canSkip=false;
            detachForMutation(state.chunk);
        }
        return true;
    }

    private static final class PacketReadState{
        private final LevelChunk chunk;
        private final ClientLevel level;
        private final VerticalChunkStreaming.Window window;
        private final int firstSectionY;
        private final boolean compactPayload;
        private int nextIndex;
        private int emptyPayloadBytes;
        private boolean probing;
        private boolean canSkip=true;

        private PacketReadState(LevelChunk chunk,ClientLevel level,
                                VerticalChunkStreaming.Window window,int firstSectionY,boolean compactPayload){
            this.chunk=chunk;this.level=level;this.window=window;this.firstSectionY=firstSectionY;
            this.compactPayload=compactPayload;
        }
    }

    private static final class BiomePacketReadState{
        private final LevelChunk chunk;
        private final VerticalChunkStreaming.Window window;
        private final int firstSectionY;
        private final LevelChunkSection discard;
        private int nextIndex;

        private BiomePacketReadState(LevelChunk chunk,ClientLevel level,
                                     VerticalChunkStreaming.Window window,int firstSectionY){
            this.chunk=chunk;this.window=window;this.firstSectionY=firstSectionY;
            this.discard=newEmpty(level);
        }
    }

    /** Existing shared entries must be detached before packet/biome data mutates them. */
    public static void detachForMutation(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ClientLevel level) || level.getHeight() <= 512) return;
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            if (isShared(sections[i])) sections[i] = detachedSection(level,sections[i]);
        }
    }

    public static void detachSectionForMutation(LevelChunk chunk, int sectionIndex) {
        if (!(chunk.getLevel() instanceof ClientLevel level) || level.getHeight() <= 512) return;
        var sections = chunk.getSections();
        if (sectionIndex >= 0 && sectionIndex < sections.length && isShared(sections[sectionIndex])) {
            sections[sectionIndex] = detachedSection(level,sections[sectionIndex]);
        }
    }

    private static LevelChunkSection detachedSection(ClientLevel level,LevelChunkSection section){
        if(AbyssChunkSectionPool.isShared(section) || DEFAULT_SHARED.contains(section))return newEmpty(level);
        return section.copy();
    }

    /** Compress only sections the server deliberately encoded as outside-window air. */
    public static void compactOutsideWindow(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ClientLevel level) || level.getHeight() <= 512) return;
        var player = Minecraft.getInstance().player;
        if (player == null || player.level() != level) return;
        var window = windowFor(level,player.getY());
        var sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        if(level.getHeight()<=1_024){
            var templates=new java.util.ArrayList<LevelChunkSection>();
            for(int index=0;index<sections.length;index++){
                if(window.containsSection(firstSectionY+index) || !sections[index].hasOnlyAir())continue;
                LevelChunkSection matching=null;
                for(var template:templates){
                    if(sameBiomePalette(sections[index],template)){matching=template;break;}
                }
                if(matching==null){matching=sections[index];templates.add(matching);markShared(matching);}
                else sections[index]=matching;
            }
            return;
        }
        var sharedEmpty = sharedEmpty(level);
        for (int index = 0; index < sections.length; index++) {
            if (!window.containsSection(firstSectionY + index) && sections[index].hasOnlyAir()) {
                sections[index] = sharedEmpty;
            }
        }
    }

    private static boolean sameBiomePalette(LevelChunkSection first,LevelChunkSection second){
        for(int y=0;y<4;y++)for(int z=0;z<4;z++)for(int x=0;x<4;x++){
            if(!first.getNoiseBiome(x,y,z).equals(second.getNoiseBiome(x,y,z)))return false;
        }
        return true;
    }

    private static synchronized void markShared(LevelChunkSection section){SHARED.add(section);}
}
