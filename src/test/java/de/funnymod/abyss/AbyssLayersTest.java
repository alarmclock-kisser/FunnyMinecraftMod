package de.funnymod.abyss;

import de.funnymod.abyss.layers.AbyssLayers;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AbyssLayersTest {
    @Test
    void canonicalLayerBoundariesScaleToConfiguredDepth() {
        assertEquals(1_350, AbyssLayers.ALL.getFirst().endDepth(20_000));
        assertEquals(675, AbyssLayers.ALL.getFirst().endDepth(10_000));
        assertEquals(256, AbyssLayers.ALL.getLast().endDepth(256));
    }

    @Test
    void depthsAreAssignedAcrossAllSevenCanonLayers() {
        assertEquals(0, AbyssLayers.indexAtDepth(0, 20_000));
        assertEquals(1, AbyssLayers.indexAtDepth(1_350, 20_000));
        assertEquals(4, AbyssLayers.indexAtDepth(12_500, 20_000));
        assertEquals(6, AbyssLayers.indexAtDepth(20_000, 20_000));
    }
}
