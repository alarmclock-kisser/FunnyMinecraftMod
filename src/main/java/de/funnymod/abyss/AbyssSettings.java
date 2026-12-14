package de.funnymod.abyss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;

/**
 * Einstellungen für den Abyss-Weltgenerator.
 *
 * <p>Die Werte werden im Welt-Preset gespeichert und im Abyss-Anpassen-Bildschirm
 * des Welterstellungsmenüs editiert. Alle Werte werden beim Erzeugen auf
 * sinnvolle Grenzen begrenzt.</p>
 */
public record AbyssSettings(
        int maxDepth,
        int baseRadius,
        int islandRadius,
        int wallThickness,
        boolean enableForceField,
        boolean enableCurse,
        double layerTransitionWidth,
        double surfaceNoise,
        double caveDensity,
        int ledgeReach,
        int ledgeThickness,
        double ledgeConnectivity,
        boolean enableStructures,
        boolean enableMobs,
        OceanIslandSettings oceanIslands
) {

    public static final AbyssSettings DEFAULT = new AbyssSettings(
            20000,    // Volle Abyss-Tiefe; vertikales Chunk-Streaming begrenzt Client-Last
            500,      // Radius des zentralen Schachts
            6000,     // Radius der zentralen Insel; außerhalb liegt Ozean bis zur WorldBorder
            48,       // Dicke der begehbaren Felswand am Schacht
            true,     // Force Field Effekte
            true,     // Curse of the Abyss
            32.0,     // Übergangsbreite zwischen Ebenen
            0.3,      // Oberflächen-Rauschen
            0.15,     // Höhlen-Dichte
            128,      // Maximale Ausladung der Grasbänke in den Schacht
            32,       // Vertikale Dicke der Grasbänke
            0.65,     // Verbundenheit der Grasbank-Patches
            true,     // Vanilla-Struktursets plus eigene Untergrundressourcen
            true,     // Mobs aktiv
            OceanIslandSettings.DEFAULT
    );

    public static final Codec<AbyssSettings> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.intRange(256, 20000)
                            .optionalFieldOf("max_depth", DEFAULT.maxDepth)
                            .forGetter(AbyssSettings::maxDepth),
                    Codec.intRange(100, 2000)
                            .optionalFieldOf("base_radius", DEFAULT.baseRadius)
                            .forGetter(AbyssSettings::baseRadius),
                    Codec.intRange(1000, 32000)
                            .optionalFieldOf("island_radius", DEFAULT.islandRadius)
                            .forGetter(AbyssSettings::islandRadius),
                    Codec.intRange(8, 256)
                            .optionalFieldOf("wall_thickness", DEFAULT.wallThickness)
                            .forGetter(AbyssSettings::wallThickness),
                    Codec.BOOL
                            .optionalFieldOf("enable_force_field", DEFAULT.enableForceField)
                            .forGetter(AbyssSettings::enableForceField),
                    Codec.BOOL
                            .optionalFieldOf("enable_curse", DEFAULT.enableCurse)
                            .forGetter(AbyssSettings::enableCurse),
                    Codec.doubleRange(5.0, 200.0)
                            .optionalFieldOf("layer_transition_width", DEFAULT.layerTransitionWidth)
                            .forGetter(AbyssSettings::layerTransitionWidth),
                    Codec.doubleRange(0.0, 1.0)
                            .optionalFieldOf("surface_noise", DEFAULT.surfaceNoise)
                            .forGetter(AbyssSettings::surfaceNoise),
                    Codec.doubleRange(0.0, 0.5)
                            .optionalFieldOf("cave_density", DEFAULT.caveDensity)
                            .forGetter(AbyssSettings::caveDensity),
                    Codec.intRange(32, 256)
                            .optionalFieldOf("ledge_reach", DEFAULT.ledgeReach)
                            .forGetter(AbyssSettings::ledgeReach),
                    Codec.intRange(8, 64)
                            .optionalFieldOf("ledge_thickness", DEFAULT.ledgeThickness)
                            .forGetter(AbyssSettings::ledgeThickness),
                    Codec.doubleRange(0.0, 1.0)
                            .optionalFieldOf("ledge_connectivity", DEFAULT.ledgeConnectivity)
                            .forGetter(AbyssSettings::ledgeConnectivity),
                    Codec.BOOL
                            .optionalFieldOf("enable_structures", DEFAULT.enableStructures)
                            .forGetter(AbyssSettings::enableStructures),
                    Codec.BOOL
                            .optionalFieldOf("enable_mobs", DEFAULT.enableMobs)
                            .forGetter(AbyssSettings::enableMobs),
                    OceanIslandSettings.CODEC
                            .optionalFieldOf("ocean_islands", OceanIslandSettings.DEFAULT)
                            .forGetter(AbyssSettings::oceanIslands)
            ).apply(instance, AbyssSettings::new)
    );

    public AbyssSettings {
        maxDepth = Mth.clamp(maxDepth, 256, 20000);
        baseRadius = Mth.clamp(baseRadius, 100, 2000);
        wallThickness = Mth.clamp(wallThickness, 8, 256);
        islandRadius = Mth.clamp(islandRadius, baseRadius + wallThickness + 128, 32000);
        layerTransitionWidth = Mth.clamp(layerTransitionWidth, 5.0, 200.0);
        surfaceNoise = Mth.clamp(surfaceNoise, 0.0, 1.0);
        caveDensity = Mth.clamp(caveDensity, 0.0, 0.5);
        ledgeReach = Mth.clamp(ledgeReach, 32, 256);
        ledgeThickness = Mth.clamp(ledgeThickness, 8, 64);
        ledgeConnectivity = Mth.clamp(ledgeConnectivity, 0.0, 1.0);
        oceanIslands = oceanIslands == null ? OceanIslandSettings.DEFAULT : oceanIslands;
    }

    public boolean generateOceanIslands() { return oceanIslands.enabled(); }
    public int oceanIslandCount() { return oceanIslands.count(); }
    public int oceanIslandMinDistance() { return oceanIslands.minDistance(); }
    public int oceanIslandMinRadius() { return oceanIslands.minRadius(); }
    public int oceanIslandMaxRadius() { return oceanIslands.maxRadius(); }
    public int oceanIslandSpacing() { return oceanIslands.spacing(); }
}
