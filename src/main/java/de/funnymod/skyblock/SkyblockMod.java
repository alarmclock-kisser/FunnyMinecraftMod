package de.funnymod.skyblock;

import de.funnymod.skyblock.config.SkyblockConfig;
import de.funnymod.skyblock.generator.CobblestoneOreGenerator;
import de.funnymod.skyblock.world.SkyblockWorldType;
import de.funnymod.skyblock.world.SkylandsWorldType;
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
		var lavaInitialized = net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.createPersistent(
				de.funnymod.FunnyMod.id("lava_sources_initialized"), com.mojang.serialization.Codec.BOOL);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			var world = server.overworld();
			if ((world.getChunkSource().getGenerator() instanceof de.funnymod.skyblock.world.SkyblockChunkGenerator
					|| world.getChunkSource().getGenerator() instanceof de.funnymod.skyblock.world.SkylandsChunkGenerator)
					&& !world.getAttachedOrElse(lavaInitialized, false)) {
				world.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.LAVA_SOURCE_CONVERSION, true, server);
				world.setAttached(lavaInitialized, true);
			}
		});

		// Cobblestone-Generator mit Erze registrieren
		CobblestoneOreGenerator.register();

		LOGGER.info("SkyBlock/Skylands Modul geladen – Welttypen + Cobblestone-Generator aktiv");
	}

	/**
	 * Schaltet den Erz-Generator für Cobblestone ein/aus.
	 * Wird z. B. von einem Menü oder Befehl aufgerufen.
	 */
	public static void setOreGeneratorEnabled(boolean enabled) {
		SkyblockConfig.setOreGeneratorEnabled(enabled);
		LOGGER.info("Cobblestone Erz-Generator: {}", enabled ? "AN" : "AUS");
	}

	public static boolean isOreGeneratorEnabled() {
		return SkyblockConfig.isOreGeneratorEnabled();
	}
}
