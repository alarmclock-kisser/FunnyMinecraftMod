package de.funnymod.item;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Macht Bananen erneuerbar.
 *
 * Beim Abbau von Dschungelblättern besteht eine Chance von 12,5 %, dass
 * zusätzlich eine Banane zu Boden fällt. So kann man auch ohne Starttruhe
 * langfristig Bananen-Kekse backen.
 */
public final class BananaDropHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger("BananaDropHandler");

    public static final float JUNGLE_LEAVES_CHANCE = 0.125f;

    private BananaDropHandler() {
    }

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            // Nur auf dem Server droppen, sonst entstehen Geister-Items beim Client.
            if (world.isClientSide()) {
                return;
            }
            if (!state.is(Blocks.JUNGLE_LEAVES)) {
                return;
            }
            if (world.getRandom().nextFloat() >= JUNGLE_LEAVES_CHANCE) {
                return;
            }
            dropBanana(world, pos);
        });

        LOGGER.info("Bananen-Drops registriert (Dschungelblätter: {} %)",
                Math.round(JUNGLE_LEAVES_CHANCE * 100.0f));
    }

    private static void dropBanana(Level level, BlockPos pos) {
        ItemEntity entity = new ItemEntity(level,
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5,
                new ItemStack(FunnyItems.BANANA));
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }
}
