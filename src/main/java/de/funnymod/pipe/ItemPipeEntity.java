package de.funnymod.pipe;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

/** Five-slot bidirectional pipe. Per-stack ingress prevents returning items to their source. */
public final class ItemPipeEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    private static final int SIZE=5, DELAY=3;
    private static final int[] SLOTS={0,1,2,3,4};
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private final Direction[] from=new Direction[SIZE], pendingFrom=new Direction[SIZE];
    private final long[] ready=new long[SIZE];
    private final ItemStack[] seen={ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY};
    private long nextTransfer;
    private boolean roundRobin;
    private int nextDirection;
    ItemPipeEntity(BlockPos pos,BlockState state){super(ItemPipeBlock.ENTITY,pos,state);}
    @Override public int getContainerSize(){return SIZE;}
    @Override protected NonNullList<ItemStack> getItems(){return items;}
    @Override protected void setItems(NonNullList<ItemStack> stacks){items=stacks;}
    @Override protected Component getDefaultName(){return selective()
            ?Component.translatableWithFallback("block.funnymod.selective_item_pipe","Selektives Itemrohr")
            :Component.translatableWithFallback("block.funnymod.item_pipe","Itemrohr");}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory player){return new PipeMenu(id,player,this);}
    boolean roundRobin(){return roundRobin;}
    void toggleRouting(){roundRobin=!roundRobin;nextDirection=0;setChanged();}
    private boolean selective(){return getBlockState().getBlock() instanceof ItemPipeBlock block && block.isSelective();}
    private int anchorSlot(){for(int i=0;i<SIZE;i++)if(!getItem(i).isEmpty())return i;return -1;}
    private Item filterItem(){int anchor=anchorSlot();return anchor<0?null:getItem(anchor).getItem();}
    @Override public boolean canPlaceItem(int slot,ItemStack stack){
        if(slot<0 || slot>=SIZE)return false;
        if(!selective() || stack.isEmpty())return true;
        Item filter=filterItem();return filter==null || stack.is(filter);
    }
    @Override public int[] getSlotsForFace(Direction side){return SLOTS;}
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side){
        if(side==null || !canPlaceItem(slot,stack))return false;
        // Never merge opposite flows into one stack: their return directions differ.
        if(!getItem(slot).isEmpty() && from[slot]!=side)return false;
        if(getItem(slot).isEmpty())pendingFrom[slot]=side;
        return true;
    }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side){
        if(!(level instanceof ServerLevel world) || side==null || world.getGameTime()<ready[slot] || side==from[slot] || feedsUs(world,side))return false;
        // Automation may request a whole stack, so never expose the anchor slot
        // for external extraction. Manual GUI access remains unrestricted.
        if(selective()){
            var filter=filterItem();if(filter==null || slot==anchorSlot() || !getItem(slot).is(filter))return false;
        }
        var pos=worldPosition.relative(side);
        // The pipe pushes into output hoppers itself. Letting a hopper pull independently
        // would bypass the configured distribution mode and steal every item below it.
        return world.hasChunkAt(pos) && !(world.getBlockState(pos).getBlock() instanceof HopperBlock);
    }
    @Override public void setItem(int slot,ItemStack stack){
        boolean wasEmpty=getItem(slot).isEmpty();super.setItem(slot,stack);
        if(wasEmpty && !stack.isEmpty())from[slot]=pendingFrom[slot];
        pendingFrom[slot]=null;
        if(stack.isEmpty())from[slot]=null;
        if(level instanceof ServerLevel world && !stack.isEmpty())ready[slot]=world.getGameTime()+DELAY;
        seen[slot]=stack.copy();
    }
    @Override protected void saveAdditional(ValueOutput out){
        super.saveAdditional(out);ContainerHelper.saveAllItems(out,items);
        out.putBoolean("funnymod:round_robin",roundRobin);out.putInt("funnymod:next_direction",nextDirection);
        for(int i=0;i<SIZE;i++)if(!getItem(i).isEmpty() && from[i]!=null)out.putInt("funnymod:ingress_"+i,from[i].get3DDataValue());
    }
    @Override protected void loadAdditional(ValueInput in){
        super.loadAdditional(in);items=NonNullList.withSize(SIZE,ItemStack.EMPTY);ContainerHelper.loadAllItems(in,items);
        roundRobin=in.getBooleanOr("funnymod:round_robin",false);nextDirection=Math.floorMod(in.getIntOr("funnymod:next_direction",0),6);
        for(int i=0;i<SIZE;i++){int index=in.getIntOr("funnymod:ingress_"+i,-1);from[i]=index>=0&&index<6?Direction.from3DDataValue(index):null;seen[i]=ItemStack.EMPTY;ready[i]=0;}
    }
    static void tick(Level level,BlockPos pos,BlockState state,ItemPipeEntity pipe){pipe.forward((ServerLevel)level);}
    private void forward(ServerLevel world){
        long now=world.getGameTime();
        for(int i=0;i<SIZE;i++){
            var cur=getItem(i);var old=seen[i];
            if(cur.isEmpty()){from[i]=null;ready[i]=0;}
            // Appending to an existing stack must not continually postpone the
            // older items; nextTransfer paces the remaining queue afterwards.
            else if(old.isEmpty() || !ItemStack.isSameItemSameComponents(cur,old))ready[i]=now+DELAY;
            seen[i]=cur.copy();
        }
        if(now<nextTransfer)return;
        boolean attempted=false;
        for(int i=0;i<SIZE;i++)if(!getItem(i).isEmpty() && now>=ready[i]){
            attempted=true;
            if(transfer(world,i)){nextTransfer=now+DELAY;return;}
        }
        // A completely blocked network should not be rescanned every game tick.
        if(attempted)nextTransfer=now+DELAY;
    }
    private boolean transfer(ServerLevel world,int slot){
        var ingress=from[slot];var candidates=new ArrayList<Direction>();
        if(selective()){
            var filter=filterItem();if(filter==null || !getItem(slot).is(filter) || slot==anchorSlot() && getItem(slot).getCount()<=1)return false;
        }
        // A matching selective side branch must be considered before the straight
        // bus in first-available mode, otherwise it could never sort that bus.
        for(Direction side:Direction.values())if(side!=ingress && selectiveAccepts(world,side,getItem(slot)))candidates.add(side);
        // A directly attached inventory is a destination; continue straight through a pipe otherwise.
        for(Direction side:Direction.values())if(side!=ingress && outputInventory(world,side)!=null && !candidates.contains(side))candidates.add(side);
        if(ingress!=null && pipeAt(world,ingress.getOpposite()) && !candidates.contains(ingress.getOpposite()))candidates.add(ingress.getOpposite());
        for(Direction side:Direction.values())if(side!=ingress && !candidates.contains(side) && pipeAt(world,side))candidates.add(side);
        if(candidates.size()>1)candidates.removeIf(side->pipeAt(world,side) && inputOnlyBranch(world,side));
        if(roundRobin)candidates.sort(Comparator.comparingInt(side->Math.floorMod(side.get3DDataValue()-nextDirection,6)));
        for(Direction side:candidates){
            var at=worldPosition.relative(side);Container dest=outputInventory(world,side);
            if(dest==null && pipeAt(world,side))dest=(Container)world.getBlockEntity(at);
            if(dest==null)continue;
            var one=getItem(slot).copyWithCount(1);
            if(HopperBlockEntity.addItem(this,dest,one,side.getOpposite()).isEmpty()){
                getItem(slot).shrink(1);if(getItem(slot).isEmpty())from[slot]=null;
                if(roundRobin)nextDirection=(side.get3DDataValue()+1)%6;
                seen[slot]=getItem(slot).copy();setChanged();return true;
            }
        }
        return false;
    }
    private boolean pipeAt(ServerLevel world,Direction dir){var pos=worldPosition.relative(dir);return world.hasChunkAt(pos)&&world.getBlockEntity(pos) instanceof ItemPipeEntity;}
    private boolean selectiveAccepts(ServerLevel world,Direction dir,ItemStack stack){
        var pos=worldPosition.relative(dir);if(!world.hasChunkAt(pos))return false;
        return world.getBlockEntity(pos) instanceof ItemPipeEntity pipe && pipe.selective() && pipe.canPlaceItem(0,stack);
    }
    private boolean feedsUs(ServerLevel world,Direction dir){
        var pos=worldPosition.relative(dir);if(!world.hasChunkAt(pos))return false;
        var state=world.getBlockState(pos);
        return state.getBlock() instanceof HopperBlock && state.getValue(HopperBlock.FACING)==dir.getOpposite();
    }
    private Container outputInventory(ServerLevel world,Direction dir){
        var pos=worldPosition.relative(dir);if(!world.hasChunkAt(pos) || feedsUs(world,dir))return null;
        var state=world.getBlockState(pos);if(state.getBlock() instanceof ItemPipeBlock)return null;
        if(state.getBlock() instanceof ChestBlock chest)return ChestBlock.getContainer(chest,state,world,pos,true);
        return world.getBlockEntity(pos) instanceof Container container?container:null;
    }

    /** Avoid routing into another hopper's input line when a junction has several inputs.
     * Unloaded chunks are treated as closed; no remote chunks are loaded here. */
    private boolean inputOnlyBranch(ServerLevel world,Direction direction){
        var visited=new HashSet<BlockPos>();var queue=new ArrayDeque<BlockPos>();
        visited.add(worldPosition);queue.add(worldPosition.relative(direction));boolean sawFeeder=false;
        while(!queue.isEmpty()){
            var pos=queue.removeFirst();if(!visited.add(pos))continue;
            if(visited.size()>256)return false;
            if(!world.hasChunkAt(pos))continue;
            if(!(world.getBlockEntity(pos) instanceof ItemPipeEntity pipe))continue;
            for(Direction side:Direction.values()){
                var next=pos.relative(side);if(visited.contains(next))continue;
                if(!world.hasChunkAt(next))continue;
                if(pipe.feedsUs(world,side)){sawFeeder=true;continue;}
                if(pipe.pipeAt(world,side)){queue.addLast(next);continue;}
                if(pipe.outputInventory(world,side)!=null)return false;
            }
        }
        return sawFeeder;
    }
}
