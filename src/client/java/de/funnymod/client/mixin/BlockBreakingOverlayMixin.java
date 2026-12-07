package de.funnymod.client.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.SortedSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class BlockBreakingOverlayMixin {
    @Shadow private ClientLevel level;
    @Shadow @Final private Int2ObjectMap<BlockDestructionProgress> destroyingBlocks;
    @Shadow @Final private Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionProgress;

    @Inject(method="setLevel", at=@At("HEAD"))
    private void funnymod$changeWorld(ClientLevel next, CallbackInfo ci) {
        if (next != level) {
            destructionProgress.clear();
            destroyingBlocks.clear();
        }
    }

    @Inject(method="blockChanged", at=@At("HEAD"))
    private void funnymod$replaceBlock(BlockGetter world, BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo ci) {
        // A redstone/property update is not a replacement. Preserve ongoing mining there.
        if (world != level || before.getBlock() == after.getBlock()) return;
        var old = destructionProgress.remove(pos.asLong());
        if (old == null) return;
        for (var entry : old) {
            if (destroyingBlocks.get(entry.getId()) == entry) destroyingBlocks.remove(entry.getId());
        }
    }
}
