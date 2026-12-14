package de.funnymod;

import de.funnymod.item.FunnyItems;
import de.funnymod.abyss.AbyssClientCompatibility;
import de.funnymod.logging.FunnyModLogger;
import de.funnymod.logging.ServerWorldLogger;
import de.funnymod.skyblock.SkyblockMod;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FunnyMod implements ModInitializer {
	public static final String MOD_ID = "funnymod";

	// Logger: schreibt Meldungen in die Konsole & die Log-Datei.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		AbyssClientCompatibility.initializeServer();
		// File-Logger initialisieren
		FunnyModLogger.initialize();
		FunnyModLogger.log("=== FunnyMinecraftMod wird initialisiert ===");
		
		FunnyItems.initialize();
		FunnyModLogger.log("Items initialisiert");
		
		de.funnymod.grapple.GrapplingHook.initialize();
		FunnyModLogger.log("Grapple Hook initialisiert");
		
		de.funnymod.tree.GoldenSaplingBlock.initialize();
		FunnyModLogger.log("Golden Sapling initialisiert");
		
		de.funnymod.survival.ClimbingRope.initialize();
		FunnyModLogger.log("Climbing Rope initialisiert");
		
		de.funnymod.teleport.TeleportPad.initialize();
		FunnyModLogger.log("Teleport Pad initialisiert");
		
		de.funnymod.teleport.WorldTeleporter.initialize();
		FunnyModLogger.log("World Teleporter initialisiert");
		
		de.funnymod.teleport.MultiWorld.initialize();
		FunnyModLogger.log("MultiWorld initialisiert");
		
		de.funnymod.teleport.Hearthstone.initialize();
		FunnyModLogger.log("Hearthstone initialisiert");
		
		de.funnymod.miner.AutoMiner.initialize();
		FunnyModLogger.log("Auto Miner initialisiert");
		
		de.funnymod.placer.PlacerBlock.initialize();
		FunnyModLogger.log("Placer initialisiert");
		
		de.funnymod.crafter.CrafterMachine.initialize();
		FunnyModLogger.log("Crafter initialisiert");
		
		de.funnymod.pipe.ItemPipeBlock.initialize();
		FunnyModLogger.log("Item Pipes initialisiert");
		
		de.funnymod.survival.RainBarrel.initialize();
		FunnyModLogger.log("Rain Barrel initialisiert");
		
		SkyblockMod.initialize();
		FunnyModLogger.log("Skyblock Modul initialisiert");
		
		// Server-seitiges World-Logging initialisieren
		ServerWorldLogger.initialize();
		
		LOGGER.info("FunnyMinecraftMod geladen – willkommen zum Spaß! (inkl. SkyBlock-Modul)");
		FunnyModLogger.log("=== FunnyMinecraftMod initialisiert ===");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
