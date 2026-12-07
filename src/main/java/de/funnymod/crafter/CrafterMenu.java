package de.funnymod.crafter;

import de.funnymod.FunnyMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Vanilla six-row menu: one reference, nine inputs, sixteen outputs. */
final class CrafterMenu extends AbstractContainerMenu {
    private static final int GRID=54,INPUT_FIRST=9;
    private final Container machine;
    static Component title(Component name){
        var skin=Component.literal("\ue301\ue300\ue302").withStyle(s->s.withFont(new FontDescription.Resource(FunnyMod.id("crafter_gui"))).withColor(0xffffff));
        return Component.empty().append(skin).append(name);
    }
    CrafterMenu(int id,Inventory player,CrafterEntity machine){
        super(MenuType.GENERIC_9x6,id);this.machine=machine;var gap=new SimpleContainer(1);
        for(int row=0;row<6;row++)for(int col=0;col<9;col++){
            int x=8+18*col,y=18+18*row;
            if(row==0 && col==4)addSlot(new Slot(machine,CrafterEntity.REFERENCE,x,y){
                @Override public int getMaxStackSize(){return 1;}
                @Override public int getMaxStackSize(ItemStack stack){return 1;}
            });
            else if(row==1)addSlot(new Slot(machine,CrafterEntity.INPUT+col,x,y));
            else if(row>=2 && col>=2 && col<6)addSlot(new Slot(machine,CrafterEntity.OUTPUT+(row-2)*4+col-2,x,y){
                @Override public boolean mayPlace(ItemStack stack){return false;}
            });
            else addSlot(new Slot(gap,0,-1000,-1000){
                @Override public boolean isActive(){return false;}
                @Override public boolean mayPlace(ItemStack stack){return false;}
                @Override public boolean mayPickup(Player p){return false;}
            });
        }
        addStandardInventorySlots(player,8,139);
    }
    @Override public boolean stillValid(Player player){return machine.stillValid(player);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0 || index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem() || !slot.mayPickup(player))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        boolean moved=index<GRID?moveItemStackTo(stack,GRID,GRID+36,true):moveItemStackTo(stack,INPUT_FIRST,INPUT_FIRST+9,false);
        if(!moved)return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return before;
    }
}
