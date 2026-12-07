package de.funnymod.mixin;

import de.funnymod.miner.WorkerLavaRefill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LavaFluid.class)
abstract class WorkerLavaSpreadMixin {
    @Inject(method="spreadTo",at=@At("HEAD"),cancellable=true)
    private void funnymod$waitForRefill(LevelAccessor level, BlockPos dest, BlockState old, Direction flow, FluidState incoming, CallbackInfo ci){
        if(level instanceof ServerLevel world && WorkerLavaRefill.deferEarlySpread(world,dest,flow))ci.cancel();
    }
}
