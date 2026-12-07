package de.funnymod.mixin;

import de.funnymod.skyblock.generator.CobblestoneOreGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fängt die Stelle ab, an der Lava beim Kontakt mit Wasser zu Cobblestone
 * erstarrt. Statt Cobblestone kann dort direkt ein Erz gesetzt werden.
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockOreMixin {

    @Redirect(
            method = "shouldSpreadLiquid",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
                    ordinal = 0
            )
    )
    private boolean funnymod$replaceCobblestoneWithOre(Level level, BlockPos pos, BlockState state) {
        // Nur auf dem Server würfeln; der Client bekommt das Ergebnis als Blockupdate.
        if (!level.isClientSide() && state.is(Blocks.COBBLESTONE)) {
            BlockState ore = CobblestoneOreGenerator.rollOre(level.getRandom());
            if (ore != null) {
                state = ore;
            }
        }

        return level.setBlockAndUpdate(pos, state);
    }
}
