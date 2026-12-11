package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import de.funnymod.item.FunnyItems;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Server-authoritative four-second cast; the client needs no custom packet or UI. */
public final class Hearthstone extends SimplePolymerItem {
    enum Tier { NORMAL(80,false), ETERNAL(55,false), RADIANT(26,true); final int ticks; final boolean castWhileMoving; Tier(int ticks,boolean castWhileMoving){this.ticks=ticks;this.castWhileMoving=castWhileMoving;} }
    private final Tier tier;
    private static Item eternal,radiant;
    private static final Map<UUID,Cast> CASTS=new HashMap<>();
    private record Cast(ServerLevel world,Vec3 start,InteractionHand hand,Item item,int ticks,ServerBossEvent bar,boolean castWhileMoving) {}
    private Hearthstone(Properties properties,Tier tier){super(properties,Items.SHIELD,true);this.tier=tier;}

    public static void initialize(){
        var item=FunnyItems.register("hearthstone",p->new Hearthstone(p,Tier.NORMAL),new Item.Properties().stacksTo(1));
        eternal=FunnyItems.register("eternal_hearthstone",p->new Hearthstone(p,Tier.ETERNAL),new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
        radiant=FunnyItems.register("radiant_hearthstone",p->new Hearthstone(p,Tier.RADIANT),new Item.Properties().stacksTo(1).rarity(Rarity.RARE).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab->{tab.accept(item);tab.accept(eternal);tab.accept(radiant);});
        DeathBoundHearthstone.initialize();
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var player:server.getPlayerList().getPlayers()){
                var cast=CASTS.get(player.getUUID());
                if(cast!=null && (!player.isUsingItem() || player.getUsedItemHand()!=cast.hand() || !player.getUseItem().is(cast.item())
                        || !player.isAlive() || player.isPassenger() || player.level()!=cast.world()
                        || (!cast.castWhileMoving() && player.position().distanceToSqr(cast.start())>0.01))){
                    clear(player);player.stopUsingItem();
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener,server)->clear(listener.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{for(var cast:CASTS.values())cast.bar().removeAllPlayers();CASTS.clear();});
    }
    @Override public void modifyBasePolymerItemStack(ItemStack out,ItemStack real,PacketContext context,HolderLookup.Provider lookup){
        // Vanilla must know that holding right-click starts a long use. The real
        // server item has no blocking component and cannot block damage.
        out.set(DataComponents.BLOCKS_ATTACKS,Items.SHIELD.components().get(DataComponents.BLOCKS_ATTACKS));
    }
    static boolean isEternal(ItemStack stack){return stack.is(eternal);}
    static boolean isRadiant(ItemStack stack){return stack.is(radiant);}
    @Override public int getUseDuration(ItemStack stack,LivingEntity entity){return tier.ticks;}
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack){return ItemUseAnimation.NONE;}
    @Override public InteractionResult use(Level level,Player player,InteractionHand hand){
        if(player.isSpectator() || !player.isAlive() || player.isPassenger())return InteractionResult.FAIL;
        if(player instanceof ServerPlayer sp){
            clear(sp);
            var title=Component.empty().append(sp.getItemInHand(hand).getHoverName()).append(" · Wirken");
            var bar=new ServerBossEvent(UUID.randomUUID(),title,BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.PROGRESS);
            bar.setProgress(0);bar.addPlayer(sp);CASTS.put(sp.getUUID(),new Cast(sp.level(),sp.position(),hand,this,tier.ticks,bar,tier.castWhileMoving));
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }
    @Override public void onUseTick(Level level,LivingEntity entity,ItemStack stack,int remaining){
        if(!(entity instanceof ServerPlayer player))return;
        var cast=CASTS.get(player.getUUID());if(cast==null){player.stopUsingItem();return;}
        if(!player.isAlive() || player.isPassenger() || player.level()!=cast.world() || (!cast.castWhileMoving() && player.position().distanceToSqr(cast.start())>0.01)){
            clear(player);player.stopUsingItem();return;
        }
        cast.bar().setProgress(Math.clamp((cast.ticks()-remaining+1)/(float)cast.ticks(),0,1));
        if(remaining==1){
            clear(player);nearest(player,cast.world());
            player.getCooldowns().addCooldown(stack,10);
        }
    }
    @Override public boolean releaseUsing(ItemStack stack,Level level,LivingEntity entity,int timeLeft){
        if(entity instanceof ServerPlayer player)clear(player);return false;
    }
    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity entity){
        if(entity instanceof ServerPlayer player)clear(player);return stack;
    }
    private static void clear(ServerPlayer player){var cast=CASTS.remove(player.getUUID());if(cast!=null)cast.bar().removeAllPlayers();}
    private static void nearest(ServerPlayer p,ServerLevel world){
        de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] {} teleportiere in Welt (Dimension: {})", 
            p.getName().getString(), world.dimension().identifier());

        // Finde das nächste Pad in der AKTUELLEN Welt
        var origin=p.position();
        var candidates=new ArrayList<>(PadAtlas.pads(world));
        de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] {} Pads in dieser Welt gefunden", candidates.size());

        if(candidates.isEmpty()){
            de.funnymod.FunnyMod.LOGGER.warn("[Hearthstone] Keine Pads im Atlas für Welt {} gefunden; verwende Respawn-Fallback",
                world.dimension().identifier());
            respawnFallback(p);
            return;
        }

        // Sortiere nach Distanz zum Spieler
        candidates.sort(Comparator.comparingDouble(key->{
            var pos=BlockPos.of(key);
            return origin.distanceToSqr(pos.getX()+0.5,pos.getY()+1,pos.getZ()+0.5);
        }));
        
        // Finde das erste gültige Pad
        for(var key:candidates){
            var pos=BlockPos.of(key);
            if(!world.getWorldBorder().isWithinBounds(pos))continue;

            // Prüfe ob das Pad noch existiert
            if(!world.getBlockState(pos).is(TeleportPad.BLOCK)){
                de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] Pad bei {} {} {} existiert nicht mehr, entferne aus Atlas",
                    pos.getX(), pos.getY(), pos.getZ());
                PadAtlas.change(world,pos,false);
                continue;
            }

            // Prüfe ob sichere Landung möglich ist
            if(PadMenu.safeLanding(p,world,pos)){
                de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] Teleportiere zum nächsten Pad {} {} {} in Welt {}",
                    pos.getX(), pos.getY(), pos.getZ(), world.dimension().identifier());
                PadMenu.travel(p,world,pos);
                return;
            } else {
                de.funnymod.FunnyMod.LOGGER.warn("[Hearthstone] Pad bei {} {} {} ist nicht sicher, überspringe",
                    pos.getX(), pos.getY(), pos.getZ());
            }
        }

        // Kein gültiges Pad gefunden
        de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] Kein gültiges Pad gefunden, verwende Respawn-Fallback");
        respawnFallback(p);
    }
    private static void respawnFallback(ServerPlayer player){
        de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] Respawn-Fallback für {} in Welt {}", 
            player.getName().getString(), player.level().dimension().identifier());
        
        // Finde den Respawn-Punkt
        var target=player.findRespawnPositionAndUseSpawnBlock(false,TeleportTransition.DO_NOTHING);
        
        de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] Respawn-Ziel: Welt {}, Position {} {} {}", 
            target.newLevel().dimension().identifier(), 
            target.position().x, target.position().y, target.position().z);
        
        var world=target.newLevel();
        var position=target.position();
        
        // WICHTIG: Wenn der Respawn-Punkt in einer anderen Welt ist als der Spieler,
        // dann verwende den Weltspawn der AKTUELLEN Welt (weltgebundener Hearthstone)
        ServerLevel currentWorld = player.level();
        if (world != currentWorld) {
            de.funnymod.FunnyMod.LOGGER.warn("[Hearthstone] Respawn-Punkt ist in anderer Welt ({} statt {})! Verwende Welt-Spawn.", 
                world.dimension().identifier(), currentWorld.dimension().identifier());
            
            // Verwende den Weltspawn der aktuellen Welt aus deren RespawnData
            var respawnData = currentWorld.getRespawnData();
            if (respawnData != null) {
                position = Vec3.atCenterOf(respawnData.pos());
                world = currentWorld;
                de.funnymod.FunnyMod.LOGGER.info("[Hearthstone] Neuer Welt-Spawn: {} {} {}", 
                    position.x, position.y, position.z);
            }
        }
        
        var feet=BlockPos.containing(position);
        var box=player.getBoundingBox().move(position.x-player.getX(),position.y-player.getY(),position.z-player.getZ());
        if(!world.getWorldBorder().isWithinBounds(feet) || !world.noCollision(null,box)
                || world.noCollision(null,box.move(0,-0.05,0))
                || !world.getFluidState(feet).isEmpty() || !world.getFluidState(feet.above()).isEmpty()
                || world.getBlockState(feet).is(BlockTags.FIRE) || world.getBlockState(feet.above()).is(BlockTags.FIRE)){
            player.sendSystemMessage(Component.translatableWithFallback("funnymod.hearthstone.unsafe_spawn",
                    "Der Wiederbelebungspunkt ist nicht sicher erreichbar."));return;
        }
        if(player.teleportTo(world,position.x,position.y,position.z,Set.of(),target.yRot(),target.xRot(),true)){
            player.setDeltaMovement(Vec3.ZERO);player.resetFallDistance();
            if(target.missingRespawnBlock())player.sendSystemMessage(Component.translatableWithFallback(
                    "funnymod.hearthstone.missing_spawn","Bett oder Wiederbelebungsanker nicht verfügbar – zum Weltspawn gereist."));
        }
    }
}
