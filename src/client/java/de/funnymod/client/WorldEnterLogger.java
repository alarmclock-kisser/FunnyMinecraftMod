package de.funnymod.client;

import de.funnymod.FunnyMod;
import de.funnymod.logging.FunnyModLogger;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Clientseitiger Logger, der Events beim Betreten von Welten loggt.
 */
public class WorldEnterLogger implements ClientModInitializer {
    
    private static boolean wasInWorld = false;
    private static ChunkPos lastChunkPos = null;
    private static int abyssProbeTickCounter = -1;
    private static int abyssProbeStage = 0;
    
    @Override
    public void onInitializeClient() {
        FunnyModLogger.log("=== WorldEnterLogger initialisiert ===");
        
        // Logging beim Verbinden zum Server
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            FunnyModLogger.log("=== Spieler verbunden zum Server ===");
            logServerInfo(client);
        });
        
        // Logging beim Disconnecten
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            FunnyModLogger.log("=== Disconnect vom Server ===");
            wasInWorld = false;
            lastChunkPos = null;
            abyssProbeTickCounter = -1;
            abyssProbeStage = 0;
        });
        
        // Tick-Events für kontinuierliches Logging
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) {
                return;
            }
            
            // Welt betreten
            if (!wasInWorld) {
                FunnyModLogger.log("=== Spieler betritt Welt ===");
                FunnyModLogger.log("Spieler: " + client.player.getName().getString());
                FunnyModLogger.log(String.format("Position: (%.1f, %.1f, %.1f)", 
                    client.player.getX(), client.player.getY(), client.player.getZ()));
                
                ChunkPos currentChunk = client.player.chunkPosition();
                FunnyModLogger.logChunkLoad("CLIENT", currentChunk.x(), currentChunk.z(), 
                    "Erster Chunk nach Weltbetreten");
                if (client.level.getHeight() > 1_024) {
                    abyssProbeTickCounter = 0;
                    abyssProbeStage = 0;
                }
                
                wasInWorld = true;
                lastChunkPos = currentChunk;
            }

            if (abyssProbeTickCounter >= 0) {
                abyssProbeTickCounter++;
                int[] probeAtTicks = {60, 200, 600};
                if (abyssProbeStage < probeAtTicks.length
                        && abyssProbeTickCounter >= probeAtTicks[abyssProbeStage]) {
                    logAbyssRenderProbe(client, "tick" + abyssProbeTickCounter);
                    abyssProbeStage++;
                    if (abyssProbeStage >= probeAtTicks.length) abyssProbeTickCounter = -1;
                }
            }
            
            // Chunk-Wechsel loggen (nur wenn wir uns in einer Welt befinden)
            ChunkPos currentChunk = client.player.chunkPosition();
            if (lastChunkPos == null || !lastChunkPos.equals(currentChunk)) {
                FunnyModLogger.logChunkLoad("CLIENT", currentChunk.x(), currentChunk.z(),
                    String.format("Chunk gewechselt von (%d, %d) zu (%d, %d)",
                        lastChunkPos != null ? lastChunkPos.x() : 0,
                        lastChunkPos != null ? lastChunkPos.z() : 0,
                        currentChunk.x(), currentChunk.z()));
                
                lastChunkPos = currentChunk;
            }
        });
    }
    
    private static void logServerInfo(Minecraft client) {
        if (client.getSingleplayerServer() != null) {
            FunnyModLogger.log("Server-Typ: Singleplayer");
        } else {
            FunnyModLogger.log("Server-Typ: Multiplayer");
        }
    }

    /** Client-side probe to distinguish missing chunk state from compile/light gating. */
    private static void logAbyssRenderProbe(Minecraft client, String stageLabel) {
        if (client.player == null || client.level == null || client.level.getHeight() <= 1_024) return;

        BlockPos supportPos = client.player.blockPosition().below();
        BlockPos airAbove = supportPos.above();
        ChunkPos chunkPos = new ChunkPos(supportPos.getX() >> 4, supportPos.getZ() >> 4);
        LevelChunk chunk = client.level.getChunkSource().getChunk(
                chunkPos.x(), chunkPos.z(), ChunkStatus.FULL, false);
        String state = "<chunk unavailable>";
        int sectionIndex = -1;
        boolean sectionHasBlocks = false;
        if (chunk != null) {
            sectionIndex = Math.floorDiv(supportPos.getY() - chunk.getMinY(), 16);
            sectionHasBlocks = sectionIndex >= 0 && sectionIndex < chunk.getSections().length
                    && !chunk.getSections()[sectionIndex].hasOnlyAir();
            state = chunk.getBlockState(supportPos).toString();
        }

        boolean compiledAndVisible = client.levelRenderer.isSectionCompiledAndVisible(supportPos);
        int skyAtSupport = client.level.getBrightness(LightLayer.SKY, supportPos);
        int skyAbove = client.level.getBrightness(LightLayer.SKY, airAbove);
        int blockAbove = client.level.getBrightness(LightLayer.BLOCK, airAbove);

        LevelLightEngine lightEngine = client.level.getLightEngine();
        StringBuilder columns = new StringBuilder();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = chunkPos.x() + dx;
                int cz = chunkPos.z() + dz;
                boolean on = lightEngine.lightOnInColumn(SectionPos.getZeroNode(cx, cz));
                boolean exists = client.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) != null;
                if (columns.length() > 0) columns.append(' ');
                columns.append(String.format("(%d,%d):exists=%s,light=%s", cx, cz, exists, on));
            }
        }

        String renderSectionInfo = describeRenderSection(client, supportPos);
        FunnyModLogger.logChunkLoad("ABYSS_RENDER", chunkPos.x(), chunkPos.z(), String.format(
                "Probe[%s]: support=%s state=%s sectionIndex=%d sectionNonAir=%s compiledAndVisible=%s skySupport=%d skyAirAbove=%d blockAirAbove=%d columns=[%s] renderSection=[%s]",
                stageLabel, supportPos, state, sectionIndex, sectionHasBlocks, compiledAndVisible,
                skyAtSupport, skyAbove, blockAbove, columns, renderSectionInfo));
    }

    private static String describeRenderSection(Minecraft client, BlockPos pos) {
        try {
            Field viewAreaField = LevelRenderer.class.getDeclaredField("viewArea");
            viewAreaField.setAccessible(true);
            Object viewArea = viewAreaField.get(client.levelRenderer);
            Method at = ViewArea.class.getDeclaredMethod("getRenderSectionAt", BlockPos.class);
            at.setAccessible(true);
            Object sectionObj = at.invoke(viewArea, pos);
            if (sectionObj == null) return "null";
            var section = (SectionRenderDispatcher.RenderSection) sectionObj;
            long node = section.getSectionNode();
            SectionMesh mesh = section.getSectionMesh();
            return String.format("nodeSection=(%d,%d,%d) dirty=%s dirtyFromPlayer=%s hasAllNeighbors=%s meshUncompiled=%s meshClass=%s",
                    SectionPos.x(node), SectionPos.y(node), SectionPos.z(node),
                    section.isDirty(), section.isDirtyFromPlayer(), section.hasAllNeighbors(),
                    mesh == CompiledSectionMesh.UNCOMPILED,
                    mesh == null ? "null" : mesh.getClass().getSimpleName());
        } catch (Throwable t) {
            return "probe-error:" + t;
        }
    }
}
