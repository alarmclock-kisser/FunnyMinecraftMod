package de.funnymod.logging;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Serverseitiger Logger für World-Events.
 */
public class ServerWorldLogger {
    
    /**
     * Initialisiert Server-seitige Event-Handler.
     */
    public static void initialize() {
        FunnyModLogger.log("=== ServerWorldLogger initialisiert ===");
        
        // Player block break events (kann bei Speicherproblemen hilfreich sein)
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (isAbyssWorld(world)) {
                ChunkPos chunkPos = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
                FunnyModLogger.logChunkLoad("ABYSS_SERVER", chunkPos.x(), chunkPos.z(),
                    String.format("Block abgebaut bei %d, %d, %d: %s",
                        pos.getX(), pos.getY(), pos.getZ(), state.getBlock().toString()));
            }
            return true;
        });
        
        FunnyModLogger.log("Server-Events registriert");
    }
    
    /**
     * Loggt wenn ein Spieler eine Welt betritt.
     */
    public static void logPlayerJoin(ServerPlayer player) {
        FunnyModLogger.log("=== Spieler joined Server ===");
        FunnyModLogger.logPlayer(player, "Connected to server");
    }
    
    /**
     * Loggt wenn ein Spieler die Welt verlässt.
     */
    public static void logPlayerLeave(ServerPlayer player) {
        FunnyModLogger.logPlayer(player, "Leave/Disconnect");
    }
    
    /**
     * Prüft ob es sich um eine Abyss-Welt handelt.
     */
    private static boolean isAbyssWorld(Level level) {
        // Abyss-Welt hat sehr niedrige MinBuildHeight
        return level.getMinY() < -1000;
    }
}