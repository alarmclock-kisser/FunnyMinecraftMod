package de.funnymod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.funnymod.client.LanAnnouncements;
import net.minecraft.client.server.LanServerPinger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;

@Mixin(LanServerPinger.class)
abstract class LanServerPingerMixin {
	@WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Ljava/net/DatagramSocket;send(Ljava/net/DatagramPacket;)V"))
	private void funnymod$announceOnLan(DatagramSocket socket, DatagramPacket ping, Operation<Void> original) throws IOException {
		boolean sent = LanAnnouncements.sendOnLan(ping);
		try {
			original.call(socket, ping);
		} catch (Exception e) {
			if (!sent || !(e instanceof IOException)) throw e;
		}
	}
}
