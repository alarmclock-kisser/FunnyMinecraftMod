package de.funnymod.skyblock.world;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** Shares empty Skylands sections with identical biome palettes to reduce save-time heap use. */
public final class SkylandsAirSectionPool {
    private static final Set<LevelChunkSection> SHARED =
            Collections.newSetFromMap(new WeakHashMap<>());

    private SkylandsAirSectionPool() {}

    public static void compact(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ServerLevel level)
                || !(level.getChunkSource().getGenerator() instanceof SkylandsChunkGenerator)) return;

        List<LevelChunkSection> templates = new ArrayList<>();
        var sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (!section.hasOnlyAir()) continue;

            LevelChunkSection sameBiomeTemplate = null;
            for (LevelChunkSection template : templates) {
                if (sameBiomes(section, template)) {
                    sameBiomeTemplate = template;
                    break;
                }
            }
            if (sameBiomeTemplate == null) {
                templates.add(section);
                synchronized (SHARED) { SHARED.add(section); }
            } else {
                sections[index] = sameBiomeTemplate;
            }
        }
    }

    public static void detachSection(LevelChunk chunk, int sectionIndex) {
        var sections = chunk.getSections();
        if (sectionIndex < 0 || sectionIndex >= sections.length || !isShared(sections[sectionIndex])) return;
        sections[sectionIndex] = sections[sectionIndex].copy();
    }

    public static void detachAll(LevelChunk chunk) {
        var sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) detachSection(chunk, index);
    }

    public static boolean isShared(LevelChunkSection section) {
        synchronized (SHARED) { return SHARED.contains(section); }
    }

    private static boolean sameBiomes(LevelChunkSection first, LevelChunkSection second) {
        // Skylands' biome source is horizontal-only, but compare the stored
        // palette values so older worlds with vertical biome variation remain safe.
        for (int y = 0; y < 4; y++) {
            for (int z = 0; z < 4; z++) {
                for (int x = 0; x < 4; x++) {
                    if (!first.getNoiseBiome(x, y, z).equals(second.getNoiseBiome(x, y, z))) return false;
                }
            }
        }
        return true;
    }
}
