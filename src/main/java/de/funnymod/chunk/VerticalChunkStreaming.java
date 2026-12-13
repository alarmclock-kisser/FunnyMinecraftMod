package de.funnymod.chunk;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Adds sliding 16x16x16 section streaming to Minecraft's existing horizontal chunk tracker. */
public final class VerticalChunkStreaming {
    private static final Logger LOGGER = LoggerFactory.getLogger("VerticalChunkStreaming");
    public static final int WINDOW_BELOW_BLOCKS = 512;
    public static final int WINDOW_ABOVE_BLOCKS = 384;
    public static final int WINDOW_STEP_BLOCKS = 64;
    private static final int TALL_DIMENSION_THRESHOLD = 1_024;
    private static final int CHUNKS_RESENT_PER_TICK = 20;

    private static final ThreadLocal<Window> SERIALIZATION_WINDOW = new ThreadLocal<>();
    private static final Map<UUID, PlayerState> PLAYERS = new HashMap<>();

    private VerticalChunkStreaming() {}

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(VerticalChunkStreaming::tick);
    }

    /** Vanilla-sized dimensions are unaffected; oversized mod dimensions use 16-cube streaming. */
    public static boolean isEnabled(Level level) {
        return level.getHeight() > TALL_DIMENSION_THRESHOLD;
    }

    public static Window activeWindow(ServerPlayer player) {
        PlayerState state = PLAYERS.get(player.getUUID());
        ResourceKey<Level> dimension = player.level().dimension();
        if (state != null && state.dimension.equals(dimension)) return state.window;
        return windowAt(player.getY(), player.level().getMinY(), player.level().getMaxY()+1);
    }

    public static Window serializationWindow() {
        return SERIALIZATION_WINDOW.get();
    }

    public static Scope beginPacket(ServerPlayer player) {
        return beginWindow(activeWindow(player));
    }

    public static void prepareChunk(ServerLevel level, LevelChunk chunk, Window window) {
        if (level.getChunkSource().getGenerator() instanceof VerticalSectionGenerator generator) {
            generator.prepareChunkWindow(chunk, window);
        }
    }

    public static Scope beginWindow(Window window) {
        Window previous = SERIALIZATION_WINDOW.get();
        SERIALIZATION_WINDOW.set(window);
        return new Scope(previous);
    }

    /** Optional startup diagnostic used with -Dfunnymod.verticalChunkStreamSelfTest=true. */
    public static void runPacketSerializationSelfTest(ServerLevel level, BlockPos position) {
        try {
            // Force Mixin validation of the initial chunk-send hook in this diagnostic path.
            Class.forName("net.minecraft.server.network.PlayerChunkSender");
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("Minecraft PlayerChunkSender class is missing", exception);
        }
        LevelChunk chunk = (LevelChunk) level.getChunkSource().getChunk(
                position.getX() >> 4, position.getZ() >> 4, ChunkStatus.FULL, true);
        if (level.getChunkSource().getGenerator() instanceof VerticalSectionGenerator generator) {
            generator.prepareChunkWindow(chunk, windowAt(-5_000.0, level.getMinY(), level.getMaxY()+1));
        }
        LOGGER.info("Self-test section markers on loaded chunk: {}", chunk.getAttachedOrElse(
                de.funnymod.abyss.AbyssChunkGenerator.GENERATED_SECTIONS, java.util.List.of()).size());
        SERIALIZATION_WINDOW.remove();
        int fullBytes = new ClientboundLevelChunkPacketData(chunk).getReadBuffer().readableBytes();
        int windowBytes;
        try (Scope ignored = beginWindow(windowAt(position.getY(), level.getMinY(), level.getMaxY()+1))) {
            windowBytes = new ClientboundLevelChunkPacketData(chunk).getReadBuffer().readableBytes();
        }
        LOGGER.info("Vertical chunk-stream self-test: full section data {} bytes; streamed window {} bytes ({}%); {} sections total",
                fullBytes, windowBytes, fullBytes == 0 ? 0 : (100 * windowBytes / fullBytes),
                chunk.getSections().length);
        if (windowBytes >= fullBytes) {
            LOGGER.warn("Vertical section filter did not reduce this chunk payload; inspect mixin application and occupied sections.");
        }
    }

    public static void endPacket() {
        SERIALIZATION_WINDOW.remove();
    }

    /** @param dimensionMaxYExclusive one block above the dimension's inclusive max Y */
    public static Window windowAt(double y, int dimensionMinY, int dimensionMaxYExclusive) {
        if (dimensionMaxYExclusive - dimensionMinY <= TALL_DIMENSION_THRESHOLD) {
            return new Window(dimensionMinY, dimensionMaxYExclusive);
        }

        // Keep the camera roughly WINDOW_BELOW_BLOCKS above the window's lower
        // edge and roll the window in WINDOW_STEP_BLOCKS increments, so the
        // edges stay at least STEP/2 away from the camera while descending.
        // This is especially important at the Abyss surface: the dimension now
        // has headroom above the terrain, so its max-Y clamp must not be relied
        // on to shift the window down over the spawn terrain.
        int minY = Math.floorDiv((int) Math.floor(y) - WINDOW_BELOW_BLOCKS
                        + WINDOW_STEP_BLOCKS / 2,
                WINDOW_STEP_BLOCKS) * WINDOW_STEP_BLOCKS;
        int maxY = minY + WINDOW_BELOW_BLOCKS + WINDOW_ABOVE_BLOCKS;

        if (minY < dimensionMinY) {
            minY = dimensionMinY;
            maxY = Math.min(dimensionMaxYExclusive, minY + WINDOW_BELOW_BLOCKS + WINDOW_ABOVE_BLOCKS);
        } else if (maxY > dimensionMaxYExclusive) {
            maxY = dimensionMaxYExclusive;
            minY = Math.max(dimensionMinY, maxY - WINDOW_BELOW_BLOCKS - WINDOW_ABOVE_BLOCKS);
        }
        return new Window(minY, maxY);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!isEnabled(player.level())) {
                PLAYERS.remove(player.getUUID());
                continue;
            }

            Window nextWindow = windowAt(player.getY(), player.level().getMinY(), player.level().getMaxY()+1);
            PlayerState state = PLAYERS.get(player.getUUID());
            if (state == null || !state.dimension.equals(player.level().dimension())) {
                state = new PlayerState(player.level().dimension(), nextWindow);
                PLAYERS.put(player.getUUID(), state);
            } else if (!nextWindow.equals(state.window)) {
                    state.window = nextWindow;
                    state.pendingChunks.clear();
                    var positions = new ArrayList<ChunkPos>();
                    player.getChunkTrackingView().forEach(positions::add);
                    ChunkPos center = player.chunkPosition();
                    positions.sort(Comparator.comparingInt(pos -> pos.distanceSquared(center)));
                    state.pendingChunks.addAll(positions);
            }

            for (int sent = 0; sent < CHUNKS_RESENT_PER_TICK && !state.pendingChunks.isEmpty(); sent++) {
                ChunkPos pos = state.pendingChunks.removeFirst();
                LevelChunk chunk = player.level().getChunkSource().getChunkNow(pos.x(), pos.z());
                if (chunk == null) continue; // a not-yet-ready chunk will use the latest window on first send
                prepareChunk(player.level(), chunk, state.window);
                try (Scope ignored = beginPacket(player)) {
                    player.connection.send(new ClientboundLevelChunkWithLightPacket(
                            chunk, player.level().getLightEngine(), null, null));
                }
            }
        }
    }

    private static final class PlayerState {
        private final ResourceKey<Level> dimension;
        private Window window;
        private final ArrayDeque<ChunkPos> pendingChunks = new ArrayDeque<>();

        private PlayerState(ResourceKey<Level> dimension, Window window) {
            this.dimension = dimension;
            this.window = window;
        }
    }

    public record Window(int minY, int maxY) {
        public boolean containsSection(int sectionY) {
            int sectionMinY = sectionY << 4;
            return sectionMinY < maxY && sectionMinY + 16 > minY;
        }
    }

    public static final class Scope implements AutoCloseable {
        private final Window previous;

        private Scope(Window previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (previous == null) SERIALIZATION_WINDOW.remove();
            else SERIALIZATION_WINDOW.set(previous);
        }
    }
}
