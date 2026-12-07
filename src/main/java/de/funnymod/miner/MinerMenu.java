package de.funnymod.miner;

import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import de.funnymod.FunnyMod;

/** Vanilla six-row menu; the resource pack masks unused grid positions without filler items. */
public final class MinerMenu extends AbstractContainerMenu {
    private static final int GRID=54, FIRST_INPUT=2;
    public static final String SKIN="\ue201\ue200\ue202";
    static Component title(Component name){
        var skin=Component.literal(SKIN).withStyle(s->s.withFont(new FontDescription.Resource(FunnyMod.id("worker_gui"))).withColor(0xffffff));
        return Component.empty().append(skin).append(name);
    }
    private final Container machine;
    public static MinerMenu client(int id,Inventory player){return new MinerMenu(id,player,new SimpleContainer(MinerEntity.SIZE));}
    MinerMenu(int id,Inventory player,MinerEntity machine){
        this(id,player,(Container)machine);
    }
    private MinerMenu(int id,Inventory player,Container machine){
        super(MenuType.GENERIC_9x6,id);this.machine=machine;
        var gap=new SimpleContainer(1);
        for(int row=0;row<6;row++)for(int col=0;col<9;col++){
            int x=8+18*col,y=18+18*row;
            if(row==0 && col>=FIRST_INPUT && col<FIRST_INPUT+MinerEntity.GEAR)addSlot(new Slot(machine,col-FIRST_INPUT,x,y){@Override public boolean mayPlace(ItemStack s){return MinerEntity.isEquipment(s);}});
            else if(row>=2 && col>=2 && col<6)addSlot(new Slot(machine,MinerEntity.GEAR+(row-2)*4+col-2,x,y));
            else addSlot(new Slot(gap,0,-1000,-1000){@Override public boolean isActive(){return false;}@Override public boolean mayPlace(ItemStack s){return false;}@Override public boolean mayPickup(Player p){return false;}});
        }
        addStandardInventorySlots(player,8,139);
    }
    @Override public boolean stillValid(Player p){return machine.stillValid(p);}
    @Override public ItemStack quickMoveStack(Player p,int index){var slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(p))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();boolean moved=false;
        if(index<GRID)moved=moveItemStackTo(stack,GRID,GRID+36,true);
        else if(MinerEntity.isEquipment(stack))moved=moveItemStackTo(stack,FIRST_INPUT,FIRST_INPUT+MinerEntity.GEAR,true);
        if(!moved)return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(p,stack);return before;
    }
}
