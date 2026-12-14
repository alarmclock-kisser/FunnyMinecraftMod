package de.funnymod.skyblock.world;

/** Deterministic, jittered Voronoi biome regions; spacing is configured in chunks. */
final class LandmassBiomeAssigner {
    private static final double SITE_JITTER = 0.28;

    private LandmassBiomeAssigner() {}

    static int biomeIndexAt(int blockX, int blockZ, int biomeSizeChunks,
                            int sequenceSize, long seed) {
        if (sequenceSize <= 0) return -1;

        int spacing = Math.max(16, biomeSizeChunks * 16);
        int cellX = Math.floorDiv(blockX, spacing);
        int cellZ = Math.floorDiv(blockZ, spacing);
        double bestDistance = Double.POSITIVE_INFINITY;
        int bestX = cellX;
        int bestZ = cellZ;

        // Jittered grid sites create coherent biome regions without flood-filling
        // the projected 3D land mask (which used to merge distant sky islands).
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int candidateX = cellX + dx;
                int candidateZ = cellZ + dz;
                double siteX = candidateX * (double) spacing + spacing * 0.5
                        + jitter(candidateX, candidateZ, seed, 0x2F6E2B1L) * spacing;
                double siteZ = candidateZ * (double) spacing + spacing * 0.5
                        + jitter(candidateX, candidateZ, seed, 0x71D4A53L) * spacing;
                double xDistance = blockX - siteX;
                double zDistance = blockZ - siteZ;
                double distance = xDistance * xDistance + zDistance * zDistance;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestX = candidateX;
                    bestZ = candidateZ;
                }
            }
        }

        // A plain (bestX + 3*bestZ) fold makes neighbouring cells advance by
        // nearly the same amount, so an entire neighbourhood tends to land on
        // the same few sequence entries (e.g. grassy ones). Hash the cell
        // coordinates instead so adjacent regions pick unrelated entries.
        long cell = mix(((long) bestX * 0x9E3779B97F4A7C15L)
                ^ ((long) bestZ * 0xC2B2AE3D27D4EB4FL));
        int seedOffset = (int) Long.remainderUnsigned(mix(seed), sequenceSize);
        return Math.floorMod((int) Long.remainderUnsigned(cell, sequenceSize) + seedOffset,
                sequenceSize);
    }

    private static double jitter(int cellX, int cellZ, long seed, long salt) {
        long value = seed ^ salt
                ^ (long) cellX * 0x9E3779B97F4A7C15L
                ^ (long) cellZ * 0xC2B2AE3D27D4EB4FL;
        value = mix(value);
        double unit = (value >>> 11) * 0x1.0p-53;
        return (unit * 2.0 - 1.0) * SITE_JITTER;
    }

    private static long mix(long value) {
        value ^= value >>> 30;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27;
        value *= 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
