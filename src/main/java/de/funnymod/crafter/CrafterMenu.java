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

/** Custom layout: isolated reference, centered 3x3 inputs, and centered 8x3 outputs. */
public final class CrafterMenu extends AbstractContainerMenu {
    public static final String SKIN="\ue301\ue300\ue302";
    static final int MENU_SLOTS=54,INPUT_FIRST=1,INPUT_END=10;
    static final int PANEL_WIDTH=176,PANEL_HEIGHT=222,SLOT_STEP=18;
    static final int REFERENCE_X=8,REFERENCE_Y=36;
    static final int INPUT_X=62,INPUT_Y=18;
    static final int OUTPUT_X=16,OUTPUT_Y=78,OUTPUT_COLUMNS=8;
    static final int INVENTORY_X=8,INVENTORY_Y=145,INVENTORY_LABEL_Y=134;
    private final Container machine;
    static Component title(Component name){
        var skin=Component.literal(SKIN).withStyle(s->s.withFont(new FontDescription.Resource(FunnyMod.id("crafter_gui"))).withColor(0xffffff));
        return Component.empty().append(skin).append(name);
    }
    CrafterMenu(int id,Inventory player,CrafterEntity machine){
        this(id,player,(Container)machine);
    }
    private CrafterMenu(int id,Inventory player,Container machine){
        super(MenuType.GENERIC_9x6,id);this.machine=machine;var gap=new SimpleContainer(1);
        // Add real machine slots first, in the same order as the block entity:
        // reference, 3x3 inputs, then the 24 output slots.
        addSlot(new Slot(machine,CrafterEntity.REFERENCE,REFERENCE_X,REFERENCE_Y){
            @Override public int getMaxStackSize(){return 1;}
            @Override public int getMaxStackSize(ItemStack stack){return 1;}
        });
        for(int i=0;i<9;i++){
            int row=i/3,col=i%3;
            addSlot(new Slot(machine,CrafterEntity.INPUT+i,INPUT_X+SLOT_STEP*col,INPUT_Y+SLOT_STEP*row));
        }
        for(int i=0;i<CrafterEntity.OUTPUT_COUNT;i++){
            int row=i/OUTPUT_COLUMNS,col=i%OUTPUT_COLUMNS;
            addSlot(new Slot(machine,CrafterEntity.OUTPUT+i,OUTPUT_X+SLOT_STEP*col,OUTPUT_Y+SLOT_STEP*row){
                @Override public boolean mayPlace(ItemStack stack){return false;}
            });
        }
        // Generic 9x6 menu needs 54 slots. Keep unused ones out of view and inactive.
        while(slots.size()<MENU_SLOTS)addSlot(new Slot(gap,0,-1000,-1000){
                @Override public boolean isActive(){return false;}
                @Override public boolean mayPlace(ItemStack stack){return false;}
                @Override public boolean mayPickup(Player p){return false;}
            });
        addStandardInventorySlots(player,INVENTORY_X,INVENTORY_Y);
    }
    public static CrafterMenu client(int id,Inventory player){
        return new CrafterMenu(id,player,new SimpleContainer(CrafterEntity.SIZE));
    }
    @Override public boolean stillValid(Player player){return machine.stillValid(player);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0 || index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem() || !slot.mayPickup(player))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        boolean moved=index<MENU_SLOTS?moveItemStackTo(stack,MENU_SLOTS,MENU_SLOTS+36,true):moveItemStackTo(stack,INPUT_FIRST,INPUT_END,false);
        if(!moved)return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return before;
    }
}
