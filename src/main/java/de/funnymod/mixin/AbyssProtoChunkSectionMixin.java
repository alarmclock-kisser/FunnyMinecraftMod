package de.funnymod.mixin;

import de.funnymod.abyss.AbyssChunkSectionPool;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Copy-on-write for the Abyss's shared empty sections during proto-chunk generation/structures. */
@Mixin(ProtoChunk.class)
abstract class AbyssProtoChunkSectionMixin {
    @Inject(method="setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;",
            at=@At("HEAD"))
    private void funnymod$detachBeforeProtoWrite(BlockPos pos,BlockState state,int flags,
            CallbackInfoReturnable<BlockState> cir){
        var chunk=(ChunkAccess)(Object)this;
        AbyssChunkSectionPool.detachSection(chunk,Math.floorDiv(pos.getY()-chunk.getMinY(),16));
    }

    @Inject(method="setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;",
            at=@At("RETURN"))
    private void funnymod$markGeneratedProtoSection(BlockPos pos,BlockState state,int flags,
            CallbackInfoReturnable<BlockState> cir){
        if(cir.getReturnValue()==null)return;
        var chunk=(ChunkAccess)(Object)this;
        AbyssChunkSectionPool.markGeneratedSection(chunk,Math.floorDiv(pos.getY()-chunk.getMinY(),16));
    }
}
