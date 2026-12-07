package de.funnymod.placer;

import de.funnymod.FunnyMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

/** Both screens share vanilla packet indices; only the 4x4 area addresses machine storage. */
public final class PlacerMenu extends AbstractContainerMenu {
    public static final String SKIN="\ue211\ue210\ue212";
    static Component title(Component name){
        return Component.empty().append(Component.literal(SKIN).withStyle(s->s.withFont(new FontDescription.Resource(FunnyMod.id("placer_gui"))).withColor(0xffffff))).append(name);
    }
    private final Container placer;
    PlacerMenu(int id,Inventory player,PlacerEntity placer){
        this(id,player,placer,false);
    }
    public static PlacerMenu client(int id,Inventory player){return new PlacerMenu(id,player,new SimpleContainer(16),true);}
    private PlacerMenu(int id,Inventory player,Container placer,boolean compact){
        super(MenuType.GENERIC_9x4,id);this.placer=placer;
        var gap=new SimpleContainer(1);
        for(int row=0;row<4;row++)for(int col=0;col<9;col++){
            int x=8+18*col+(compact?9:0),y=18+18*row;
            if(col>=2 && col<=5)addSlot(new Slot(placer,row*4+col-2,x,y){@Override public boolean mayPlace(ItemStack s){return s.getItem() instanceof BlockItem;}});
            else addSlot(new Slot(gap,0,-1000,-1000){@Override public boolean isActive(){return false;}@Override public boolean mayPlace(ItemStack s){return false;}@Override public boolean mayPickup(Player p){return false;}});
        }
        addStandardInventorySlots(player,8,103);
    }
    @Override public boolean stillValid(Player p){return placer.stillValid(p);}
    @Override public ItemStack quickMoveStack(Player p,int index){var slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(p))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();boolean moved=false;
        if(index<36)moved=moveItemStackTo(stack,36,72,true);
        else if(stack.getItem() instanceof BlockItem)for(int row=0;row<4&&!stack.isEmpty();row++)moved|=moveItemStackTo(stack,row*9+2,row*9+6,true);
        if(!moved)return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(p,stack);return before;
    }
}
