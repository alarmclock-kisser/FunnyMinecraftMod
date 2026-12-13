package de.funnymod.mixin;

import de.funnymod.skyblock.generator.CobblestoneOreGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Applies the existing ore roll to stone formed when falling lava hits water. */
@Mixin(LavaFluid.class)
abstract class LavaStoneOreMixin {
    @Redirect(method="spreadTo",at=@At(value="INVOKE",target=
            "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean funnymod$replaceLavaStoneWithOre(LevelAccessor level,BlockPos pos,BlockState state,int flags){
        if(level instanceof ServerLevel server && state.is(Blocks.STONE)){
            BlockState ore=CobblestoneOreGenerator.rollOre(server.getRandom());
            if(ore!=null)state=ore;
        }
        return level.setBlock(pos,state,flags);
    }
}
