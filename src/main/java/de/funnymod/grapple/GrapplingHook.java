package de.funnymod.grapple;

import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side hook simulation; vanilla clients see its particles and item model. */
public final class GrapplingHook extends SimplePolymerItem {
    private static final int USE_DURATION = 72000;
    private static final int FULL_CHARGE_TICKS = 20;
    // At 45 degrees this speed and gravity reach about 384 blocks on level ground (3x the old range).
    private static final double FULL_SPEED = 4.8;
    private static final double GRAVITY = 0.06;
    private static final double MAX_ROPE_LENGTH = 1152.0;
    private static final DustParticleOptions ROPE = new DustParticleOptions(0xb9a797, 0.8f);
    // Bright glowing tip so the flying hook is clearly visible against any background.
    private static final DustParticleOptions ARROW_GLOW = new DustParticleOptions(0x8be9fd, 2.0f);
    private static final Map<UUID, Hook> HOOKS = new HashMap<>();
    private static final Map<UUID, Charge> CHARGES = new HashMap<>();
    private static GrapplingHook item;

    private record Charge(ServerLevel world, InteractionHand hand, ItemStack stack) {}

    private static final class Hook {
        final ServerLevel world;
        final InteractionHand hand;
        final Vec3 origin;
        Vec3 position;
        Vec3 velocity;
        BlockPos anchor;
        boolean pulling;
        int ticks;
        int pullTicks;
        int stuckTicks;
        double lastDistance = Double.POSITIVE_INFINITY;

        Hook(ServerPlayer player, InteractionHand hand, double speed) {
            this.world = player.level();
            this.hand = hand;
            this.origin = player.getEyePosition();
            this.position = origin;
            this.velocity = player.getLookAngle().scale(speed);
        }
    }

    private GrapplingHook(Properties properties) { super(properties, Items.SHIELD, true); }

    public static void initialize() {
        item = FunnyItems.register("grappling_hook", GrapplingHook::new, new Item.Properties().stacksTo(1));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(item));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                Hook hook = HOOKS.get(player.getUUID());
                if (hook != null && !tick(player, hook)) HOOKS.remove(player.getUUID());
                Charge charge = CHARGES.get(player.getUUID());
                if (charge != null && (!player.isAlive() || player.isSpectator() || player.isPassenger()
                        || player.level() != charge.world() || !player.isUsingItem()
                        || player.getUsedItemHand() != charge.hand() || player.getItemInHand(charge.hand()) != charge.stack())) {
                    CHARGES.remove(player.getUUID());
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            HOOKS.remove(listener.player.getUUID());
            CHARGES.remove(listener.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { HOOKS.clear(); CHARGES.clear(); });
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
                player instanceof ServerPlayer sp && release(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, target, hit) ->
                player instanceof ServerPlayer sp && release(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    @Override public void modifyBasePolymerItemStack(ItemStack out, ItemStack real, PacketContext context, HolderLookup.Provider lookup) {
        // Make an unmodded client send the release-use packet instead of repeating a held click.
        // Only the client representation gets this component; the real item cannot block damage.
        out.set(DataComponents.BLOCKS_ATTACKS, Items.SHIELD.components().get(DataComponents.BLOCKS_ATTACKS));
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return USE_DURATION; }
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.NONE; }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isSpectator() || !player.isAlive() || player.isPassenger()) return InteractionResult.FAIL;
        if (player instanceof ServerPlayer serverPlayer) {
            Hook hook = HOOKS.get(player.getUUID());
            if (hook == null) {
                Charge charge = CHARGES.get(player.getUUID());
                ItemStack held = player.getItemInHand(hand);
                if (charge == null || charge.world() != serverPlayer.level() || charge.hand() != hand || charge.stack() != held)
                    CHARGES.put(player.getUUID(), new Charge(serverPlayer.level(), hand, held));
            } else if (hook.hand == hand && hook.anchor != null && !hook.pulling) {
                hook.pulling = true;
                level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 0.5f, 1.2f);
            }
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(entity instanceof ServerPlayer player)) return;
        Charge charge = CHARGES.get(player.getUUID());
        if (charge == null || charge.world() != level || charge.hand() != player.getUsedItemHand() || charge.stack() != stack) return;
        int elapsed = Math.clamp(USE_DURATION - remaining, 0, FULL_CHARGE_TICKS);
        if (elapsed % 5 == 0 && (elapsed < FULL_CHARGE_TICKS || remaining == USE_DURATION - FULL_CHARGE_TICKS)) {
            player.sendOverlayMessage(Component.translatable("funnymod.grappling_hook.charge", elapsed * 100 / FULL_CHARGE_TICKS));
        }
    }

    @Override public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!(entity instanceof ServerPlayer player)) return false;
        Charge charge = CHARGES.remove(player.getUUID());
        if (charge == null || charge.world() != player.level() || charge.stack() != stack
                || player.getItemInHand(charge.hand()) != stack || player.getUsedItemHand() != charge.hand()
                || !player.isAlive() || player.isSpectator() || player.isPassenger() || HOOKS.containsKey(player.getUUID())) return false;
        double progress = Math.clamp((USE_DURATION - remaining) / (double) FULL_CHARGE_TICKS, 0.0, 1.0);
        double speed = FULL_SPEED * (0.25 + 0.75 * progress);
        HOOKS.put(player.getUUID(), new Hook(player, charge.hand(), speed));
        level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.6f, 1.3f);
        return false;
    }

    /** Called for an ordinary client-side attack swing, including a swing into empty air. */
    public static void onAttackSwing(ServerPlayer player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND) release(player);
    }

    private static boolean release(ServerPlayer player) {
        boolean removed = HOOKS.remove(player.getUUID()) != null;
        if (CHARGES.remove(player.getUUID()) != null) {
            player.stopUsingItem();
            removed = true;
        }
        if (!removed) return false;
        player.level().playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 0.5f, 0.8f);
        return true;
    }

    private static boolean tick(ServerPlayer player, Hook hook) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.level() != hook.world
                || !player.getItemInHand(hook.hand).is(item)) return false;
        ++hook.ticks;
        if (hook.anchor == null) {
            Vec3 next = hook.position.add(hook.velocity);
            boolean atLimit = hook.origin.distanceTo(next) > MAX_ROPE_LENGTH;
            if (atLimit) {
                double low = 0, high = 1;
                for (int i = 0; i < 16; i++) {
                    double mid = (low + high) / 2;
                    if (hook.origin.distanceTo(hook.position.add(hook.velocity.scale(mid))) <= MAX_ROPE_LENGTH) low = mid;
                    else high = mid;
                }
                next = hook.position.add(hook.velocity.scale(low));
            }
            if (!hook.world.hasChunkAt(BlockPos.containing(next))) return false;
            var hit = hook.world.clip(new ClipContext(hook.position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                hook.anchor = hit.getBlockPos();
                hook.position = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(0.12));
                hook.world.playSound(null, hook.anchor, SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.7f, 1.2f);
                double blocksAway = hook.origin.distanceTo(Vec3.atCenterOf(hook.anchor));
                player.sendOverlayMessage(Component.translatable("funnymod.grappling_hook.hit", Math.round(blocksAway)));
            } else {
                hook.position = next;
                if (atLimit) return false;
                hook.velocity = hook.velocity.add(0, -GRAVITY, 0);
            }
            // Glowing arrow tip only; no rope or spark trail while the hook is still flying.
            hook.world.sendParticles(ARROW_GLOW, hook.position.x, hook.position.y, hook.position.z, 1, 0, 0, 0, 0);
        } else {
            if (!hook.world.hasChunkAt(hook.anchor) || hook.world.getBlockState(hook.anchor).getCollisionShape(hook.world, hook.anchor).isEmpty()) return false;
            Vec3 eye = player.getEyePosition();
            double distance = eye.distanceTo(hook.position);
            if (distance > MAX_ROPE_LENGTH + 4) return false;
            // Release if another block cuts the rope, even while waiting to pull.
            if (hook.world.clip(new ClipContext(eye, hook.position, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.BLOCK) return false;
            if (hook.pulling) {
                if (distance < 1.6 || ++hook.pullTicks > 400) return false;
                hook.stuckTicks = distance >= hook.lastDistance - 0.015 ? hook.stuckTicks + 1 : 0;
                hook.lastDistance = distance;
                if (hook.stuckTicks > 15) return false;
                Vec3 pull = hook.position.subtract(eye).normalize().scale(2.55);
                Vec3 vel = player.getDeltaMovement().scale(0.3).add(pull);
                // Sicherheitsbegrenzung: Auf großen Distanzen darf kein zu hoher
                // Schwung aufgebaut werden, damit man nicht wild durch die Luft
                // gewirbelt wird.
                double maxSpeed = 1.6;
                if (vel.length() > maxSpeed) {
                    vel = vel.normalize().scale(maxSpeed);
                }
                // Nach oben bleibt der Auftrieb begrenzt: Am Hookziel steigt man
                // rund 2 Blöcke hoch, um an Kanten heraufzukommen und sich seitlich
                // oben drauf zu landen – ohne je zu weit weg geschleudert zu werden.
                double maxUpward = 0.6;
                if (vel.y > maxUpward) {
                    vel = new Vec3(vel.x, maxUpward, vel.z);
                }
                player.setDeltaMovement(vel);
                player.hurtMarked = true;
                player.resetFallDistance();
            }
        }
        if (hook.anchor != null && (hook.ticks & 1) == 0) drawRope(hook.world, player.getEyePosition(), hook.position);
        return true;
    }

    private static void drawRope(ServerLevel world, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        int segments = Math.min(48, Math.max(1, (int) (delta.length() / 1.5)));
        for (int i = 1; i < segments; i++) {
            Vec3 point = from.add(delta.scale((double) i / segments));
            world.sendParticles(ROPE, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }
}
