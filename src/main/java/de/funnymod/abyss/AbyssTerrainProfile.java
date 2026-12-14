package de.funnymod.abyss;

/** Small, deterministic pieces of the Abyss surface/crater profile. */
final class AbyssTerrainProfile {
    private AbyssTerrainProfile() {}

    static double openingBaseRadius(int baseRadius, int depth, int maxDepth,
                                    int islandRadius, int wallThickness) {
        double progress = clamp(depth / (double) Math.max(1, maxDepth), 0.0, 1.0);
        double configuredMaximum = baseRadius * (1.0 + 0.25 * progress);
        double coastSafeMaximum = Math.max(baseRadius, islandRadius - wallThickness - 32.0);
        return Math.min(configuredMaximum, coastSafeMaximum);
    }

    /** Maximum angular deformation, limited so even small islands retain land outside the shaft. */
    static double openingDeviation(int baseRadius, double surfaceNoise, int islandRadius, int wallThickness) {
        double noise = clamp(surfaceNoise, 0.0, 1.0);
        double requested = baseRadius * (0.08 + 0.10 * noise);
        double coastSafeMaximum = Math.max(baseRadius, islandRadius - wallThickness - 32.0);
        double deepestBase = Math.min(baseRadius * 1.25, coastSafeMaximum);
        double room = islandRadius - deepestBase - wallThickness - 32.0;
        double amplitude = Math.min(requested, Math.max(0.0, room * 0.4));
        return Math.min(amplitude, Math.max(0.0, coastSafeMaximum - baseRadius));
    }

    static double deformedOpeningRadius(double baseRadius, double signal, double maxDeviation) {
        return baseRadius + clamp(signal, -1.0, 1.0) * Math.max(0.0, maxDeviation);
    }

    /** Expands the mouth on a coarse map just enough to ensure its sample lattice hits it. */
    static boolean surfaceOpeningMapSample(int x, int z, int sampleSpacing, int baseRadius,
                                           double surfaceNoise, int islandRadius, int wallThickness) {
        double deviation = openingDeviation(baseRadius, surfaceNoise, islandRadius, wallThickness);
        double maximumMouthRadius = baseRadius + deviation;
        double minimumMouthRadius = Math.max(0.0, baseRadius - deviation);
        double nearestSampleReach = Math.max(0, sampleSpacing) / Math.sqrt(2.0);
        double coverageCorrection = Math.max(0.0, nearestSampleReach - minimumMouthRadius);
        return Math.hypot((double) x, z) <= maximumMouthRadius + coverageCorrection;
    }

    static double craterBlendWidth(int baseRadius) {
        return clamp(baseRadius * 0.55, 128.0, 512.0);
    }

    static double taperedCraterShoulder(int baseRadius, double depthProgress) {
        return craterBlendWidth(baseRadius) * (1.0 - smoothStep(depthProgress));
    }

    /** First block immediately below a shelf of the given thickness. */
    static int shelfUndersideAttachmentY(int shelfTopY, int shelfThickness) {
        return shelfTopY - Math.max(1, shelfThickness);
    }

    static int islandSubsoilBottomY(int surfaceY, int maxDepth) {
        return surfaceY - maxDepth;
    }

    static double craterSurfaceY(double naturalY, double lipY, double distanceFromMouth, double blendWidth) {
        if (blendWidth <= 0.0) return naturalY;
        double blend = smoothStep(distanceFromMouth / blendWidth);
        return lipY + (naturalY - lipY) * blend;
    }

    static double mountainHeight(int surfaceY, int shaftRadius, double variation,
                                 double macro, double detail, double ridge) {
        double radiusScale = clamp(Math.sqrt(shaftRadius / 500.0), 0.5, 2.0);
        double base = surfaceY + 34.0 + Math.min(24.0, shaftRadius * 0.012);
        double macroAmplitude = (20.0 + 4.0 * radiusScale) * variation;
        double detailAmplitude = (5.0 + 2.0 * radiusScale) * variation;
        double ridgeAmplitude = (50.0 + 10.0 * radiusScale) * variation;
        return base + macro * macroAmplitude + detail * detailAmplitude + ridge * ridgeAmplitude;
    }

    static double ledgePatchSignal(double fine, double broad, double connectivity) {
        return clamp(lerp(fine, broad, connectivity), -1.0, 1.0);
    }

    static double ledgeActivationThreshold(double connectivity) {
        return lerp(0.12, -0.18, connectivity);
    }

    static int ledgeReach(int configuredReach, double patchSignal, double connectivity) {
        double connected = clamp(connectivity, 0.0, 1.0);
        double threshold = ledgeActivationThreshold(connected);
        if (patchSignal < threshold) return 0;
        double strength = clamp((patchSignal - threshold) / (1.0 - threshold), 0.0, 1.0);
        double minimumReach = configuredReach * (0.55 + 0.20 * connected);
        return (int) Math.round(lerp(minimumReach, configuredReach, strength));
    }

    static int capLedgeReach(int requestedReach, double openingRadius) {
        return Math.min(requestedReach, Math.max(0, (int) Math.floor(openingRadius * 0.45)));
    }

    static double caveThreshold(double caveDensity) {
        return 0.55 - clamp(caveDensity, 0.0, 0.5) * 0.8;
    }

    static double lerp(double from, double to, double progress) {
        return from + (to - from) * clamp(progress, 0.0, 1.0);
    }

    static double smoothStep(double value) {
        double t = clamp(value, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
