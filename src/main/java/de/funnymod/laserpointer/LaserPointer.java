package de.funnymod.laserpointer;

import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Laserpointer: aim with right-click, show distance on action bar. */
public final class LaserPointer extends SimplePolymerItem {
    private static final int USE_DURATION = 72000;
    private static final int MAX_DISTANCE = 1024;
    private static final double DAMAGE_PER_ATTACK = 0.5;
    private static final int ATTACK_COOLDOWN = 6; // 6 ticks = 0.3 seconds = 3 attacks/second
    private static final DustParticleOptions LASER_PARTICLE = new DustParticleOptions(0xff0000, 1.5f);
    private static final Map<UUID, LaserState> STATES = new HashMap<>();
    private static LaserPointer item;

    private static final class LaserState {
        final ServerLevel world;
        final InteractionHand hand;
        ItemStack stack;
        BlockPos targetBlock;
        boolean attacking;
        int attackTicks;
        int lastAttackTick;

        LaserState(ServerLevel world, InteractionHand hand, ItemStack stack) {
            this.world = world;
            this.hand = hand;
            this.stack = stack;
            this.targetBlock = null;
            this.attacking = false;
            this.attackTicks = 0;
            this.lastAttackTick = 0;
        }
    }

    private LaserPointer(Properties properties) {
        super(properties, Items.SHIELD, true);
    }

    public static void initialize() {
        item = FunnyItems.register("laserpointer", LaserPointer::new, new Item.Properties().stacksTo(1));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(item));

        // Server tick: update laser state and deal damage
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LaserState state = STATES.get(player.getUUID());
                if (state != null && !item.tick(player, state)) {
                    STATES.remove(player.getUUID());
                }
            }
        });

        // Clean up on disconnect
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> STATES.clear());
    }

    @Override
    public void modifyBasePolymerItemStack(ItemStack out, ItemStack real, net.fabricmc.fabric.api.networking.v1.context.PacketContext context, HolderLookup.Provider lookup) {
        // Prevent unmodded clients from sending release-use packets
        out.set(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS, Items.SHIELD.components().get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isSpectator() || !player.isAlive() || player.isPassenger()) {
            return InteractionResult.FAIL;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            LaserState state = STATES.get(serverPlayer.getUUID());
            if (state == null) {
                ItemStack held = player.getItemInHand(hand);
                STATES.put(serverPlayer.getUUID(), new LaserState(serverPlayer.level(), hand, held));
            }
            serverPlayer.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player)) {
            return false;
        }
        LaserState state = STATES.remove(player.getUUID());
        if (state != null && state.world != player.level() || state == null || state.stack != stack) {
            return false;
        }
        player.stopUsingItem();
        return false;
    }

    private boolean tick(ServerPlayer player, LaserState state) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.level() != state.world) {
            return false;
        }

        // Check if player is still holding the item
        if (player.getItemInHand(state.hand) != state.stack) {
            return false;
        }

        // Raycast for target block
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(MAX_DISTANCE));

        // Simple raycast through loaded chunks
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

        if (hit.getType() == HitResult.Type.BLOCK) {
            state.targetBlock = hit.getBlockPos();
            double distance = Math.floor(hit.getLocation().distanceTo(eye));

            // Send distance to action bar
            player.sendOverlayMessage(Component.translatable("funnymod.laserpointer.distance",
                    (int) distance,
                    hit.getBlockPos().getX(),
                    hit.getBlockPos().getY(),
                    hit.getBlockPos().getZ()));

            // Make block glow (Glowstone effect)
            makeBlockGlow(state.world, hit.getBlockPos());

            // Send particles for beam
            sendBeamParticles(state.world, eye, hit.getLocation());

            // Check for creative damage
            if (player.isCreative() && player.isUsingItem()) {
                handleCreativeDamage(player, state, hit);
            }
        } else {
            state.targetBlock = null;
        }

        return true;
    }

    private void handleCreativeDamage(ServerPlayer player, LaserState state, BlockHitResult hit) {
        // Left-click attack (creative only)
        if (state.attackTicks >= ATTACK_COOLDOWN) {
            // Deal 0.5 hearts damage to target
            if (hit.getType() == HitResult.Type.BLOCK) {
                // Damage block (creative only)
                state.world.destroyBlock(hit.getBlockPos(), true);
                state.attackTicks = 0;
            }
        } else {
            state.attackTicks++;
        }
    }

    private void makeBlockGlow(ServerLevel world, BlockPos pos) {
        // Send glowstone-like particles
        world.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.5, 0.5, 0.5, 0.1);

        // Send redstone particle for daylight sensor trigger
        world.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.05);
    }

    private void sendBeamParticles(ServerLevel world, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        int segments = Math.min(64, Math.max(1, (int) (delta.length() / 1.0)));

        // Send particles along the beam
        for (int i = 1; i < segments; i++) {
            Vec3 point = from.add(delta.scale((double) i / segments));
            world.sendParticles(LASER_PARTICLE, point.x, point.y, point.z, 1, 0.05, 0.05, 0.05, 0);
        }

        // Send impact particles
        world.sendParticles(ParticleTypes.CRIT, to.x, to.y, to.z, 5, 0.3, 0.3, 0.3, 0.1);
    }
}