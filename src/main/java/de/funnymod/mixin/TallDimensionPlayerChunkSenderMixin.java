package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientProjection;
import de.funnymod.abyss.AbyssClientCompatibility;
import de.funnymod.chunk.VerticalChunkStreaming;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class TallDimensionPlayerChunkSenderMixin {
    @Inject(method = "sendChunk", at = @At("HEAD"))
    private static void funnymod$beginVerticalSectionWindow(ServerGamePacketListenerImpl connection,
                                                             ServerLevel level, LevelChunk chunk, CallbackInfo ci) {
        if (!AbyssClientProjection.isAbyssLevel(level)) return;
        AbyssClientCompatibility.enter(
                ((ServerCommonPacketListenerAccessor) (Object) connection).funnymod$getConnection());
        ServerPlayer player = connection.player;
        var window = VerticalChunkStreaming.activeWindow(player);
        VerticalChunkStreaming.prepareChunk(level, chunk, window);
        VerticalChunkStreaming.beginWindow(window);
    }

    @Inject(method = "sendChunk", at = @At("RETURN"))
    private static void funnymod$endVerticalSectionWindow(ServerGamePacketListenerImpl connection,
                                                           ServerLevel level, LevelChunk chunk, CallbackInfo ci) {
        if (!AbyssClientProjection.isAbyssLevel(level)) return;
        // The local send is synchronous; packet section serialization has finished by this point.
        VerticalChunkStreaming.endPacket();
        AbyssClientCompatibility.exit();
    }
}
