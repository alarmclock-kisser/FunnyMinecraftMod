package de.funnymod.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public class ExampleMixin {
	@Inject(at = @At("HEAD"), method = "loadLevel")
	private void funnyInit(CallbackInfo info) {
		// Beispiel-Mixin: Code wird an den Anfang von MinecraftServer.loadLevel() injiziert.
		// Hier kannst du später z. B. serverseitige Logik einhängen.
	}
}
