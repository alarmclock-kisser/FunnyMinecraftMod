package de.funnymod.abyss;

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
 * Abyss-Welttyp.
 *
 * <p>Registriert den dritten eigenen ChunkGenerator-Codec unter
 * {@code funnymod:abyss}. Die Weltdefinition liegt als Datapack unter
 * {@code data/funnymod/worldgen/world_preset/abyss.json} und erscheint
 * über den Tag {@code minecraft:normal} im Weltauswahl-Menü.</p>
 *
 * <p>Der Welttyp ist basierend auf "Made in Abyss" – einem riesigen Loch,
 * das in mehrere Ebenen unterteilt ist, wobei jede Ebene gefährlicher wird.</p>
 */
public class AbyssWorldType {

    private static final Logger LOGGER = LoggerFactory.getLogger("AbyssWorldType");
    public static final Identifier ABYSS_ID = FunnyMod.id("abyss");
    public static final ResourceKey<WorldPreset> ABYSS_PRESET_KEY =
            ResourceKey.create(Registries.WORLD_PRESET, ABYSS_ID);

    public static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, ABYSS_ID, AbyssChunkGenerator.CODEC);

        LOGGER.info("=== Abyss Welt-Typ registriert ===");
        LOGGER.info("ID: {}", ABYSS_ID);
        LOGGER.info("ChunkGenerator: {}", AbyssChunkGenerator.CODEC);
        LOGGER.info("Welt-Preset: data/funnymod/worldgen/world_preset/abyss.json");
        LOGGER.info("==================================");
    }
}
