package de.funnymod.mixin;

import de.funnymod.abyss.AbyssRenderDistanceProfile;
import de.funnymod.abyss.AbyssClientProjection;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Extends the server's horizontal chunk tracking radius for the tall Abyss only. */
@Mixin(ChunkMap.class)
abstract class AbyssChunkMapViewDistanceMixin {
    @Shadow @Final private ServerLevel level;

    @ModifyArgs(
            method = "setServerViewDistance",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I"))
    private void funnymod$extendAbyssServerRadius(Args args) {
        if (!funnymod$isAbyss()) return;
        args.set(0, AbyssRenderDistanceProfile.serverLimit(args.get(0), true));
        args.set(2, AbyssRenderDistanceProfile.serverLimit(args.get(2), true));
    }

    @ModifyArgs(
            method = "getPlayerViewDistance",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I"))
    private void funnymod$extendAbyssPlayerRadius(Args args) {
        if (funnymod$isAbyss()) {
            args.set(0, AbyssRenderDistanceProfile.clientDistance(args.get(0), true));
        }
    }

    @Inject(method = "applyChunkTrackingView", at = @At("TAIL"))
    private void funnymod$syncAbyssClientChunkCacheRadius(ServerPlayer player, ChunkTrackingView view,
                                                         CallbackInfo ci) {
        if (!funnymod$isAbyss() || !(view instanceof ChunkTrackingView.Positioned positioned)) return;
        if (positioned.viewDistance() > AbyssRenderDistanceProfile.VANILLA_MAX_DISTANCE) {
            player.connection.send(new ClientboundSetChunkCacheRadiusPacket(positioned.viewDistance()));
        }
    }

    private boolean funnymod$isAbyss() {
        return AbyssClientProjection.isAbyssLevel(level);
    }
}
