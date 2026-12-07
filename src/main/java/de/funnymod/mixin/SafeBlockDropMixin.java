package de.funnymod.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
abstract class SafeBlockDropMixin {
    // This factory runs server-side, after vanilla has evaluated the loot and game rules.
    @ModifyReturnValue(method = "lambda$popResource$0", at = @At("RETURN"))
    private static ItemEntity funnymod$avoidFire(ItemEntity drop) {
        Level level = drop.level();
        BlockPos origin = drop.blockPosition();
        boolean nearHeat = false;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            if (funnymod$hot(level, pos)) {
                nearHeat = true;
                break;
            }
        }
        if (!nearHeat) return drop;

        // Check a corridor wide enough for the item, including diagonals. No repositioning.
        var danger = new ArrayList<AABB>();
        var walls = new ArrayList<AABB>();
        double margin = drop.getBbWidth() / 2 + 0.03;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-2,0,-2), origin.offset(2,0,2))) {
            var box = new AABB(p).inflate(margin,0,margin);
            if (!p.equals(origin) && (funnymod$hot(level,p) || funnymod$hot(level,p.below()) || funnymod$hot(level,p.above()))) danger.add(box);
            else if (!p.equals(origin) && level.getBlockState(p).isCollisionShapeFullBlock(level,p)) walls.add(box);
        }
        var start = drop.position();
        double phase = level.getRandom().nextDouble() * 2 * Math.PI;
        double speed = 0.065 + level.getRandom().nextDouble() * 0.035;
        double up = drop.getDeltaMovement().y;
        for (int i=0; i<48; i++) {
            double angle = phase + ((i*19)%48) * (2*Math.PI/48);
            double x = Math.cos(angle), z = Math.sin(angle);
            if (funnymod$blocked(danger,start,start.add(x*2,0,z*2)) || funnymod$blocked(walls,start,start.add(x*0.9,0,z*0.9))) continue;
            drop.setDeltaMovement(x*speed,up,z*speed);
            return drop;
        }
        drop.setDeltaMovement(0, up, 0);
        return drop;
    }

    @Unique
    private static boolean funnymod$blocked(java.util.List<AABB> boxes, Vec3 from, Vec3 to) {
        for (var box : boxes) if (box.contains(from) || box.clip(from,to).isPresent()) return true;
        return false;
    }

    @Unique
    private static boolean funnymod$hot(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE)
                || CampfireBlock.isLitCampfire(state);
    }
}
