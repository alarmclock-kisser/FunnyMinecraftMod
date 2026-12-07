package de.funnymod.skyblock.world;

import de.funnymod.FunnyMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * SkyBlock-Welttyp.
 *
 * <p>Registriert den eigenen ChunkGenerator-Codec unter {@code funnymod:skyblock}.
 * Die eigentliche Weltdefinition liegt als Datapack unter
 * {@code data/funnymod/worldgen/world_preset/skyblock.json} und wird über den
 * Tag {@code minecraft:normal} im Weltauswahl-Menü sichtbar.</p>
 */
public class SkyblockWorldType {

    private static final Logger LOGGER = LoggerFactory.getLogger("SkyblockWorldType");
    public static final Identifier SKYBLOCK_ID = FunnyMod.id("skyblock");

    public static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, SKYBLOCK_ID, SkyblockChunkGenerator.CODEC);

        LOGGER.info("=== SkyBlock Welt-Typ registriert ===");
        LOGGER.info("ID: {}", SKYBLOCK_ID);
        LOGGER.info("ChunkGenerator: {}", SkyblockChunkGenerator.CODEC);
        LOGGER.info("Welt-Preset: data/funnymod/worldgen/world_preset/skyblock.json");
        LOGGER.info("====================================");
    }
}
