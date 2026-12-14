package de.funnymod.abyss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbyssSettingsTest {
    @Test
    void grassyLedgeControlsDefaultToLongConnectedAndSubstantialBanks() {
        assertEquals(128, AbyssSettings.DEFAULT.ledgeReach());
        assertEquals(32, AbyssSettings.DEFAULT.ledgeThickness());
        assertEquals(0.65, AbyssSettings.DEFAULT.ledgeConnectivity(), 1.0e-9);
        assertTrue(AbyssSettings.DEFAULT.enableStructures());
    }

    @Test
    void grassyLedgeSettingsAreClampedToTheirSupportedRanges() {
        AbyssSettings defaults = AbyssSettings.DEFAULT;
        AbyssSettings settings = new AbyssSettings(
                defaults.maxDepth(), defaults.baseRadius(), defaults.islandRadius(), defaults.wallThickness(),
                defaults.enableForceField(), defaults.enableCurse(), defaults.layerTransitionWidth(),
                defaults.surfaceNoise(), defaults.caveDensity(),
                999, 1, -0.5,
                defaults.enableStructures(), defaults.enableMobs(), defaults.oceanIslands());

        assertEquals(256, settings.ledgeReach());
        assertEquals(8, settings.ledgeThickness());
        assertEquals(0.0, settings.ledgeConnectivity(), 1.0e-9);
    }
}
