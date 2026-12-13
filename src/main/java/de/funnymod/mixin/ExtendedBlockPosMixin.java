package de.funnymod.mixin;

import de.funnymod.abyss.ExtendedBlockPosCodec;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockPos.class)
abstract class ExtendedBlockPosMixin {
    @Inject(method = "asLong(III)J", at = @At("HEAD"), cancellable = true)
    private static void funnymod$packExtendedY(int x, int y, int z, CallbackInfoReturnable<Long> cir) {
        if (ExtendedBlockPosCodec.needsEscape(y)) {
            cir.setReturnValue(ExtendedBlockPosCodec.pack(x, y, z));
        }
    }

    @Inject(method = "getX(J)I", at = @At("HEAD"), cancellable = true)
    private static void funnymod$unpackExtendedX(long packed, CallbackInfoReturnable<Integer> cir) {
        if (ExtendedBlockPosCodec.isEscaped(packed)) cir.setReturnValue(ExtendedBlockPosCodec.unpackX(packed));
    }

    @Inject(method = "getY(J)I", at = @At("HEAD"), cancellable = true)
    private static void funnymod$unpackExtendedY(long packed, CallbackInfoReturnable<Integer> cir) {
        if (ExtendedBlockPosCodec.isEscaped(packed)) cir.setReturnValue(ExtendedBlockPosCodec.unpackY(packed));
    }

    @Inject(method = "getZ(J)I", at = @At("HEAD"), cancellable = true)
    private static void funnymod$unpackExtendedZ(long packed, CallbackInfoReturnable<Integer> cir) {
        if (ExtendedBlockPosCodec.isEscaped(packed)) cir.setReturnValue(ExtendedBlockPosCodec.unpackZ(packed));
    }
}
