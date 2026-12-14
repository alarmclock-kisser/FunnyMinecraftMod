package de.funnymod.client;

import de.funnymod.logging.FunnyModLogger;
import de.funnymod.client.abyss.AbyssClientCompatibilityClient;
import net.fabricmc.api.ClientModInitializer;

public class FunnyModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		AbyssClientCompatibilityClient.initialize();
		// Client-seitige Logik (z. B. Rendering, HUD, Keybinds) kommt hier rein.
		FunnyModLogger.log("=== FunnyMod Client initialisiert ===");
		
		// WorldEnterLogger für clientseitiges World-Logging initialisieren
		WorldEnterLogger worldLogger = new WorldEnterLogger();
		worldLogger.onInitializeClient();
		
		// ChunkLoadLogger für Chunk-Loading/Unloading Events
		ChunkLoadLogger.initialize();
		
		FunnyModLogger.log("=== Client-Logging aktiviert ===");
	}
}
