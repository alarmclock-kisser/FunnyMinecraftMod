package de.funnymod.abyss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;

/** Optional secondary islands and their reproducible layout constraints. */
public record OceanIslandSettings(
        boolean enabled,
        int count,
        int minDistance,
        int minRadius,
        int maxRadius,
        int spacing
) {
    public static final OceanIslandSettings DEFAULT = new OceanIslandSettings(
            false, 8, 2048, 96, 512, 768);

    public static final Codec<OceanIslandSettings> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled)
                            .forGetter(OceanIslandSettings::enabled),
                    Codec.intRange(0, 64).optionalFieldOf("count", DEFAULT.count)
                            .forGetter(OceanIslandSettings::count),
                    Codec.intRange(256, 16000).optionalFieldOf("min_distance", DEFAULT.minDistance)
                            .forGetter(OceanIslandSettings::minDistance),
                    Codec.intRange(32, 1024).optionalFieldOf("min_radius", DEFAULT.minRadius)
                            .forGetter(OceanIslandSettings::minRadius),
                    Codec.intRange(64, 4096).optionalFieldOf("max_radius", DEFAULT.maxRadius)
                            .forGetter(OceanIslandSettings::maxRadius),
                    Codec.intRange(128, 4096).optionalFieldOf("spacing", DEFAULT.spacing)
                            .forGetter(OceanIslandSettings::spacing)
            ).apply(instance, OceanIslandSettings::new)
    );

    public OceanIslandSettings {
        count = Mth.clamp(count, 0, 64);
        minDistance = Mth.clamp(minDistance, 256, 16000);
        minRadius = Mth.clamp(minRadius, 32, 1024);
        maxRadius = Mth.clamp(maxRadius, minRadius, 4096);
        spacing = Mth.clamp(spacing, 128, 4096);
    }
}
