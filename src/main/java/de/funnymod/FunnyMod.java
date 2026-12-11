package de.funnymod;

import de.funnymod.item.FunnyItems;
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
		FunnyItems.initialize();
		de.funnymod.grapple.GrapplingHook.initialize();
		de.funnymod.tree.GoldenSaplingBlock.initialize();
		de.funnymod.survival.ClimbingRope.initialize();
		de.funnymod.teleport.TeleportPad.initialize();
		de.funnymod.teleport.WorldTeleporter.initialize();
		de.funnymod.teleport.MultiWorld.initialize();
		de.funnymod.teleport.Hearthstone.initialize();
		de.funnymod.miner.AutoMiner.initialize();
		de.funnymod.placer.PlacerBlock.initialize();
		de.funnymod.crafter.CrafterMachine.initialize();
		de.funnymod.pipe.ItemPipeBlock.initialize();
		de.funnymod.survival.RainBarrel.initialize();
		SkyblockMod.initialize();
		LOGGER.info("FunnyMinecraftMod geladen – willkommen zum Spaß! (inkl. SkyBlock-Modul)");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
