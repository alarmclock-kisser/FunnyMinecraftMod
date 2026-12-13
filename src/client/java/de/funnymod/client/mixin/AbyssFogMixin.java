package de.funnymod.client.mixin;

import de.funnymod.FunnyMod;
import de.funnymod.abyss.AbyssFogProfile;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds a soft, dimension-local distance haze so the Abyss doesn't render as an endless void. */
@Mixin(FogRenderer.class)
abstract class AbyssFogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void funnymod$addAbyssHaze(Camera camera, int renderDistance, DeltaTracker deltaTracker,
                                       float partialTick, ClientLevel level,
                                       CallbackInfoReturnable<FogData> cir) {
        boolean isAbyss = level.dimensionTypeRegistration().unwrapKey()
                .map(key -> key.identifier().equals(FunnyMod.id("abyss")))
                .orElse(false);
        if (!isAbyss || camera.getFluidInCamera() != FogType.NONE) return;

        FogData fog = cir.getReturnValue();
        AbyssFogProfile.Range range = AbyssFogProfile.range(renderDistance, camera.position().y);

        fog.environmentalStart = range.start();
        fog.environmentalEnd = range.end();
        fog.renderDistanceStart = range.start();
        fog.renderDistanceEnd = range.end();
        fog.color.w = 1.0f;
    }
}
