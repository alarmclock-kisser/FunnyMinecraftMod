package de.funnymod.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.funnymod.FunnyMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TreeGrower.class)
abstract class GiantTreeMixin {
    @Shadow @Final private String name;

    @Inject(method = "growTree", at = @At("HEAD"), cancellable = true)
    private void funnymod$threeByThree(ServerLevel world, ChunkGenerator generator, BlockPos pos,
                                       BlockState state, RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        Boolean result = de.funnymod.tree.BigTreeGrowth.tryGrowThree(world, pos, state, random);
        if (result != null) cir.setReturnValue(result);
    }

    // Let vanilla detect the 2x2 square, check space, and restore saplings on failure.
    @ModifyReturnValue(method = "getConfiguredMegaFeature", at = @At("RETURN"))
    private ResourceKey<ConfiguredFeature<?, ?>> funnymod$giant(ResourceKey<ConfiguredFeature<?, ?>> vanilla) {
        if (vanilla != null) return vanilla;
        return switch (name) {
            case "oak", "birch", "acacia", "cherry", "mangrove", "azalea" ->
                    ResourceKey.create(Registries.CONFIGURED_FEATURE, FunnyMod.id("giant_" + name));
            default -> null;
        };
    }
}
