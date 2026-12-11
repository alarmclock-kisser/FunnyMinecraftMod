package de.funnymod.miner;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import de.funnymod.machine.MachineChunkLoader;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.*;

public final class MinerEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    private static final AtomicInteger NEXT_BREAKER=new AtomicInteger(-1);
    static final int GEAR=5, OUTPUT=16, SIZE=GEAR+OUTPUT;
    private static final int[] ORDER={0,1,2,3,4};
    private static final int[] EXPOSED=java.util.stream.IntStream.range(0,SIZE).toArray();
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private final int breaker=NEXT_BREAKER.getAndDecrement();
    private BlockPos target; private BlockState working; private ItemStack tool=ItemStack.EMPTY;
    private int toolSlot=-1,stage=-1,retry; private float progress;
    private int outputSide=-1,formerToolSides;
    private List<ItemStack> pending; private CropHarvest harvest;

    private record NeighborChest(Direction side,Container inv) {}
    private record PlannedChest(NeighborChest chest,Staging staged) {}

    MinerEntity(BlockPos pos,BlockState state){super(AutoMiner.ENTITY,pos,state);}
    @Override public int getContainerSize(){return SIZE;}
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return slot>=0 && slot<SIZE && (slot>=GEAR || isEquipment(stack));}
    static boolean isEquipment(ItemStack stack){
        if(stack.is(ItemTags.PICKAXES)||isTool(stack))return true;
        if(!(stack.getItem() instanceof BlockItem item))return false;
        var b=item.getBlock();return b instanceof CropBlock || b.defaultBlockState().is(BlockTags.CROPS) || b==Blocks.COCOA || b==Blocks.NETHER_WART;
    }
    private static boolean isTool(ItemStack stack){return stack.get(DataComponents.TOOL)!=null;}
    @Override public int[] getSlotsForFace(Direction side){return EXPOSED;}
    // Hoppers supply equipment only; output remains extractable and manually editable.
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side){return slot<GEAR && canPlaceItem(slot,stack);}
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side){return slot>=GEAR;}
    @Override protected NonNullList<ItemStack> getItems(){return items;}
    @Override protected void setItems(NonNullList<ItemStack> list){items=list;}
    @Override protected Component getDefaultName(){return Component.translatableWithFallback("block.funnymod.auto_miner","Worker (V1)");}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inv){return new MinerMenu(id,inv,this);}
    @Override public Component getDisplayName(){return MinerMenu.title(getName());}
    @Override protected void saveAdditional(ValueOutput out){super.saveAdditional(out);out.putInt("funnymod:worker_layout",2);
        out.putInt("funnymod:worker_output_side",outputSide);out.putInt("funnymod:worker_tool_chest_sides",formerToolSides);ContainerHelper.saveAllItems(out,items);}
    @Override protected void loadAdditional(ValueInput in){
        super.loadAdditional(in);items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        outputSide=in.getIntOr("funnymod:worker_output_side",-1);if(outputSide<0||outputSide>=6)outputSide=-1;
        formerToolSides=in.getIntOr("funnymod:worker_tool_chest_sides",0)&63;
        if(in.getIntOr("funnymod:worker_layout",1)>=2){ContainerHelper.loadAllItems(in,items);return;}
        var old=NonNullList.withSize(14,ItemStack.EMPTY);ContainerHelper.loadAllItems(in,old);
        for(int i=0;i<5;i++)items.set(GEAR+i,old.get(9+i));
        // Read the old 3x3 row by row into the new input row; keep surplus items for pickup.
        int used=0,overflow=GEAR+5;
        for(int slot=0;slot<9;slot++)if(!old.get(slot).isEmpty()){
            int dest=used<GEAR && isEquipment(old.get(slot))?ORDER[used++]:overflow++;
            items.set(dest,old.get(slot));
        }
    }
    @Override public void setRemoved(){reset();super.setRemoved();}
    private void cracks(int next){if(next==stage)return;stage=next;if(target!=null && level instanceof ServerLevel world)world.destroyBlockProgress(breaker,target,next);}
    private void reset(){cracks(-1);target=null;working=null;toolSlot=-1;progress=0;retry=0;pending=null;harvest=null;tool=ItemStack.EMPTY;}

    static void tick(Level l,BlockPos pos,BlockState machine,MinerEntity self){
        var world=(ServerLevel)l;
        
        // Chunk-Loading sicherstellen, damit der Miner auch ohne Spieler in der Nähe arbeitet
        MachineChunkLoader.ensureChunkLoaded(world, pos);
        
        if(world.getGameTime()%8==0)self.pullToolsFromChests(world);
        self.work(world,pos.relative(machine.getValue(BlockStateProperties.FACING)));
    }
    private static boolean isSupplyTool(ItemStack stack){return stack.is(ItemTags.PICKAXES)||isTool(stack);}
    private void pullToolsFromChests(ServerLevel world){
        var neighbors=chests(world);
        int free=-1;for(int i:ORDER)if(getItem(i).isEmpty()){free=i;break;}if(free<0)return;
        for(var neighbor:neighbors){var source=neighbor.inv();for(int i=0;i<source.getContainerSize();i++){
            var stack=source.getItem(i);
            if(!isSupplyTool(stack))continue;
            var taken=source.removeItem(i,1);if(taken.isEmpty())continue;
            setItem(free,taken);source.setChanged();setChanged();return;
        }}
    }
    private void work(ServerLevel world,BlockPos front){
        if(!world.hasNeighborSignal(worldPosition)||!world.hasChunkAt(front)||!world.getWorldBorder().isWithinBounds(front)){if(target!=null)reset();return;}
        var state=world.getBlockState(front);boolean mine=state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.hasBlockEntity() && state.getDestroySpeed(world,front)>=0;
        int slot=-1;
        if(mine){for(int i:ORDER)if(suitable(getItem(i),state)){slot=i;break;}
            if(slot<0)slot=restock(world,state);
            if(slot<0){reset();return;}}
        var held=slot<0?ItemStack.EMPTY:getItem(slot);
        if(working!=state || !front.equals(target) || toolSlot!=slot || !ItemStack.isSameItemSameComponents(tool,held)){
            reset();var crop=mine?null:CropHarvest.ripe(world,front,state);if(!mine && crop==null)return;
            target=front;working=state;toolSlot=slot;tool=held.copy();harvest=crop;
        }
        if(retry>0){retry--;return;}
        if(progress<1){
            if(mine){float speed=held.getDestroySpeed(state);if(speed>1){int eff=EnchantmentHelper.getItemEnchantmentLevel(world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY),held);if(eff>0)speed+=eff*eff+1;}
                float hardness=state.getDestroySpeed(world,front);progress+=hardness==0?1:speed/(60*hardness);
                if(progress<1)cracks(Math.min(9,(int)(progress*10)));
            }else progress+=0.1f;
            if(progress<1)return;
        }
        if(pending==null)pending=!world.getGameRules().get(GameRules.BLOCK_DROPS)?List.of():harvest!=null && harvest.picked()!=null?harvest.picked():Block.getDrops(state,world,front,null,null,held);
        // Plan against copies, including the seed BEFORE harvesting. No world or inventory
        // mutation, no durability cost, and no new loot roll while waiting for capacity.
        var equipment=new Staging(this);var neighbors=chests(world);var outputs=new ArrayList<PlannedChest>();
        // Keep the active tool-free output first. When selecting a new one, prefer
        // other chests over previously observed tool supplies, then tool chests.
        neighbors.sort(Comparator.comparingInt((NeighborChest n)->outputPriority(n,pending))
                .thenComparingInt(n->-matchingItems(n.inv(),pending)));
        for(var neighbor:neighbors)outputs.add(new PlannedChest(neighbor,new Staging(neighbor.inv())));
        int nextOutputSide=outputSide;
        int seedSlot=-1;Item seed=harvest==null?null:harvest.seed();
        if(seed!=null)for(int i:ORDER)if(getItem(i).is(seed)){seedSlot=i;break;}
        boolean plant=seedSlot>=0 && harvest.planted().canSurvive(world,front);
        if(plant)equipment.stacks.get(seedSlot).shrink(1);
        for(var loot:pending){var remain=loot.copy();
            if(seed!=null && remain.is(seed)){
                if(seedSlot>=0){for(int i:ORDER)if(getItem(i).is(seed))equipment.insert(i,remain);}
            }
            // Reserved seeds replenish existing equipment stacks; all remaining drops
            // use the same chest ordering before the worker's own output slots.
            for(var output:outputs){int before=remain.getCount();var chest=output.staged();
                chest.insertRange(0,chest.inv.getContainerSize(),remain);
                if(remain.getCount()<before && !hasTools(chest.stacks))nextOutputSide=output.chest().side().get3DDataValue();}
            equipment.insertRange(GEAR,SIZE,remain);
            if(!remain.isEmpty()){cracks(-1);retry=9;return;}
        }
        boolean changed;
        if(harvest!=null && harvest.afterPicking()!=null)changed=world.setBlockAndUpdate(front,harvest.afterPicking());
        else if(plant){changed=world.setBlockAndUpdate(front,harvest.planted());
            if(changed && state.is(Blocks.PITCHER_CROP) && world.getBlockState(front.above()).is(Blocks.PITCHER_CROP))world.removeBlock(front.above(),false);
        }else changed=world.destroyBlock(front,false);
        if(changed){if(mine && state.is(Blocks.COBBLESTONE))WorkerLavaRefill.opened(world,front);
            equipment.commit();for(var chest:outputs)chest.staged().commit();outputSide=nextOutputSide;
            if(mine && state.getDestroySpeed(world,front)>0){var stack=getItem(slot);var component=stack.get(DataComponents.TOOL);stack.hurtAndBreak(component==null?1:component.damagePerBlock(),world,null,unused->{});}
            setChanged();}
        reset();
    }
    private static boolean suitable(ItemStack stack,BlockState state){return stack.is(ItemTags.PICKAXES) && (!state.requiresCorrectToolForDrops()||stack.isCorrectToolForDrops(state));}
    private int restock(ServerLevel world,BlockState state){
        int free=-1;for(int i:ORDER)if(getItem(i).isEmpty()){free=i;break;}if(free<0)return -1;
        for(var neighbor:chests(world)){var chest=neighbor.inv();for(int i=0;i<chest.getContainerSize();i++)if(suitable(chest.getItem(i),state)){
            var taken=chest.removeItem(i,1);if(taken.isEmpty())continue;setItem(free,taken);chest.setChanged();return free;
        }
        }
        return -1;
    }
    private static boolean hasTools(Container chest){for(int i=0;i<chest.getContainerSize();i++)if(isSupplyTool(chest.getItem(i)))return true;return false;}
    private static boolean hasTools(List<ItemStack> stacks){for(var stack:stacks)if(isSupplyTool(stack))return true;return false;}
    private static int matchingItems(Container chest,List<ItemStack> loot){
        int count=0;for(int i=0;i<chest.getContainerSize();i++){var stack=chest.getItem(i);if(stack.isEmpty())continue;
            for(var item:loot)if(ItemStack.isSameItemSameComponents(stack,item)){count+=stack.getCount();break;}}
        return count;
    }
    private int outputPriority(NeighborChest chest,List<ItemStack> loot){
        var inv=chest.inv();int side=chest.side().get3DDataValue();
        if(hasTools(inv))return 5;
        if(side==outputSide)return 0;
        if((formerToolSides&(1<<side))!=0)return 4;
        if(matchingItems(inv,loot)>0)return 1;
        return inv.isEmpty()?3:2;
    }
    private List<NeighborChest> chests(ServerLevel world){var found=new ArrayList<NeighborChest>();var seen=new HashSet<BlockPos>();
        int oldSides=formerToolSides,oldOutput=outputSide;
        for(Direction side:Direction.values()){
        var pos=worldPosition.relative(side);if(!world.hasChunkAt(pos))continue;var state=world.getBlockState(pos);
        if(state.getBlock() instanceof ChestBlock chest){
            var type=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.CHEST_TYPE);
            var other=type==net.minecraft.world.level.block.state.properties.ChestType.SINGLE?pos:pos.relative(ChestBlock.getConnectedDirection(state));
            if(seen.contains(pos)||seen.contains(other)||!world.hasChunkAt(other))continue;
            var inv=ChestBlock.getContainer(chest,state,world,pos,true);if(inv!=null){found.add(new NeighborChest(side,inv));seen.add(pos);seen.add(other);
                if(hasTools(inv)){int index=side.get3DDataValue();formerToolSides|=1<<index;if(outputSide==index)outputSide=-1;}}
        }else{int index=side.get3DDataValue();formerToolSides&=~(1<<index);if(outputSide==index)outputSide=-1;}
    }
        if(oldSides!=formerToolSides || oldOutput!=outputSide)setChanged();return found;}
    private static final class Staging {
        final Container inv;final List<ItemStack> stacks=new ArrayList<>();
        Staging(Container inv){this.inv=inv;for(int i=0;i<inv.getContainerSize();i++)stacks.add(inv.getItem(i).copy());}
        void insertRange(int from,int to,ItemStack s){for(int pass=0;pass<2;pass++)for(int i=from;i<to&&!s.isEmpty();i++)if(stacks.get(i).isEmpty()==(pass==1))insert(i,s);}
        void insert(int i,ItemStack s){if(s.isEmpty())return;var old=stacks.get(i);if(!old.isEmpty()&&!ItemStack.isSameItemSameComponents(old,s))return;
            int n=Math.min(s.getCount(),inv.getMaxStackSize(s)-old.getCount());if(n<=0)return;
            if(old.isEmpty())stacks.set(i,s.copyWithCount(n));else old.grow(n);s.shrink(n);}
        void commit(){for(int i=0;i<stacks.size();i++)if(!ItemStack.matches(stacks.get(i),inv.getItem(i)))inv.setItem(i,stacks.get(i));}
    }
}
