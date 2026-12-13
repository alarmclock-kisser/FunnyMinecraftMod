package de.funnymod.skyblock.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;

/**
 * Einstellungen für den Skylands-Weltgenerator.
 *
 * <p>Die Werte werden im Welt-Preset gespeichert und können im
 * Welt-Erstellungsmenü über den "Anpassen"-Knopf verändert werden.
 * Alle Werte werden beim Erzeugen auf sinnvolle Grenzen begrenzt.</p>
 */
public record SkylandsSettings(
        double landmassSize,
        double density,
        double connectivity,
        double heightAmplitude,
        double heightBandStrength,
        double thickness,
        double overhang,
        int layers,
        int layerSpacing,
        double layerVariation,
        boolean structurePlatforms,
        boolean caveHoles,
        boolean forceDifferentBiome,
        int biomeSizeChunks
) {

    public static final SkylandsSettings DEFAULT = new SkylandsSettings(
            0.9,    // Landmassen etwas kleiner als die erste Version
            0.47,   // etwas weniger Fläche
            0.42,   // etwas weniger stark verbunden
            0.85,   // weniger extreme Höhenunterschiede
            0.55,   // Landmassen bleiben eher in einem Höhenband
            0.85,   // etwas dünnere Landmassen
            0.9,    // etwas sanftere Überhänge
            3,      // Hauptebene + eine Ebene darüber + eine darunter
            96,     // Abstand der Ebenen
            0.35,   // zusätzliche Höhenvariation der Nebenebenen
            true,   // Dörfer, Strongholds usw. mit Plateau
            true,   // Höhlen/Öffnungen in dicken Landmassen
            false,  // normale Biomverteilung; an = erzwungene Biom-Wechsel
            8       // ungefähre Breite einer Biome-Region in Chunks
    );

    public static final Codec<SkylandsSettings> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.doubleRange(0.2, 2.0)
                            .optionalFieldOf("landmass_size", DEFAULT.landmassSize)
                            .forGetter(SkylandsSettings::landmassSize),
                    Codec.doubleRange(0.0, 1.0)
                            .optionalFieldOf("density", DEFAULT.density)
                            .forGetter(SkylandsSettings::density),
                    Codec.doubleRange(0.0, 1.0)
                            .optionalFieldOf("connectivity", DEFAULT.connectivity)
                            .forGetter(SkylandsSettings::connectivity),
                    Codec.doubleRange(0.2, 2.0)
                            .optionalFieldOf("height_amplitude", DEFAULT.heightAmplitude)
                            .forGetter(SkylandsSettings::heightAmplitude),
                    Codec.doubleRange(0.0, 1.0)
                            .optionalFieldOf("height_band_strength", DEFAULT.heightBandStrength)
                            .forGetter(SkylandsSettings::heightBandStrength),
                    Codec.doubleRange(0.5, 2.0)
                            .optionalFieldOf("thickness", DEFAULT.thickness)
                            .forGetter(SkylandsSettings::thickness),
                    Codec.doubleRange(0.0, 2.0)
                            .optionalFieldOf("overhang", DEFAULT.overhang)
                            .forGetter(SkylandsSettings::overhang),
                    Codec.intRange(1, 4)
                            .optionalFieldOf("layers", DEFAULT.layers)
                            .forGetter(SkylandsSettings::layers),
                    Codec.intRange(40, 160)
                            .optionalFieldOf("layer_spacing", DEFAULT.layerSpacing)
                            .forGetter(SkylandsSettings::layerSpacing),
                    Codec.doubleRange(0.0, 1.0)
                            .optionalFieldOf("layer_variation", DEFAULT.layerVariation)
                            .forGetter(SkylandsSettings::layerVariation),
                    Codec.BOOL
                            .optionalFieldOf("structure_platforms", DEFAULT.structurePlatforms)
                            .forGetter(SkylandsSettings::structurePlatforms),
                    Codec.BOOL
                            .optionalFieldOf("cave_holes", DEFAULT.caveHoles)
                            .forGetter(SkylandsSettings::caveHoles),
                    Codec.BOOL
                            .optionalFieldOf("force_different_biome", DEFAULT.forceDifferentBiome)
                            .forGetter(SkylandsSettings::forceDifferentBiome),
                    Codec.intRange(2, 64)
                            .optionalFieldOf("biome_size_chunks", DEFAULT.biomeSizeChunks)
                            .forGetter(SkylandsSettings::biomeSizeChunks)
            ).apply(instance, SkylandsSettings::new)
    );

    public SkylandsSettings {
        landmassSize = Mth.clamp(landmassSize, 0.2, 2.0);
        density = Mth.clamp(density, 0.0, 1.0);
        connectivity = Mth.clamp(connectivity, 0.0, 1.0);
        heightAmplitude = Mth.clamp(heightAmplitude, 0.2, 2.0);
        heightBandStrength = Mth.clamp(heightBandStrength, 0.0, 1.0);
        thickness = Mth.clamp(thickness, 0.5, 2.0);
        overhang = Mth.clamp(overhang, 0.0, 2.0);
        layers = Mth.clamp(layers, 1, 4);
        layerSpacing = Mth.clamp(layerSpacing, 40, 160);
        layerVariation = Mth.clamp(layerVariation, 0.0, 1.0);
        biomeSizeChunks = Mth.clamp(biomeSizeChunks, 2, 64);
    }
}
