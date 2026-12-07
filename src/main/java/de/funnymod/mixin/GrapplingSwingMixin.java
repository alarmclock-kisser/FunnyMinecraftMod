package de.funnymod.mixin;

import de.funnymod.grapple.GrapplingHook;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla clients send a swing packet even when left-clicking empty air. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class GrapplingSwingMixin {
    @Shadow public ServerPlayer player;

    // At RETURN, vanilla has already dispatched this packet onto the server thread.
    @Inject(method = "handleAnimate", at = @At("RETURN"))
    private void funnymod$releaseHook(ServerboundSwingPacket packet, CallbackInfo ci) {
        GrapplingHook.onAttackSwing(player, packet.getHand());
    }
}
