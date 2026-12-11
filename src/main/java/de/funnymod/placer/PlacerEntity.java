package de.funnymod.placer;

import java.util.ArrayList;
import de.funnymod.machine.MachineChunkLoader;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class PlacerEntity extends BaseContainerBlockEntity {
    private static final int LIMIT=256;
    private NonNullList<ItemStack> items=NonNullList.withSize(16,ItemStack.EMPTY);
    private final de.funnymod.machine.RedstonePulseClock clock=new de.funnymod.machine.RedstonePulseClock();
    PlacerEntity(BlockPos pos,BlockState state){super(PlacerBlock.entityType,pos,state);}
    @Override public int getContainerSize(){return 16;}
    @Override protected NonNullList<ItemStack> getItems(){return items;}
    @Override protected void setItems(NonNullList<ItemStack> list){items=list;}
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return stack.getItem() instanceof BlockItem;}
    @Override protected Component getDefaultName(){return Component.translatableWithFallback("block.funnymod.placer","Placer (V1)");}
    @Override public Component getDisplayName(){return PlacerMenu.title(getName());}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory player){return new PlacerMenu(id,player,this);}
    @Override protected void saveAdditional(ValueOutput out){super.saveAdditional(out);clock.save(out);ContainerHelper.saveAllItems(out,items);}
    @Override protected void loadAdditional(ValueInput in){super.loadAdditional(in);clock.load(in);items=NonNullList.withSize(16,ItemStack.EMPTY);ContainerHelper.loadAllItems(in,items);}

    static void tick(Level level,BlockPos pos,BlockState state,PlacerEntity machine){
        var world=(ServerLevel)level;
        
        // Chunk-Loading sicherstellen, damit der Placer auch ohne Spieler in der Nähe arbeitet
        MachineChunkLoader.ensureChunkLoaded(world, pos);
        
        boolean wasPowered=machine.clock.powered();
        boolean act=machine.clock.advance(level.hasNeighborSignal(pos),level.getGameTime());
        if(act || wasPowered!=machine.clock.powered())machine.setChanged();
        if(!act)return;
        var dir=state.getValue(BlockStateProperties.FACING);
        for(int slot=0;slot<machine.getContainerSize();slot++)
            if(machine.trySlot(world,dir,machine,slot))return;
        for(var side:Direction.values()){
            var adjacent=pos.relative(side);if(!world.hasChunkAt(adjacent))continue;
            var s=world.getBlockState(adjacent);if(!(s.getBlock() instanceof ChestBlock chest))continue;
            var inv=ChestBlock.getContainer(chest,s,world,adjacent,true);if(inv==null)continue;
            for(int i=0;i<inv.getContainerSize();i++)if(machine.trySlot(world,dir,inv,i))return;
        }
    }
    /** A selected but obstructed slot also stops the search: no bypassing priority. */
    private boolean trySlot(ServerLevel world,Direction dir,Container source,int slot){
        var stack=source.getItem(slot);if(stack.isEmpty()||!(stack.getItem() instanceof BlockItem item))return false;
        if(place(world,worldPosition,dir,item,stack.copyWithCount(1))){source.removeItem(slot,1);source.setChanged();}
        return true;
    }
    private static boolean place(ServerLevel world,BlockPos machine,Direction dir,BlockItem item,ItemStack single){
        Block type=item.getBlock();var front=machine.relative(dir);
        // Never place a second block outside the checked line, e.g. a bed head or door top.
        if(type instanceof BedBlock || type.defaultBlockState().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))return false;
        var line=new ArrayList<BlockState>();
        BlockPos end=front;
        for(int distance=1;;distance++,end=end.relative(dir)){
            if(distance>LIMIT || world.isOutsideBuildHeight(end) || !world.getWorldBorder().isWithinBounds(end) || !world.hasChunkAt(end))return false;
            var actual=world.getBlockState(end);if(actual.isAir())break;
            if(!actual.is(type) || actual.hasBlockEntity() || !actual.getFluidState().isEmpty()
                    || !PistonBaseBlock.isPushable(actual,world,end,dir,false,dir))return false;
            line.add(actual);
        }
        var context=new DirectionalPlaceContext(world,front,dir,single,dir);
        if(line.isEmpty()){
            var adjusted=item.updatePlacementContext(context);
            return adjusted!=null && adjusted.getClickedPos().equals(front) && item.place(context).consumesAction();
        }
        var incoming=type.getStateForPlacement(context);if(incoming==null || !incoming.is(type) || incoming.hasBlockEntity())return false;
        var properties=single.get(DataComponents.BLOCK_STATE);if(properties!=null)incoming=properties.apply(incoming);
        // Validate the entire push before writing. Retain individual block states (e.g. log axes).
        for(int i=0;i<=line.size();i++){
            var next=i==0?incoming:line.get(i-1);var dest=front.relative(dir,i);
            if(!next.canSurvive(world,dest) || !world.isUnobstructed(next,dest,CollisionContext.empty()))return false;
        }
        var changed=new ArrayList<BlockPos>();
        for(int i=line.size();i>=0;i--){
            var next=i==0?incoming:line.get(i-1);if(i<line.size() && next==line.get(i))continue;
            var dest=front.relative(dir,i);
            world.setBlock(dest,next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_MOVE_BY_PISTON);
            changed.add(dest);
        }
        for(var p:changed){world.updateNeighborsAt(p,type,null);world.getBlockState(p).updateNeighbourShapes(world,p,Block.UPDATE_ALL);}
        world.gameEvent(null,GameEvent.BLOCK_PLACE,front);
        world.playSound(null,front,incoming.getSoundType().getPlaceSound(),SoundSource.BLOCKS,1f,0.8f);
        return true;
    }
}
