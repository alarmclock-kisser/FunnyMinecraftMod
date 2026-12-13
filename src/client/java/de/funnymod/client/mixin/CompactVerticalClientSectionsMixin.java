package de.funnymod.client.mixin;

import de.funnymod.client.ClientVerticalSectionPool;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.function.Consumer;

/** Avoids retaining 1,251 separately allocated air sections for every client chunk. */
@Mixin(LevelChunk.class)
abstract class CompactVerticalClientSectionsMixin {
    @Inject(method="<init>",at=@At("RETURN"))
    private void funnymod$shareEmptySectionsAfterConstruction(CallbackInfo ci){
        ClientVerticalSectionPool.shareOutsideBeforeConstructionCompletes((LevelChunk)(Object)this);
    }

    @Inject(method = "replaceWithPacketData", at = @At("HEAD"))
    private void funnymod$detachBeforePacketRead(FriendlyByteBuf buffer,
            Map<Heightmap.Types, long[]> heightmaps,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities,
            CallbackInfo ci) {
        ClientVerticalSectionPool.beginPacketRead((LevelChunk)(Object)this,buffer);
    }

    @Inject(method = "replaceWithPacketData", at = @At("RETURN"))
    private void funnymod$shareOutOfWindowAir(FriendlyByteBuf buffer,
            Map<Heightmap.Types, long[]> heightmaps,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities,
            CallbackInfo ci) {
        ClientVerticalSectionPool.endPacketRead();
        ClientVerticalSectionPool.compactOutsideWindow((LevelChunk)(Object)this);
    }

    @Inject(method = "replaceBiomes", at = @At("HEAD"))
    private void funnymod$beginCompactBiomeUpdate(FriendlyByteBuf buffer, CallbackInfo ci) {
        ClientVerticalSectionPool.beginBiomePacketRead((LevelChunk)(Object)this);
    }

    @Redirect(method="replaceBiomes",at=@At(value="INVOKE",target=
            "Lnet/minecraft/world/level/chunk/LevelChunkSection;readBiomes(Lnet/minecraft/network/FriendlyByteBuf;)V"))
    private void funnymod$discardBiomesOutsideWindow(LevelChunkSection section,FriendlyByteBuf buffer){
        ClientVerticalSectionPool.readBiomePacketSection((LevelChunk)(Object)this,section,buffer);
    }

    @Inject(method = "replaceBiomes", at = @At("TAIL"))
    private void funnymod$endCompactBiomeUpdate(FriendlyByteBuf buffer, CallbackInfo ci) {
        ClientVerticalSectionPool.endBiomePacketRead();
        ClientVerticalSectionPool.compactOutsideWindow((LevelChunk)(Object)this);
    }

    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void funnymod$detachBeforeBlockUpdate(BlockPos pos, BlockState state, int flags,
            CallbackInfoReturnable<BlockState> cir) {
        var chunk = (LevelChunk)(Object)this;
        int sectionIndex = Math.floorDiv(pos.getY() - chunk.getMinY(), 16);
        ClientVerticalSectionPool.detachSectionForMutation(chunk, sectionIndex);
    }
}
