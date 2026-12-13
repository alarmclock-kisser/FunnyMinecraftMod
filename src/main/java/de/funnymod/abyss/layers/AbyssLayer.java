package de.funnymod.abyss.layers;

/** Canonical depth band and biome identity for one Made-in-Abyss-inspired layer. */
public record AbyssLayer(
        String name,
        int canonicalStartMeters,
        int canonicalEndMeters,
        String biomePath,
        String terrainStyle
) {
    public int startDepth(int maxDepth) {
        return scale(canonicalStartMeters, maxDepth);
    }

    public int endDepth(int maxDepth) {
        return scale(canonicalEndMeters, maxDepth);
    }

    private static int scale(int canonicalDepth, int maxDepth) {
        return (int) Math.round((double) canonicalDepth * maxDepth / AbyssLayers.CANONICAL_TOTAL_DEPTH);
    }
}
