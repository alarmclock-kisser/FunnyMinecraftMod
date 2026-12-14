package de.funnymod.chunk;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.abyss.AbyssChunkGenerator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VerticalChunkStreamingTest {
    @Test
    void initialWindowAtTheRimIncludesTheShaftStartAndNearbyUpperTerrain() {
        var window = VerticalChunkStreaming.windowAt(
                AbyssClientProjection.SURFACE_Y, AbyssChunkGenerator.WORLD_MIN_Y,
                AbyssChunkGenerator.WORLD_MAX_Y + 1);

        assertEquals(1_712, window.minY());
        assertEquals(2_032, window.maxY());
        assertTrue(window.containsSection(107));
        assertTrue(window.containsSection(AbyssClientProjection.SURFACE_Y >> 4));
        assertFalse(window.containsSection(106));
        assertFalse(window.containsSection(127));
    }

    @Test
    void windowSlidesDownInOverlapping64BlockSteps() {
        var upper = VerticalChunkStreaming.windowAt(-224.0, -20_000, 2_032);
        var lower = VerticalChunkStreaming.windowAt(-225.0, -20_000, 2_032);

        assertEquals(-384, upper.minY());
        assertEquals(-64, upper.maxY());
        assertEquals(-448, lower.minY());
        assertEquals(-128, lower.maxY());
        assertFalse(upper.containsSection(-28));
        assertTrue(lower.containsSection(-28));
        assertTrue(upper.containsSection(-24));
        assertTrue(lower.containsSection(-24));
        assertFalse(upper.containsSection(-32));
        assertFalse(lower.containsSection(-33));
        assertFalse(lower.containsSection(11));
        assertTrue(upper.containsSection(-5));
    }

    @Test
    void supportsStreamingNearTheBottomOfTheFullDepthWorld() {
        var window = VerticalChunkStreaming.windowAt(-19_999.0, -20_000, 2_032);

        assertEquals(-20_000, window.minY());
        assertEquals(-19_680, window.maxY());
        assertTrue(window.containsSection(-1250));
    }

    @Test
    void doesNotChangeTheVerticalRangeOfOrdinaryVanillaSizedDimensions() {
        var window = VerticalChunkStreaming.windowAt(64.0, -64, 320);

        assertEquals(-64, window.minY());
        assertEquals(320, window.maxY());
    }
}
