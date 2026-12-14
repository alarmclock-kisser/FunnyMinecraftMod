package de.funnymod.abyss;

/** Distance range for the client-side atmospheric haze in the Abyss dimension. */
public final class AbyssFogProfile {
    private static final double SEA_LEVEL = AbyssClientProjection.SURFACE_Y - 111.0;
    private static final double DEEP_ATMOSPHERE_THRESHOLD = AbyssClientProjection.SURFACE_Y - 1_415.0;

    private AbyssFogProfile() {}

    public static Range range(int renderDistanceChunks, double cameraY) {
        float configuredDistance = Math.max(16.0f, renderDistanceChunks * 16.0f);
        float atmosphereLimit = cameraY > SEA_LEVEL ? 400.0f
                : cameraY > DEEP_ATMOSPHERE_THRESHOLD ? 192.0f : 128.0f;
        float end = Math.min(configuredDistance, atmosphereLimit);
        float start = Math.min(end - 1.0f, Math.max(12.0f, end * 0.45f));
        return new Range(start, end);
    }

    public record Range(float start, float end) {}
}
