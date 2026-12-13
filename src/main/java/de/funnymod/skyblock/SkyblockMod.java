package de.funnymod.skyblock;

import de.funnymod.skyblock.config.SkyblockConfig;
import de.funnymod.skyblock.generator.CobblestoneOreGenerator;
import de.funnymod.skyblock.world.SkyblockWorldType;
import de.funnymod.skyblock.world.SkylandsWorldType;
import de.funnymod.abyss.AbyssWorldType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyblockMod {

	public static final String MOD_ID = "funnymod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static void initialize() {
		// Konfiguration laden (Toggle an/aus)
		SkyblockConfig.load();

		// Neue Welttypen registrieren (SkyBlock und Skylands)
		SkyblockWorldType.register();
		SkylandsWorldType.register();
		AbyssWorldType.register();
		de.funnymod.chunk.VerticalChunkStreaming.initialize();
		var lavaInitialized = net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.createPersistent(
				de.funnymod.FunnyMod.id("lava_sources_initialized"), com.mojang.serialization.Codec.BOOL);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			var world = server.overworld();
			if (world.getChunkSource().getGenerator() instanceof de.funnymod.abyss.AbyssChunkGenerator abyss) {
				var border = world.getWorldBorder();
				border.setCenter(0.0, 0.0);
				border.setSize(de.funnymod.abyss.AbyssChunkGenerator.WORLD_BORDER_SIZE);
				var spawn = abyss.spawnPosition();
				if (world.getLevelData() instanceof net.minecraft.world.level.storage.WritableLevelData writable) {
					writable.setSpawn(net.minecraft.world.level.storage.LevelData.RespawnData.of(
							net.minecraft.world.level.Level.OVERWORLD, spawn, 0.0F, 0.0F));
				}
				LOGGER.info("Abyss: Tiefe {}, Dimensionhöhe {} (Y {} bis {}), normale View-Distance, WorldBorder {}x{}; Spawn bei {}",
						abyss.settings().maxDepth(), abyss.getGenDepth(), abyss.getMinY(),
						abyss.getMinY() + abyss.getGenDepth() - 1,
						(int) de.funnymod.abyss.AbyssChunkGenerator.WORLD_BORDER_SIZE,
						(int) de.funnymod.abyss.AbyssChunkGenerator.WORLD_BORDER_SIZE, spawn);
				if (Boolean.getBoolean("funnymod.verticalChunkStreamSelfTest")) {
					de.funnymod.chunk.VerticalChunkStreaming.runPacketSerializationSelfTest(world, spawn);
				}
			}
			if ((world.getChunkSource().getGenerator() instanceof de.funnymod.skyblock.world.SkyblockChunkGenerator
					|| world.getChunkSource().getGenerator() instanceof de.funnymod.skyblock.world.SkylandsChunkGenerator)
					&& !world.getAttachedOrElse(lavaInitialized, false)) {
				world.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.LAVA_SOURCE_CONVERSION, true, server);
				world.setAttached(lavaInitialized, true);
			}
		});

		// Erz-Chance für Cobblestone- und Stein-Reaktionen von Lava/Wasser registrieren
		CobblestoneOreGenerator.register();

		LOGGER.info("SkyBlock/Skylands Modul geladen – Welttypen + Lava-Wasser-Erzgenerator aktiv");
	}

	/**
	 * Schaltet den Erz-Generator für Cobblestone- und Stein-Reaktionen ein/aus.
	 * Wird z. B. von einem Menü oder Befehl aufgerufen.
	 */
	public static void setOreGeneratorEnabled(boolean enabled) {
		SkyblockConfig.setOreGeneratorEnabled(enabled);
		LOGGER.info("Lava-Wasser-Erzgenerator: {}", enabled ? "AN" : "AUS");
	}

	public static boolean isOreGeneratorEnabled() {
		return SkyblockConfig.isOreGeneratorEnabled();
	}
}
