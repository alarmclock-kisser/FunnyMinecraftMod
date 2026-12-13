package de.funnymod.abyss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OceanIslandSettingsTest {
    @Test
    void defaultsKeepTheOceanEmptyOfSecondaryIslands() {
        assertFalse(OceanIslandSettings.DEFAULT.enabled());
        assertEquals(8, OceanIslandSettings.DEFAULT.count());
        assertEquals(96, OceanIslandSettings.DEFAULT.minRadius());
        assertEquals(512, OceanIslandSettings.DEFAULT.maxRadius());
    }

    @Test
    void radiusAndSpacingValuesAreClampedConsistently() {
        OceanIslandSettings settings = new OceanIslandSettings(true, 100, 1, 900, 64, 9000);

        assertTrue(settings.enabled());
        assertEquals(64, settings.count());
        assertEquals(256, settings.minDistance());
        assertEquals(900, settings.minRadius());
        assertEquals(900, settings.maxRadius());
        assertEquals(4096, settings.spacing());
    }
}
