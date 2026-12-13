package de.funnymod.client;

import de.funnymod.logging.FunnyModLogger;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Loggt Chunk-Loading und Chunk-Unloading Events auf dem Client.
 */
public class ChunkLoadLogger {
    
    private static int loadedChunks = 0;
    private static int unloadedChunks = 0;
    
    /**
     * Initialisiert die Chunk-Event-Handler.
     * Sollte einmal beim Client-Start aufgerufen werden.
     */
    public static void initialize() {
        FunnyModLogger.log("=== ChunkLoadLogger initialisiert ===");
        
        // Chunk geladen
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            ChunkPos pos = chunk.getPos();
            loadedChunks++;
            
            FunnyModLogger.debug(String.format(
                "Chunk geladen: (%d, %d) - Total: %d Chunks",
                pos.x(), pos.z(), loadedChunks));
            
            // Extra-Logging für Abyss-Welt (hohe Welt)
            if (isAbyssWorld(world)) {
                FunnyModLogger.logChunkLoad("ABYSS_CLIENT", pos.x(), pos.z(),
                    "Chunk geladen (Abyss-Welt erkannt)");
            }
        });
        
        // Chunk entladen
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            ChunkPos pos = chunk.getPos();
            unloadedChunks++;
            
            FunnyModLogger.debug(String.format(
                "Chunk entladen: (%d, %d) - Total entladen: %d Chunks",
                pos.x(), pos.z(), unloadedChunks));
        });
    }
    
    /**
     * Prüft, ob es sich um eine Abyss-Welt handelt.
     */
    private static boolean isAbyssWorld(ClientLevel world) {
        // Prüfe auf Abyss-spezifische Y-Werte
        return world.getMinY() < -1000;
    }
    
    /**
     * Gibt Statistiken über geladene/entladene Chunks zurück.
     */
    public static String getStatistics() {
        return String.format("Geladen: %d, Entladen: %d", loadedChunks, unloadedChunks);
    }
    
    /**
     * Setzt die Statistiken zurück.
     */
    public static void resetStatistics() {
        loadedChunks = 0;
        unloadedChunks = 0;
    }
}