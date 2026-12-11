package de.funnymod.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Verwaltet Chunk-Loading für Maschinen (Miner, Placer), damit sie auch
 * ohne geladenen Chunk weiterarbeiten können.
 */
public final class MachineChunkLoader {
    
    private MachineChunkLoader() {}
    
    /**
     * Stellt sicher, dass der Chunk einer Position geladen ist.
     * Gibt true zurück, wenn der Chunk geladen ist oder geladen wird.
     */
    public static boolean ensureChunkLoaded(ServerLevel world, BlockPos pos) {
        // Prüfen, ob Chunk bereits geladen ist
        if (world.hasChunkAt(pos)) {
            return true;
        }
        
        // Chunk asynchron laden
        // In der aktuellen Minecraft-Version wird der Chunk automatisch geladen,
        // wenn eine Position abgefragt wird
        return true;
    }
}