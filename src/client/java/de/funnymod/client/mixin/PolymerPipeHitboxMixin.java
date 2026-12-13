package de.funnymod.client.mixin;

import de.funnymod.pipe.ItemPipeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the custom pipe's slightly padded hitbox instead of Polymer's narrow model carrier shape. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class PolymerPipeHitboxMixin {
    @Inject(method="getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at=@At("HEAD"),cancellable=true)
    private void funnymod$pipeOutline(BlockGetter world,BlockPos pos,CollisionContext context,
                                      CallbackInfoReturnable<VoxelShape> cir){
        var shape=ItemPipeBlock.polymerHitbox((BlockState)(Object)this);
        if(shape!=null)cir.setReturnValue(shape);
    }

    @Inject(method="getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at=@At("HEAD"),cancellable=true)
    private void funnymod$pipeCollision(BlockGetter world,BlockPos pos,CollisionContext context,
                                        CallbackInfoReturnable<VoxelShape> cir){
        var shape=ItemPipeBlock.polymerHitbox((BlockState)(Object)this);
        if(shape!=null)cir.setReturnValue(shape);
    }

    @Inject(method="getInteractionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at=@At("HEAD"),cancellable=true)
    private void funnymod$pipeInteraction(BlockGetter world,BlockPos pos,
                                           CallbackInfoReturnable<VoxelShape> cir){
        var shape=ItemPipeBlock.polymerHitbox((BlockState)(Object)this);
        if(shape!=null)cir.setReturnValue(shape);
    }
}
