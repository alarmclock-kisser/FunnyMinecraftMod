package de.funnymod.abyss;

/** Distance range for the client-side atmospheric haze in the Abyss dimension. */
public final class AbyssFogProfile {
    private AbyssFogProfile() {}

    public static Range range(int renderDistanceChunks, double cameraY) {
        float configuredDistance = Math.max(16.0f, renderDistanceChunks * 16.0f);
        float atmosphereLimit = cameraY > -96.0 ? 400.0f
                : cameraY > -1_400.0 ? 192.0f : 128.0f;
        float end = Math.min(configuredDistance, atmosphereLimit);
        float start = Math.min(end - 1.0f, Math.max(12.0f, end * 0.45f));
        return new Range(start, end);
    }

    public record Range(float start, float end) {}
}
