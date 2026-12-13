package de.funnymod.skyblock.world;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkylandsBiomeAssignmentTest {
    @Test
    void positionsInsideOneBiomeRegionStayCoherentAndNeighborRegionsDiffer() {
        int biomeCount = 39;
        long seed = 123456789L;

        int firstPosition = LandmassBiomeAssigner.biomeIndexAt(64, 64, 8, biomeCount, seed);
        int sameRegion = LandmassBiomeAssigner.biomeIndexAt(70, 72, 8, biomeCount, seed);
        int nextRegion = LandmassBiomeAssigner.biomeIndexAt(192, 64, 8, biomeCount, seed);

        assertEquals(firstPosition, sameRegion);
        assertTrue(firstPosition != nextRegion);
    }

    @Test
    void nearbyBiomeRegionsUseManyDistinctPaletteEntries() {
        var indices = new HashSet<Integer>();
        for (int x = 0; x < 6; x++) {
            for (int z = 0; z < 6; z++) {
                indices.add(LandmassBiomeAssigner.biomeIndexAt(
                        64 + x * 128, 64 + z * 128, 8, 39, 99887766L));
            }
        }

        assertTrue(indices.size() >= 20,
                "Nearby regions should use a broad range of biomes; got " + indices.size());
    }

    @Test
    void forcedBiomeSettingSurvivesSkylandsSettingsCodecRoundTrip() {
        var defaults = SkylandsSettings.DEFAULT;
        var forced = new SkylandsSettings(defaults.landmassSize(), defaults.density(),
                defaults.connectivity(), defaults.heightAmplitude(), defaults.heightBandStrength(),
                defaults.thickness(), defaults.overhang(), defaults.layers(), defaults.layerSpacing(),
                defaults.layerVariation(), defaults.structurePlatforms(), defaults.caveHoles(), true, 14);

        var encoded = SkylandsSettings.CODEC.encodeStart(JsonOps.INSTANCE, forced).getOrThrow();
        assertTrue(encoded.getAsJsonObject().get("force_different_biome").getAsBoolean());
        assertEquals(14, encoded.getAsJsonObject().get("biome_size_chunks").getAsInt());
        var decoded = SkylandsSettings.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(true, decoded.forceDifferentBiome());
        assertEquals(14, decoded.biomeSizeChunks());
    }
}
