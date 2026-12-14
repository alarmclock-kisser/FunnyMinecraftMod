package de.funnymod.abyss;

import de.funnymod.FunnyMod;
import de.funnymod.mixin.ServerCommonPacketListenerAccessor;
import de.funnymod.mixin.ServerLoginPacketListenerAccessor;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.netty.buffer.Unpooled;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/** Negotiates the full-depth packet protocol with FunnyMod clients; unknown clients get a vanilla projection. */
public final class AbyssClientCompatibility {
    public static final Identifier QUERY_CHANNEL = FunnyMod.id("abyss_client_capability");
    private static final int QUERY_MAGIC = 0x41425953; // ABYS
    private static final int PROTOCOL_VERSION = 1;
    private static final Logger LOGGER = LoggerFactory.getLogger("AbyssClientCompatibility");
    private static final Map<Connection, Boolean> FULL_DEPTH_CLIENTS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Boolean> PROJECT_FOR_VANILLA = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Deque<Boolean>> PREVIOUS_MODES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private static boolean initialized;

    private AbyssClientCompatibility() {}

    public static synchronized void initializeServer() {
        if (initialized) return;
        initialized = true;

        ServerLoginConnectionEvents.INIT.register((listener, server) ->
                ServerLoginNetworking.registerReceiver(listener, QUERY_CHANNEL,
                        AbyssClientCompatibility::receiveClientCapability));
        ServerLoginConnectionEvents.QUERY_START.register((listener, server, sender, synchronizer) ->
                sender.sendPacket(QUERY_CHANNEL, queryPayload()));
        ServerLoginConnectionEvents.DISCONNECT.register((listener, server) ->
                FULL_DEPTH_CLIENTS.remove(loginConnection(listener)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                FULL_DEPTH_CLIENTS.remove(((ServerCommonPacketListenerAccessor) (Object) handler)
                        .funnymod$getConnection()));
    }

    private static void receiveClientCapability(net.minecraft.server.MinecraftServer server,
                                                ServerLoginPacketListenerImpl listener,
                                                boolean understood, FriendlyByteBuf response,
                                                ServerLoginNetworking.LoginSynchronizer synchronizer,
                                                net.fabricmc.fabric.api.networking.v1.PacketSender responseSender) {
        boolean fullDepth = false;
        if (understood && response != null && response.readableBytes() >= Integer.BYTES * 2) {
            fullDepth = response.readInt() == QUERY_MAGIC && response.readInt() == PROTOCOL_VERSION;
        }
        FULL_DEPTH_CLIENTS.put(loginConnection(listener), fullDepth);
        LOGGER.info("Client capability negotiated: {}", fullDepth ? "full-depth FunnyMod" : "vanilla projection");
    }

    public static FriendlyByteBuf queryPayload() {
        return new FriendlyByteBuf(Unpooled.buffer(Integer.BYTES * 2)
                .writeInt(QUERY_MAGIC)
                .writeInt(PROTOCOL_VERSION));
    }

    public static FriendlyByteBuf responsePayload(FriendlyByteBuf query) {
        if (query.readableBytes() < Integer.BYTES * 2
                || query.readInt() != QUERY_MAGIC
                || query.readInt() != PROTOCOL_VERSION) {
            return null;
        }
        return new FriendlyByteBuf(Unpooled.buffer(Integer.BYTES * 2)
                .writeInt(QUERY_MAGIC)
                .writeInt(PROTOCOL_VERSION));
    }

    private static Connection loginConnection(ServerLoginPacketListenerImpl listener) {
        return ((ServerLoginPacketListenerAccessor) listener).funnymod$getConnection();
    }

    public static boolean supportsFullDepth(Connection connection) {
        if (connection.isMemoryConnection()) return true;
        return Boolean.TRUE.equals(FULL_DEPTH_CLIENTS.get(connection));
    }

    public static boolean shouldProjectVanillaClient() {
        return Boolean.TRUE.equals(PROJECT_FOR_VANILLA.get());
    }

    public static boolean shouldProjectFor(Connection connection) {
        return !supportsFullDepth(connection);
    }

    /** Enter the per-player send context used by chunk and packet projection mixins. */
    public static void enter(Connection connection) {
        PREVIOUS_MODES.get().push(PROJECT_FOR_VANILLA.get());
        PROJECT_FOR_VANILLA.set(shouldProjectFor(connection));
    }

    /** Restore the previous per-thread projection mode. */
    public static void exit() {
        Deque<Boolean> previousModes = PREVIOUS_MODES.get();
        if (previousModes.isEmpty()) {
            throw new IllegalStateException("Abyss client projection context was not active");
        }
        PROJECT_FOR_VANILLA.set(previousModes.pop());
        if (previousModes.isEmpty()) PREVIOUS_MODES.remove();
    }

    public static Scope withClient(Connection connection) {
        enter(connection);
        return new Scope();
    }

    public static final class Scope implements AutoCloseable {
        private boolean closed;

        private Scope() {}

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            exit();
        }
    }
}
