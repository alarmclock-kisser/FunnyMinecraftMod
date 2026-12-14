package de.funnymod.abyss;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.biome.Biome;
import de.funnymod.chunk.VerticalChunkStreaming;

import java.util.Collections;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Shares empty off-window sections while keeping materialized or actively streamed sections private. */
public final class AbyssChunkSectionPool {
    private static final Map<Object, LevelChunkSection> EMPTY_BY_REGISTRY = new WeakHashMap<>();
    private static final Map<Holder<Biome>,LevelChunkSection> EMPTY_BY_DEFAULT_BIOME = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<LevelChunkSection> SHARED =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<LevelChunkSection,PalettedContainerFactory> FACTORY_BY_SHARED = new java.util.concurrent.ConcurrentHashMap<>();

    private AbyssChunkSectionPool() {}

    private static synchronized LevelChunkSection sharedEmpty(ServerLevel level) {
        Object registry = level.registryAccess();
        return EMPTY_BY_REGISTRY.computeIfAbsent(registry, key -> {
            return sharedEmpty(PalettedContainerFactory.create(level.registryAccess()));
        });
    }

    /** Shared initial air section for ChunkAccess construction before a LevelChunk exists. */
    public static synchronized LevelChunkSection sharedEmpty(PalettedContainerFactory factory){
        return EMPTY_BY_DEFAULT_BIOME.computeIfAbsent(factory.defaultBiome(),key->{
            var section=new LevelChunkSection(factory);
            SHARED.add(section);
            FACTORY_BY_SHARED.put(section,factory);
            return section;
        });
    }

    public static synchronized boolean isShared(LevelChunkSection section) {
        return SHARED.contains(section);
    }

    /** Compress empty sections outside the current window unless they contain player/generated data. */
    public static void compressUnmaterialized(LevelChunk chunk, Set<Integer> materializedSections,
                                             VerticalChunkStreaming.Window activeWindow) {
        if (!(chunk.getLevel() instanceof ServerLevel level) || level.getHeight() <= 1_024) return;
        var sections = chunk.getSections();
        int firstSectionY = chunk.getMinY() >> 4;
        var empty = sharedEmpty(level);
        for (int index = 0; index < sections.length; index++) {
            boolean inActiveWindow = activeWindow != null
                    && activeWindow.containsSection(firstSectionY + index);
            if (!materializedSections.contains(index) && !inActiveWindow && sections[index].hasOnlyAir()) {
                sections[index] = empty;
            }
        }
    }

    public static void detachSection(ChunkAccess chunk, int sectionIndex) {
        var sections = chunk.getSections();
        if (sectionIndex < 0 || sectionIndex >= sections.length || !isShared(sections[sectionIndex])) return;
        sections[sectionIndex] = detachedEmpty(sections[sectionIndex]);
    }

    /** A player/structure write makes this section materialized and prevents later lazy regeneration. */
    public static void markGeneratedSection(ChunkAccess chunk,int sectionIndex){
        if(sectionIndex<0 || sectionIndex>=chunk.getSections().length)return;
        List<Integer> generated=chunk.getAttached(AbyssChunkGenerator.GENERATED_SECTIONS);
        if(generated==null)return;
        AbyssChunkGenerator.markProcessedSection(chunk,sectionIndex);
        if(generated.contains(sectionIndex))return;
        var updated=new ArrayList<>(generated);
        updated.add(sectionIndex);
        updated.sort(Integer::compareTo);
        chunk.setAttached(AbyssChunkGenerator.GENERATED_SECTIONS,List.copyOf(updated));
        chunk.markUnsaved();
    }

    /** Biome replacement writes every section, so detach only if such an update occurs. */
    public static void detachAll(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ServerLevel level) || level.getHeight() <= 1_024) return;
        var sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            if (isShared(sections[index])) {
                sections[index] = detachedEmpty(sections[index]);
            }
        }
    }

    private static synchronized LevelChunkSection detachedEmpty(LevelChunkSection shared){
        var factory=FACTORY_BY_SHARED.get(shared);
        return factory==null?shared.copy():new LevelChunkSection(factory);
    }
}
