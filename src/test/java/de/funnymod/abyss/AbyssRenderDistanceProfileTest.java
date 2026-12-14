package de.funnymod.abyss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AbyssRenderDistanceProfileTest {
    @Test
    void abyssExtendsTheMaximumVanillaDistanceByEightChunks() {
        assertEquals(40, AbyssRenderDistanceProfile.clientDistance(32, true));
        assertEquals(40, AbyssRenderDistanceProfile.serverLimit(32, true));
        assertEquals(40, AbyssRenderDistanceProfile.effectivePlayerDistance(32, 32, true));
    }

    @Test
    void lowerUserDistancesAndNonAbyssDimensionsRemainUnchanged() {
        assertEquals(24, AbyssRenderDistanceProfile.clientDistance(24, true));
        assertEquals(24, AbyssRenderDistanceProfile.effectivePlayerDistance(32, 24, true));
        assertEquals(32, AbyssRenderDistanceProfile.clientDistance(32, false));
        assertEquals(32, AbyssRenderDistanceProfile.effectivePlayerDistance(32, 32, false));
    }
}
