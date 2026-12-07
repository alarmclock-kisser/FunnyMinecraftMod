package de.funnymod.mixin;

import de.funnymod.survival.RainCollectors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class ComposterWaterResetMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void funnymod$forgetWater(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> ci) {
        BlockState old = ci.getReturnValue();
        if (old != null && old.is(Blocks.COMPOSTER) && !RainCollectors.emptyComposter(state))
            RainCollectors.setComposterWater((LevelChunk)(Object)this, pos, 0);
    }
}
