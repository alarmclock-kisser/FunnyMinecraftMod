package de.funnymod.pipe;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import java.util.List;

/** Vanilla-compatible two-row menu with five real slots and a protected mode button. */
final class PipeMenu extends AbstractContainerMenu {
    private static final int GRID=18, MODE_SLOT=13;
    private final ItemPipeEntity pipe;
    private final Container button=new SimpleContainer(1);
    private Boolean shownRoundRobin;

    PipeMenu(int id,Inventory player,ItemPipeEntity pipe){
        super(MenuType.GENERIC_9x2,id);this.pipe=pipe;
        var gap=new SimpleContainer(1);
        for(int row=0;row<2;row++)for(int col=0;col<9;col++){
            int index=row*9+col,x=8+18*col,y=18+18*row;
            if(row==0 && col>=2 && col<=6)addSlot(new Slot(pipe,col-2,x,y){
                @Override public boolean mayPlace(ItemStack stack){return pipe.canPlaceItem(getContainerSlot(),stack);}
            });
            else if(index==MODE_SLOT)addSlot(new Slot(button,0,x,y){
                @Override public boolean mayPlace(ItemStack stack){return false;}
                @Override public boolean mayPickup(Player player){return false;}
            });
            else addSlot(new Slot(gap,0,-1000,-1000){
                @Override public boolean isActive(){return false;}
                @Override public boolean mayPlace(ItemStack stack){return false;}
                @Override public boolean mayPickup(Player player){return false;}
            });
        }
        addStandardInventorySlots(player,8,67);
        refreshButton();
    }

    private void refreshButton(){
        boolean round=pipe.roundRobin();if(shownRoundRobin!=null && shownRoundRobin==round)return;
        shownRoundRobin=round;
        var icon=new ItemStack(round?Items.REPEATER:Items.COMPARATOR);
        icon.set(DataComponents.CUSTOM_NAME,round
                ?Component.translatableWithFallback("funnymod.pipe.mode.round_robin","Verteilung: Reihum")
                :Component.translatableWithFallback("funnymod.pipe.mode.first","Verteilung: Erstes verfügbares Ziel"));
        icon.set(DataComponents.LORE,new ItemLore(List.of(Component.translatableWithFallback(
                "funnymod.pipe.mode.toggle","Klicken: Verteilung umschalten"))));
        button.setItem(0,icon);
    }
    @Override public void broadcastChanges(){refreshButton();super.broadcastChanges();}
    @Override public void clicked(int slot,int mouse,ContainerInput action,Player player){
        if(slot==MODE_SLOT){
            if(action==ContainerInput.PICKUP && (mouse==0 || mouse==1) && stillValid(player)){
                pipe.toggleRouting();refreshButton();broadcastChanges();
            }
            return;
        }
        super.clicked(slot,mouse,action,player);
    }
    @Override public boolean stillValid(Player player){return pipe.stillValid(player);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0 || index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem() || !slot.mayPickup(player))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        boolean moved=index<GRID?moveItemStackTo(stack,GRID,GRID+36,true):moveItemStackTo(stack,2,7,false);
        if(!moved)return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return before;
    }
}
