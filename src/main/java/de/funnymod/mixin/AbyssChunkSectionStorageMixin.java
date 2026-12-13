package de.funnymod.mixin;

import de.funnymod.abyss.AbyssChunkSectionPool;
import de.funnymod.abyss.AbyssChunkGenerator;
import de.funnymod.skyblock.world.SkylandsAirSectionPool;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Copy-on-write for the server's shared, ungenerated Abyss sections. */
@Mixin(LevelChunk.class)
abstract class AbyssChunkSectionStorageMixin {
    @Inject(method="setBlockState",at=@At("HEAD"))
    private void funnymod$detachSharedSectionBeforeBlockWrite(BlockPos pos,BlockState state,int flags,
                                                               CallbackInfoReturnable<BlockState> cir){
        var chunk=(LevelChunk)(Object)this;
        int sectionIndex=Math.floorDiv(pos.getY()-chunk.getMinY(),16);
        AbyssChunkSectionPool.detachSection(chunk,sectionIndex);
        SkylandsAirSectionPool.detachSection(chunk,sectionIndex);
    }

    @Inject(method="setBlockState",at=@At("RETURN"))
    private void funnymod$rememberEditedAbyssSection(BlockPos pos,BlockState state,int flags,
            CallbackInfoReturnable<BlockState> cir){
        if(cir.getReturnValue()==null)return;
        var chunk=(LevelChunk)(Object)this;
        if(!(chunk.getLevel() instanceof ServerLevel level)
                || !(level.getChunkSource().getGenerator() instanceof AbyssChunkGenerator))return;
        int index=Math.floorDiv(pos.getY()-chunk.getMinY(),16);
        AbyssChunkSectionPool.markGeneratedSection(chunk,index);
    }

    @Inject(method="replaceBiomes",at=@At("HEAD"))
    private void funnymod$detachSharedSectionsBeforeBiomeWrite(FriendlyByteBuf buffer,CallbackInfo ci){
        var chunk=(LevelChunk)(Object)this;
        AbyssChunkSectionPool.detachAll(chunk);
        SkylandsAirSectionPool.detachAll(chunk);
    }
}
