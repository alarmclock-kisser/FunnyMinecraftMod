package de.funnymod.skyblock.world;

import de.funnymod.FunnyMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Skylands-Welttyp.
 *
 * <p>Registriert den zweiten eigenen ChunkGenerator-Codec unter
 * {@code funnymod:skylands}. Die Weltdefinition liegt als Datapack unter
 * {@code data/funnymod/worldgen/world_preset/skylands.json} und erscheint
 * über den Tag {@code minecraft:normal} im Weltauswahl-Menü.</p>
 */
public class SkylandsWorldType {

    private static final Logger LOGGER = LoggerFactory.getLogger("SkylandsWorldType");
    public static final Identifier SKYLANDS_ID = FunnyMod.id("skylands");
    public static final ResourceKey<WorldPreset> SKYLANDS_PRESET_KEY =
            ResourceKey.create(Registries.WORLD_PRESET, SKYLANDS_ID);

    public static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, SKYLANDS_ID, SkylandsChunkGenerator.CODEC);

        LOGGER.info("=== Skylands Welt-Typ registriert ===");
        LOGGER.info("ID: {}", SKYLANDS_ID);
        LOGGER.info("ChunkGenerator: {}", SkylandsChunkGenerator.CODEC);
        LOGGER.info("Welt-Preset: data/funnymod/worldgen/world_preset/skylands.json");
        LOGGER.info("====================================");
    }
}
