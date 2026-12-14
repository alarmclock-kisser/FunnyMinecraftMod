package de.funnymod.mixin;

import de.funnymod.abyss.AbyssClientCompatibility;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Consumer;

/** Carries the login-query capability into the synchronous registry serialization call. */
@Mixin(ServerConfigurationPacketListenerImpl.class)
abstract class AbyssClientCapabilitySyncMixin {
    @Redirect(
            method = "handleSelectKnownPacks",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/config/SynchronizeRegistriesTask;handleResponse(Ljava/util/List;Ljava/util/function/Consumer;)V"
            )
    )
    private void funnymod$serializeRegistriesForNegotiatedClient(
            SynchronizeRegistriesTask task, List<KnownPack> packs, Consumer<Packet<?>> packetSender) {
        var connection = ((ServerCommonPacketListenerAccessor) (Object) this).funnymod$getConnection();
        try (AbyssClientCompatibility.Scope ignored = AbyssClientCompatibility.withClient(connection)) {
            task.handleResponse(packs, packetSender);
        }
    }
}
