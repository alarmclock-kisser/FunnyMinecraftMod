package de.funnymod.mixin;

import de.funnymod.FunnyMod;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Expands the dimension-type codec bounds before its codecs capture those bounds. */
@Mixin(DimensionType.class)
abstract class AbyssDimensionHeightMixin {
    @Shadow @Final @Mutable public static int BITS_FOR_Y;
    @Shadow @Final @Mutable public static int Y_SIZE;
    @Shadow @Final @Mutable public static int MAX_Y;
    @Shadow @Final @Mutable public static int MIN_Y;
    @Shadow @Final @Mutable public static int WAY_ABOVE_MAX_Y;
    @Shadow @Final @Mutable public static int WAY_BELOW_MIN_Y;

    @Inject(method = "<clinit>", at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/dimension/DimensionType;createDirectCodec(Lcom/mojang/serialization/Codec;)Lcom/mojang/serialization/Codec;",
            ordinal = 0,
            shift = At.Shift.BEFORE
    ))
    private static void funnymod$allowExtendedDimensionHeight(CallbackInfo ci) {
        BITS_FOR_Y = 16;
        Y_SIZE = (1 << BITS_FOR_Y) - 32;
        MAX_Y = (Y_SIZE >> 1) - 1;
        MIN_Y = MAX_Y - Y_SIZE + 1;
        WAY_ABOVE_MAX_Y = MAX_Y << 4;
        WAY_BELOW_MIN_Y = MIN_Y << 4;
        FunnyMod.LOGGER.info("Abyss height patch active: DimensionType Y range {}..{} ({} blocks)",
                MIN_Y, MAX_Y, Y_SIZE);
    }
}
