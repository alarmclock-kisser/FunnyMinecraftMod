package de.funnymod.survival;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public interface RainBarrel {
    int FULL = 3;
    // Blocks an immediately queued/repeated use from pouring the newly filled bucket.
    int BUCKET_COOLDOWN_TICKS = 10;
    int funnymod$water();
    void funnymod$water(int value);

    static boolean upright(BlockState state) {
        return state.is(Blocks.BARREL) && state.getValue(BarrelBlock.FACING) == Direction.UP;
    }

    static void initialize() {
        RainCollectors.initialize();
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var pos = hit.getBlockPos();
            var held = player.getItemInHand(hand);
            if (player.isSpectator() || !player.mayBuild()) return InteractionResult.PASS;
            var state = level.getBlockState(pos);
            // Shift retains vanilla bucket placement, like placing a sign on a chest.
            if (held.is(Items.WATER_BUCKET) && state.is(Blocks.COMPOSTER) && !player.isSecondaryUseActive()) {
                if (level.isClientSide()) return InteractionResult.SUCCESS;
                if (player.getCooldowns().isOnCooldown(held)) return InteractionResult.SUCCESS;
                if (RainCollectors.emptyComposter(state) && RainCollectors.composterWater(level.getChunkAt(pos),pos)==0) {
                    RainCollectors.setComposterWater(level.getChunkAt(pos),pos,FULL);
                    if (!player.hasInfiniteMaterials()) player.setItemInHand(hand,new ItemStack(Items.BUCKET));
                    player.getCooldowns().addCooldown(new ItemStack(Items.BUCKET), BUCKET_COOLDOWN_TICKS);
                    level.playSound(null,pos,SoundEvents.BUCKET_EMPTY,SoundSource.BLOCKS,1,1);
                } else {
                    // A vanilla client can follow the block click with an item-use
                    // packet, even when the composter rejected the transfer.
                    player.getCooldowns().addCooldown(held, BUCKET_COOLDOWN_TICKS);
                }
                return InteractionResult.SUCCESS;
            }
            if (!held.is(Items.BUCKET)) return InteractionResult.PASS;
            var composter = RainCollectors.emptyComposter(state);
            // Fabric clients can consume the block interaction and send exactly one packet.
            // The server still checks the inventory and actual water level authoritatively.
            if (level.isClientSide()) return (composter || upright(state)) ? InteractionResult.SUCCESS : InteractionResult.PASS;
            if (player.getCooldowns().isOnCooldown(held) && (composter || upright(state))) return InteractionResult.SUCCESS;
            RainBarrel tank = null;
            if (!composter) {
                if (!upright(state) || !(level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel)
                        || barrel.getLootTable() != null || !barrel.isEmpty()) return InteractionResult.PASS;
                tank = (RainBarrel)barrel;
            }
            int amount = composter ? RainCollectors.composterWater(level.getChunkAt(pos),pos) : tank.funnymod$water();
            if (amount == FULL) {
                player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.WATER_BUCKET)));
                // Vanilla clients may also send an air-use packet for the same right-click.
                // The normal server-synchronised cooldown prevents pouring the new bucket.
                player.getCooldowns().addCooldown(new ItemStack(Items.WATER_BUCKET), BUCKET_COOLDOWN_TICKS);
                if (composter) RainCollectors.setComposterWater(level.getChunkAt(pos),pos,0); else tank.funnymod$water(0);
                level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 1);
            } else {
                player.sendOverlayMessage(Component.literal("Regenwasser: " + amount + "/" + FULL));
            }
            return InteractionResult.SUCCESS;
        });
    }
}
