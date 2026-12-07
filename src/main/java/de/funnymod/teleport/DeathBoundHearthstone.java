package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.gamerules.GameRules;
import java.util.*;

/** Persist undelivered protected stones on the player, never in a global cache. */
public final class DeathBoundHearthstone {
    private static final int CURSOR=255;
    private static final AttachmentType<List<ItemStackWithSlot>> PENDING=AttachmentRegistry.<List<ItemStackWithSlot>>builder()
            .persistent(ItemStackWithSlot.CODEC.listOf()).copyOnDeath().buildAndRegister(FunnyMod.id("protected_hearthstones"));
    private DeathBoundHearthstone() {}
    static void initialize(){
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer,newPlayer,alive)->{
            if(oldPlayer!=newPlayer){
                // Also works if another callback runs before Fabric's attachment copy.
                if(newPlayer.getAttached(PENDING)==null && oldPlayer.getAttached(PENDING)!=null)newPlayer.setAttached(PENDING,oldPlayer.getAttached(PENDING));
                oldPlayer.removeAttached(PENDING);
            }
            restore(newPlayer);
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var player:server.getPlayerList().getPlayers())if(player.isAlive() && player.hasAttached(PENDING))restore(player);
        });
    }
    public static void capture(ServerPlayer player){
        var saved=new ArrayList<>(player.getAttachedOrElse(PENDING,List.of()));var inv=player.getInventory();
        if(!player.level().getGameRules().get(GameRules.KEEP_INVENTORY)){
            for(int i=0;i<inv.getContainerSize();i++){
                var stack=inv.getItem(i);
                if(Hearthstone.isRadiant(stack) || (i==Inventory.SLOT_OFFHAND && Hearthstone.isEternal(stack))){
                    saved.add(new ItemStackWithSlot(i,inv.removeItemNoUpdate(i)));
                }
            }
            inv.setChanged();
        }
        // A radiant item held by the mouse cursor is not in the player inventory.
        var cursor=player.containerMenu.getCarried();
        if(Hearthstone.isRadiant(cursor)){saved.add(new ItemStackWithSlot(CURSOR,cursor.copy()));player.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);}
        if(!saved.isEmpty())player.setAttached(PENDING,List.copyOf(saved));
    }
    private static void restore(ServerPlayer player){
        var saved=player.getAttached(PENDING);if(saved==null || !player.isAlive())return;
        var inv=player.getInventory();var remain=new ArrayList<ItemStackWithSlot>();
        for(var entry:saved){
            var stack=entry.stack().copy();int slot=entry.slot();
            if(slot<inv.getContainerSize() && inv.getItem(slot).isEmpty())inv.setItem(slot,stack);
            else {inv.add(stack);if(!stack.isEmpty())remain.add(new ItemStackWithSlot(slot,stack));}
        }
        if(remain.isEmpty())player.removeAttached(PENDING);else player.setAttached(PENDING,List.copyOf(remain));
        inv.setChanged();
    }
}
