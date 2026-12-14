package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientCompatibility;
import de.funnymod.abyss.AbyssClientProjection;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.BitSet;
import java.util.List;

/** Sends post-generation chunk changes in a format/range each connected client can decode. */
@Mixin(ChunkHolder.class)
abstract class AbyssChunkUpdateProjectionMixin {
    @Shadow @Final private BitSet blockChangedLightSectionFilter;
    @Shadow @Final private BitSet skyChangedLightSectionFilter;
    @Shadow @Final private LevelLightEngine lightEngine;
    @Shadow private void broadcast(List<ServerPlayer> players, Packet<?> packet) {}

    @Redirect(
            method = "broadcastChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkHolder;broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V",
                    ordinal = 0
            )
    )
    private void funnymod$sendLightUpdatePerClientMode(ChunkHolder holder, List<ServerPlayer> players,
                                                        Packet<?> packet) {
        if (!(packet instanceof ClientboundLightUpdatePacket lightPacket)
                || players.isEmpty() || players.stream().noneMatch(player ->
                AbyssClientProjection.isAbyssLevel(player.level()))) {
            this.broadcast(players, packet);
            return;
        }

        ChunkPos chunkPos = new ChunkPos(lightPacket.getX(), lightPacket.getZ());
        for (ServerPlayer player : players) {
            if (!AbyssClientProjection.isAbyssLevel(player.level())) {
                player.connection.send(packet);
                continue;
            }
            Connection connection = ((ServerCommonPacketListenerAccessor) (Object) player.connection)
                    .funnymod$getConnection();
            if (!AbyssClientCompatibility.shouldProjectFor(connection)) {
                player.connection.send(packet);
                continue;
            }

            try (AbyssClientCompatibility.Scope ignored = AbyssClientCompatibility.withClient(connection)) {
                player.connection.send(new ClientboundLightUpdatePacket(
                        chunkPos, lightEngine, skyChangedLightSectionFilter, blockChangedLightSectionFilter));
            }
        }
    }

    @Redirect(
            method = "broadcastChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkHolder;broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V",
                    ordinal = 1
            )
    )
    private void funnymod$filterSingleBlockUpdate(ChunkHolder holder, List<ServerPlayer> players,
                                                   Packet<?> packet) {
        broadcastFiltered(players, packet);
    }

    @Redirect(
            method = "broadcastChanges",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkHolder;broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V",
                    ordinal = 2
            )
    )
    private void funnymod$filterSectionBlockUpdates(ChunkHolder holder, List<ServerPlayer> players,
                                                     Packet<?> packet) {
        broadcastFiltered(players, packet);
    }

    @Redirect(
            method = "broadcastBlockEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkHolder;broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V"
            )
    )
    private void funnymod$filterBlockEntityUpdates(ChunkHolder holder, List<ServerPlayer> players,
                                                    Packet<?> packet) {
        broadcastFiltered(players, packet);
    }

    private void broadcastFiltered(List<ServerPlayer> players, Packet<?> packet) {
        if (players.isEmpty() || players.stream().noneMatch(player ->
                AbyssClientProjection.isAbyssLevel(player.level()))) {
            this.broadcast(players, packet);
            return;
        }
        for (ServerPlayer player : players) {
            if (AbyssClientProjection.isAbyssLevel(player.level())) {
                Connection connection = ((ServerCommonPacketListenerAccessor) (Object) player.connection)
                        .funnymod$getConnection();
                if (AbyssClientCompatibility.shouldProjectFor(connection)) {
                    int floorY = AbyssClientProjection.vanillaFloorY((ServerLevel) player.level());
                    if (packet instanceof ClientboundSectionBlocksUpdatePacket sectionUpdate) {
                        sectionUpdate.runUpdates((pos, state) -> {
                            if (AbyssClientProjection.containsBlockUpdateY(pos.getY(), floorY)) {
                                player.connection.send(new ClientboundBlockUpdatePacket(pos.immutable(), state));
                            }
                        });
                        continue;
                    }
                    if (outsideVanillaWindow(packet, floorY)) continue;
                }
            }
            player.connection.send(packet);
        }
    }

    private static boolean outsideVanillaWindow(Packet<?> packet, int floorY) {
        if (packet instanceof ClientboundBlockUpdatePacket blockUpdate) {
            return !AbyssClientProjection.containsBlockUpdateY(blockUpdate.getPos().getY(), floorY);
        }
        if (packet instanceof ClientboundBlockEntityDataPacket blockEntityUpdate) {
            return !AbyssClientProjection.containsBlockUpdateY(blockEntityUpdate.getPos().getY(), floorY);
        }
        return false;
    }
}
