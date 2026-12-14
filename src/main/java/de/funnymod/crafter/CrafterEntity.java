package de.funnymod.crafter;

import de.funnymod.machine.MachineChunkLoader;
import de.funnymod.machine.RedstonePulseClock;
import de.funnymod.pipe.ItemPipeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import java.util.*;
import java.util.function.Predicate;

/** Reference-guided crafting with transactional inputs, results and remainders. */
public final class CrafterEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int REFERENCE=0,INPUT=1,OUTPUT=10,OUTPUT_COUNT=24,SIZE=OUTPUT+OUTPUT_COUNT;
    private static final int[] AUTOMATION=java.util.stream.IntStream.range(INPUT,SIZE).toArray();
    private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
    private final RedstonePulseClock clock=new RedstonePulseClock();
    private Collection<RecipeHolder<?>> recipeSnapshot;
    private Item referenceItem;
    private List<CraftingRecipe> candidates=List.of();

    CrafterEntity(BlockPos pos,BlockState state){super(CrafterMachine.ENTITY,pos,state);}
    @Override public int getContainerSize(){return SIZE;}
    @Override protected NonNullList<ItemStack> getItems(){return items;}
    @Override protected void setItems(NonNullList<ItemStack> stacks){items=stacks;}
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return slot>=REFERENCE && slot<OUTPUT;}
    @Override public int[] getSlotsForFace(Direction side){return AUTOMATION;}
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side){
        if(slot<INPUT || slot>=OUTPUT || stack.isEmpty() || !(level instanceof ServerLevel world)
                || getItem(REFERENCE).isEmpty())return false;
        var existing=getItem(slot);
        if(!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing,stack))return false;
        var grid=ingredientGrid();
        grid.set(slot-INPUT,ItemStack.EMPTY);
        for(var recipe:recipes(world,getItem(REFERENCE).getItem())){
            var plan=recipePlan(recipe,grid);
            if(plan.isEmpty())continue;
            if(plan.get().missing().stream().anyMatch(need->need.slot()==slot-INPUT
                    && need.ingredient().test(stack)))return true;
        }
        return false;
    }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side){return slot>=OUTPUT && slot<SIZE;}
    @Override protected Component getDefaultName(){return Component.translatableWithFallback("block.funnymod.crafter_v1","Crafter (V1)");}
    @Override public Component getDisplayName(){return CrafterMenu.title(getName());}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory player){return new CrafterMenu(id,player,this);}
    @Override protected void saveAdditional(ValueOutput out){super.saveAdditional(out);clock.save(out);ContainerHelper.saveAllItems(out,items);}
    @Override protected void loadAdditional(ValueInput in){super.loadAdditional(in);clock.load(in);items=NonNullList.withSize(SIZE,ItemStack.EMPTY);ContainerHelper.loadAllItems(in,items);}

    static void tick(Level level,BlockPos pos,BlockState state,CrafterEntity self){
        var world=(ServerLevel)level;

        // Chunk-Loading sicherstellen, damit der Crafter auch ohne Spieler in der Nähe arbeitet
        MachineChunkLoader.ensureChunkLoaded(world, pos);

        boolean was=self.clock.powered();boolean act=self.clock.advance(level.hasNeighborSignal(pos),level.getGameTime());
        if(act || was!=self.clock.powered())self.setChanged();
        
        // Pull ingredients every tick (no redstone required) when a reference is set
        self.pullIngredients(world);
        
        if(act){
            // Craft on redstone pulse (or when reference changes)
            if(self.craft(world))level.playSound(null,pos,SoundEvents.CRAFTER_CRAFT,SoundSource.BLOCKS,0.5f,1f);
        }
    }

    private record PullSource(Container container,Direction face) {}
    private record PipeNode(BlockPos pos,ItemPipeEntity pipe,Direction towardCrafter) {}

    /** Pull only recipe deficits from inventories attached to the connected pipe network.
     *  Runs every tick when a reference is set, not just on redstone pulse. */
    private void pullIngredients(ServerLevel world){
        var sample=getItem(REFERENCE);if(sample.isEmpty())return;
        var choices=recipes(world,sample.getItem());if(choices.isEmpty())return;
        var sources=pipeSources(world);if(sources.isEmpty())return;
        for(int pulled=0;pulled<9 && pullOneMissingIngredient(choices,sources);pulled++){}
    }

    private boolean pullOneMissingIngredient(List<CraftingRecipe> choices,List<PullSource> sources){
        var grid=ingredientGrid();
        for(var recipe:choices){
            var plan=recipePlan(recipe,grid);if(plan.isEmpty())continue;
            if(plan.get().missing().isEmpty())return false;
            for(var need:plan.get().missing()){
                int inputSlot=INPUT+need.slot();
                if(!getItem(inputSlot).isEmpty())continue;
                for(var source:sources){
                    Container container=source.container();
                    for(int sourceSlot:sourceSlots(source)){
                        var stack=container.getItem(sourceSlot);
                        if(stack.isEmpty() || !need.ingredient().test(stack)
                                || !canExtract(source,sourceSlot,stack))continue;
                        var extracted=container.removeItem(sourceSlot,1);if(extracted.isEmpty())continue;
                        setItem(inputSlot,extracted);
                        container.setChanged();setChanged();return true;
                    }
                }
            }
        }
        return false;
    }

    private List<PullSource> pipeSources(ServerLevel world){
        var result=new ArrayList<PullSource>();
        var visited=new HashSet<BlockPos>();var inventoryPositions=new HashSet<BlockPos>();
        var queue=new ArrayDeque<PipeNode>();
        for(Direction side:Direction.values()){
            var at=worldPosition.relative(side);if(!world.hasChunkAt(at))continue;
            if(world.getBlockEntity(at) instanceof ItemPipeEntity pipe && visited.add(at))
                queue.addLast(new PipeNode(at,pipe,side.getOpposite()));
        }
        while(!queue.isEmpty() && visited.size()<=256){
            var node=queue.removeFirst();
            result.add(new PullSource(node.pipe(),node.towardCrafter()));
            for(Direction side:Direction.values()){
                var at=node.pos().relative(side);if(!world.hasChunkAt(at))continue;
                var neighbor=world.getBlockEntity(at);
                if(neighbor instanceof ItemPipeEntity pipe){
                    if(visited.add(at))queue.addLast(new PipeNode(at,pipe,side.getOpposite()));
                    continue;
                }
                var state=world.getBlockState(at);
                if(neighbor instanceof Container container && !(container instanceof CrafterEntity)
                        && inventoryPositions.add(at)){
                    if(state.getBlock() instanceof ChestBlock chest)
                        container=ChestBlock.getContainer(chest,state,world,at,true);
                    if(container!=null)result.add(new PullSource(container,side.getOpposite()));
                }
            }
        }
        return result;
    }

    private static int[] sourceSlots(PullSource source){
        if(source.container() instanceof WorldlyContainer sided)return sided.getSlotsForFace(source.face());
        return java.util.stream.IntStream.range(0,source.container().getContainerSize()).toArray();
    }

    private static boolean canExtract(PullSource source,int slot,ItemStack stack){
        return !(source.container() instanceof WorldlyContainer sided)
                || sided.canTakeItemThroughFace(slot,stack,source.face());
    }

    private List<ItemStack> ingredientGrid(){
        var grid=new ArrayList<ItemStack>(9);
        for(int i=0;i<9;i++)grid.add(getItem(INPUT+i));
        return grid;
    }

    private Optional<CrafterGridMatcher.Plan<ItemStack>> recipePlan(CraftingRecipe recipe,List<ItemStack> grid){
        if(recipe instanceof ShapedRecipe shaped){
            var pattern=new ArrayList<Predicate<ItemStack>>(shaped.getIngredients().size());
            for(var cell:shaped.getIngredients()){
                if(cell.isPresent()){
                    Ingredient ingredient=cell.get();pattern.add(ingredient::test);
                }else pattern.add(null);
            }
            return CrafterGridMatcher.shaped(grid,ItemStack::isEmpty,shaped.getWidth(),shaped.getHeight(),pattern);
        }
        if(recipe instanceof ShapelessRecipe){
            var needs=new ArrayList<Predicate<ItemStack>>();
            for(var ingredient:recipe.placementInfo().ingredients())needs.add(ingredient::test);
            return CrafterGridMatcher.shapeless(grid,ItemStack::isEmpty,needs);
        }
        return Optional.empty();
    }
    private List<CraftingRecipe> recipes(ServerLevel world,Item target){
        var all=world.getServer().getRecipeManager().getRecipes();
        if(recipeSnapshot==all && referenceItem==target)return candidates;
        var ordered=new ArrayList<>(all);ordered.sort(Comparator.comparing(r->r.id().identifier().toString()));
        var found=new ArrayList<CraftingRecipe>();
        for(var holder:ordered){
            var value=holder.value();
            if(!(value instanceof ShapedRecipe || value instanceof ShapelessRecipe))continue;
            var recipe=(CraftingRecipe)value;
            if(recipe.assemble(CraftingInput.EMPTY).is(target))found.add(recipe);
        }
        recipeSnapshot=all;referenceItem=target;candidates=List.copyOf(found);return candidates;
    }
    private boolean craft(ServerLevel world){
        var sample=getItem(REFERENCE);if(sample.isEmpty())return false;
        for(var recipe:recipes(world,sample.getItem()))if(tryRecipe(world,recipe,sample.getItem()))return true;
        return false;
    }
    private boolean tryRecipe(ServerLevel world,CraftingRecipe recipe,Item target){
        // Use the entire 3x3 exactly as placed. Vanilla matching rejects wrong or
        // extra occupied cells for both shaped and shapeless recipes.
        var currentGrid=ingredientGrid();
        var plan=recipePlan(recipe,currentGrid);
        if(plan.isEmpty() || !plan.get().missing().isEmpty())return false;
        var grid=currentGrid.stream().map(ItemStack::copy).toList();
        var input=CraftingInput.of(3,3,grid);
        if(!recipe.matches(input,world))return false;
        var result=recipe.assemble(input);
        if(result.isEmpty() || !result.is(target) || !result.isItemEnabled(world.enabledFeatures()))return false;

        var staged=new ArrayList<ItemStack>();for(var stack:items)staged.add(stack.copy());
        if(!insertOutput(staged,result.copy()))return false;
        var remainders=recipe.getRemainingItems(input);
        if(remainders.size()!=9)return false;
        for(int i=0;i<9;i++){
            if(!grid.get(i).isEmpty())staged.get(INPUT+i).shrink(1);
            if(!remainders.get(i).isEmpty() && !insertOutput(staged,remainders.get(i).copy()))return false;
        }
        for(int i=INPUT;i<SIZE;i++)if(!ItemStack.matches(staged.get(i),getItem(i)))setItem(i,staged.get(i));
        setChanged();return true;
    }
    private boolean insertOutput(List<ItemStack> staged,ItemStack incoming){
        for(int pass=0;pass<2 && !incoming.isEmpty();pass++)for(int i=OUTPUT;i<SIZE && !incoming.isEmpty();i++){
            var current=staged.get(i);if(current.isEmpty()!=(pass==1))continue;
            if(!current.isEmpty() && !ItemStack.isSameItemSameComponents(current,incoming))continue;
            int count=Math.min(incoming.getCount(),getMaxStackSize(incoming)-current.getCount());if(count<=0)continue;
            if(current.isEmpty())staged.set(i,incoming.copyWithCount(count));else current.grow(count);incoming.shrink(count);
        }
        return incoming.isEmpty();
    }
}
