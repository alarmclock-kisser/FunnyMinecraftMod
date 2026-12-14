package de.funnymod.abyss;

import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.util.SimpleBitStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbyssWorldLayoutTest {
    @Test
    void clientAndServerKeepTheSameFullDimensionWhileTerrainUsesThePlayableDepthProfile() {
        assertEquals(-20_000, AbyssChunkGenerator.WORLD_MIN_Y);
        assertEquals(2_031, AbyssChunkGenerator.WORLD_MAX_Y);
        assertEquals(22_032, AbyssChunkGenerator.WORLD_HEIGHT);
        assertEquals(-2_032, AbyssWorldLayout.DEPTH_FLOOR_Y);
        assertEquals(3_600, AbyssWorldLayout.MAX_VISIBLE_DEPTH);
        assertEquals(1_568, AbyssWorldLayout.SURFACE_Y);
        assertEquals(AbyssWorldLayout.DEPTH_FLOOR_Y,
                AbyssWorldLayout.SURFACE_Y - AbyssWorldLayout.MAX_VISIBLE_DEPTH);
    }

    @Test
    void initialTerrainWindowIsACompactAlignedSubsetOfTheFullDimension() {
        var window = VerticalChunkStreaming.windowAt(
                AbyssWorldLayout.SURFACE_Y, AbyssChunkGenerator.WORLD_MIN_Y,
                AbyssChunkGenerator.WORLD_MAX_Y + 1);

        assertEquals(1_088, window.minY());
        assertEquals(1_984, window.maxY());
        assertEquals(56, (window.maxY() - window.minY()) / 16);
        assertTrue(window.containsSection(AbyssWorldLayout.SURFACE_Y >> 4));
        assertFalse(window.containsSection(AbyssWorldLayout.SURFACE_Y / 16 - 60));
    }

    @Test
    void fullDimensionHeightmapsUseTheStorageSizeExpectedByBothSides() {
        int heightmapBits = Integer.SIZE
                - Integer.numberOfLeadingZeros(AbyssChunkGenerator.WORLD_HEIGHT);

        assertEquals(15, heightmapBits);
        assertEquals(64, new SimpleBitStorage(heightmapBits, 16 * 16).getRaw().length);
    }
}
