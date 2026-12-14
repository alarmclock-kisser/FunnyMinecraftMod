package de.funnymod.abyss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbyssTerrainProfileTest {
    @Test
    void craterSlopeConnectsTheLipToNaturalTerrainWithoutARaisedRing() {
        double lip = 34.0;
        double natural = 118.0;
        double width = 300.0;

        assertEquals(lip, AbyssTerrainProfile.craterSurfaceY(natural, lip, 0.0, width), 1.0e-9);
        assertEquals((lip + natural) / 2.0,
                AbyssTerrainProfile.craterSurfaceY(natural, lip, width / 2.0, width), 1.0e-9);
        assertEquals(natural,
                AbyssTerrainProfile.craterSurfaceY(natural, lip, width, width), 1.0e-9);
        assertEquals(natural,
                AbyssTerrainProfile.craterSurfaceY(natural, lip, width * 2.0, width), 1.0e-9);
    }

    @Test
    void craterSlopeIsMonotonicAndStaysBetweenLipAndLocalTerrain() {
        double lip = 24.0;
        double natural = 150.0;
        double previous = lip;

        for (int distance = 0; distance <= 512; distance++) {
            double height = AbyssTerrainProfile.craterSurfaceY(natural, lip, distance, 512.0);
            assertTrue(height >= previous, "crater ramp must not form a raised annular ridge");
            assertTrue(height <= natural, "crater ramp must not overshoot the surrounding terrain");
            previous = height;
        }
    }

    @Test
    void firstLayerWallTapersIntoTheCraterShoulderInsteadOfAConstantRadiusPipe() {
        double rimWidth = AbyssTerrainProfile.craterBlendWidth(500);
        double atTop = AbyssTerrainProfile.taperedCraterShoulder(500, 0.0);
        double atMiddle = AbyssTerrainProfile.taperedCraterShoulder(500, 0.5);
        double atBottom = AbyssTerrainProfile.taperedCraterShoulder(500, 1.0);

        assertEquals(rimWidth, atTop, 1.0e-9);
        assertEquals(rimWidth / 2.0, atMiddle, 1.0e-9);
        assertEquals(0.0, atBottom, 1.0e-9);
        assertTrue(atTop > atMiddle && atMiddle > atBottom);
    }

    @Test
    void invertedTreesStartImmediatelyBelowTheirSupportingShelf() {
        int shelfTop = 320;
        int shelfThickness = 6;
        int firstBlockBelowShelf = AbyssTerrainProfile.shelfUndersideAttachmentY(shelfTop, shelfThickness);

        assertEquals(314, firstBlockBelowShelf);
        assertEquals(shelfTop - shelfThickness + 1, firstBlockBelowShelf + 1,
                "the trunk's first block must touch the shelf's bottom block");
    }

    @Test
    void islandSubsoilBottomFollowsConfiguredAbyssDepth() {
        assertEquals(-1_712, AbyssTerrainProfile.islandSubsoilBottomY(1_888, 3_600));
        assertEquals(-18_112, AbyssTerrainProfile.islandSubsoilBottomY(1_888, 20_000));
    }

    @Test
    void ledgeReachAndConnectivityCanProduceShortOutcropsOrLongConnectedBanks() {
        int reach = 128;
        int isolatedReach = AbyssTerrainProfile.ledgeReach(reach, 0.0, 0.0);
        int connectedReach = AbyssTerrainProfile.ledgeReach(reach, 0.0, 1.0);

        assertEquals(0, isolatedReach, "a weak isolated patch should not create a ledge");
        assertTrue(connectedReach >= 96, "connected patches should make substantial inward ledges");
        assertEquals(reach, AbyssTerrainProfile.ledgeReach(reach, 1.0, 0.0));
        assertEquals(0.6, AbyssTerrainProfile.ledgePatchSignal(0.6, -0.4, 0.0), 1.0e-9);
        assertEquals(-0.4, AbyssTerrainProfile.ledgePatchSignal(0.6, -0.4, 1.0), 1.0e-9);
        assertEquals(45, AbyssTerrainProfile.capLedgeReach(128, 100.0),
                "opposing ledges must not fill a narrow shaft completely");
        assertEquals(128, AbyssTerrainProfile.capLedgeReach(128, 500.0));
    }

    @Test
    void mountainReliefVariesWithoutHittingTheDimensionCeilingAtDefaultNoise() {
        double lowland = AbyssTerrainProfile.mountainHeight(15, 500, 0.85, -0.6, -0.5, 0.1);
        double peak = AbyssTerrainProfile.mountainHeight(15, 500, 0.85, 0.6, 0.5, 0.8);
        double largeRadiusPeak = AbyssTerrainProfile.mountainHeight(15, 2_000, 0.85, 1.0, 1.0, 1.0);

        assertTrue(peak - lowland >= 60.0, "surface noise should produce visible hills and peaks");
        assertTrue(largeRadiusPeak < 223.0,
                "the default noise level must not clamp large-radius terrain into a flat ceiling");
    }

    @Test
    void caveDensityOpensMoreOfTheConnectedThreeDimensionalNoiseField() {
        double sparse = AbyssTerrainProfile.caveThreshold(0.0);
        double normal = AbyssTerrainProfile.caveThreshold(0.15);
        double dense = AbyssTerrainProfile.caveThreshold(0.5);

        assertTrue(sparse > normal);
        assertTrue(normal > dense);
        assertEquals(0.43, normal, 1.0e-9);
    }

    @Test
    void shaftOpeningWidensContinuouslyAndStaysWithinItsConfiguredVariationBudget() {
        int baseRadius = 500;
        int maxDepth = 20_000;
        double deviation = AbyssTerrainProfile.openingDeviation(baseRadius, 0.3, 6_000, 48);

        assertTrue(deviation > 0.0);
        assertTrue(deviation <= baseRadius * 0.11);
        assertTrue(AbyssTerrainProfile.deformedOpeningRadius(baseRadius, -2.0, deviation)
                >= baseRadius - deviation);
        assertTrue(AbyssTerrainProfile.deformedOpeningRadius(baseRadius, 2.0, deviation)
                <= baseRadius + deviation);
        assertEquals(baseRadius, AbyssTerrainProfile.openingBaseRadius(
                baseRadius, 0, maxDepth, 6_000, 48), 1.0e-9);
        assertEquals(baseRadius * 1.25,
                AbyssTerrainProfile.openingBaseRadius(baseRadius, maxDepth, maxDepth, 6_000, 48), 1.0e-9);

        double previous = AbyssTerrainProfile.openingBaseRadius(baseRadius, 0, maxDepth, 6_000, 48);
        for (int depth = 1; depth <= maxDepth; depth++) {
            double current = AbyssTerrainProfile.openingBaseRadius(baseRadius, depth, maxDepth, 6_000, 48);
            assertTrue(current >= previous, "shaft radius must not jump backwards between layers");
            assertTrue(current - previous < 1.0, "default shaft widening must be gradual");
            previous = current;
        }
    }

    @Test
    void minimumAbyssSettingsKeepAnOpenMouthInsideTheSmallestIsland() {
        int baseRadius = 100;
        int wallThickness = 8;
        int islandRadius = 1_000;
        double deviation = AbyssTerrainProfile.openingDeviation(
                baseRadius, 0.3, islandRadius, wallThickness);

        assertTrue(baseRadius - deviation > 0.0, "the shaft must remain open at its narrowest point");
        assertTrue(baseRadius + deviation + wallThickness < islandRadius,
                "the complete shaft wall must fit inside the minimum island");
        for (double signal : new double[]{-1.0, 0.0, 1.0}) {
            double radius = AbyssTerrainProfile.deformedOpeningRadius(baseRadius, signal, deviation);
            assertTrue(radius > 0.0);
            assertTrue(radius + wallThickness < islandRadius);
        }
    }

    @Test
    void coarseTeleporterMapSamplingCannotMissTheMinimumAbyssMouth() {
        int step = 128;
        int baseRadius = 100;
        int wallThickness = 8;
        int islandRadius = 1_000;

        // A 128-block square sample lattice can be at most 128/sqrt(2) blocks
        // from the shaft centre. The map overlay must still mark that nearest sample.
        assertTrue(AbyssTerrainProfile.surfaceOpeningMapSample(
                step / 2, step / 2, step, baseRadius, 0.3, islandRadius, wallThickness));
        assertFalse(AbyssTerrainProfile.surfaceOpeningMapSample(
                120, 0, step, baseRadius, 0.3, islandRadius, wallThickness));
        assertFalse(AbyssTerrainProfile.surfaceOpeningMapSample(
                256, 0, step, baseRadius, 0.3, islandRadius, wallThickness));
    }

    @Test
    void tightIslandSettingsReduceCraterDeformationInsteadOfPushingTheMouthThroughTheCoast() {
        assertEquals(0.0, AbyssTerrainProfile.openingDeviation(500, 0.3, 676, 48), 1.0e-9);
        assertEquals(55.0, AbyssTerrainProfile.openingDeviation(500, 0.3, 6_000, 48), 1.0e-9);
        assertEquals(2_096.0, AbyssTerrainProfile.openingBaseRadius(2_000, 20_000, 20_000,
                2_384, 256), 1.0e-9);
        double deepestBase = AbyssTerrainProfile.openingBaseRadius(500, 20_000, 20_000, 676, 48);
        double deviation = AbyssTerrainProfile.openingDeviation(500, 1.0, 676, 48);
        assertTrue(deepestBase + deviation + 48 + 32 <= 676.0);
    }

    @Test
    void abyssFogShortensSightWithoutExceedingThePlayerRenderDistance() {
        double surfaceY = AbyssClientProjection.SURFACE_Y + 49.0;
        double upperLayerY = AbyssClientProjection.SURFACE_Y - 1_053.0;
        double deepShaftY = AbyssClientProjection.SURFACE_Y - 5_015.0;
        var surface = AbyssFogProfile.range(12, surfaceY);
        var upperLayers = AbyssFogProfile.range(24, upperLayerY);
        var deepShaft = AbyssFogProfile.range(24, deepShaftY);
        var maxSurfaceView = AbyssFogProfile.range(32, surfaceY);

        assertEquals(192.0f, surface.end(), 1.0e-6f);
        assertEquals(192.0f, upperLayers.end(), 1.0e-6f);
        assertEquals(128.0f, deepShaft.end(), 1.0e-6f);
        assertEquals(400.0f, maxSurfaceView.end(), 1.0e-6f);
        assertTrue(surface.start() < surface.end());
        assertTrue(deepShaft.start() < deepShaft.end());
        assertEquals(48.0f, AbyssFogProfile.range(3, deepShaftY).end(), 1.0e-6f);
    }

    @Test
    void shaftAndWallEnvelopeFitsTheMinimumConfiguredIslandForEverySupportedScale() {
        for (int baseRadius : new int[]{100, 500, 2_000}) {
            for (int wallThickness : new int[]{8, 48, 256}) {
                int islandRadius = baseRadius + wallThickness + 128;
                double deepestBase = AbyssTerrainProfile.openingBaseRadius(
                        baseRadius, 20_000, 20_000, islandRadius, wallThickness);
                double deviation = AbyssTerrainProfile.openingDeviation(
                        baseRadius, 1.0, islandRadius, wallThickness);

                assertTrue(deepestBase + deviation + wallThickness + 32 <= islandRadius,
                        "shaft wall must stay inside the configured island envelope");
            }
        }
    }

}
