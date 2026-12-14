package de.funnymod.abyss;

/** Horizontal chunk-view policy; the vanilla 32-chunk ceiling is extended only for the Abyss. */
public final class AbyssRenderDistanceProfile {
    public static final int VANILLA_MAX_DISTANCE = 32;
    public static final int ABYSS_DISTANCE = 40;

    private AbyssRenderDistanceProfile() {}

    public static int clientDistance(int requested, boolean abyss) {
        return abyss && requested >= VANILLA_MAX_DISTANCE ? ABYSS_DISTANCE : requested;
    }

    public static int serverLimit(int requested, boolean abyss) {
        return abyss && requested >= VANILLA_MAX_DISTANCE ? ABYSS_DISTANCE : requested;
    }

    public static int effectivePlayerDistance(int requested, int serverLimit, boolean abyss) {
        return Math.min(clientDistance(requested, abyss), serverLimit(serverLimit, abyss));
    }
}
