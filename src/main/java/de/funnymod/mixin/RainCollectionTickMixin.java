package de.funnymod.mixin;

import de.funnymod.survival.RainCollectors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class RainCollectionTickMixin {
    @Inject(method = "tickChunk", at = @At("HEAD"))
    private void funnymod$rainTick(LevelChunk chunk, int speed, CallbackInfo ci) {
        RainCollectors.tick((ServerLevel)(Object)this, chunk);
    }
}
