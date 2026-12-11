package de.funnymod.crafter;

import de.funnymod.machine.MachineChunkLoader;
import de.funnymod.machine.RedstonePulseClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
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
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import java.util.*;

/** Reference-guided crafting with transactional inputs, results and remainders. */
public final class CrafterEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    static final int REFERENCE=0,INPUT=1,OUTPUT=10,SIZE=26;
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
        if(slot<INPUT || slot>=OUTPUT)return false;
        if(!(level instanceof ServerLevel world) || getItem(REFERENCE).isEmpty())return true;
        var choices=recipes(world,getItem(REFERENCE).getItem());if(choices.isEmpty())return true;
        for(var recipe:choices){
            var ingredients=recipe.placementInfo().ingredients();
            if(ingredients.stream().noneMatch(i->i.test(stack)))continue;
            if(!getItem(slot).isEmpty() || leavesRoomForRecipe(recipe,slot,stack))return true;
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
        if(act && self.craft(world))level.playSound(null,pos,SoundEvents.CRAFTER_CRAFT,SoundSource.BLOCKS,0.5f,1f);
    }

    private record Need(int position,Ingredient ingredient,int alternatives) {}
    /** Keep enough empty automation slots for ingredients that have not arrived yet. */
    private boolean leavesRoomForRecipe(CraftingRecipe recipe,int slot,ItemStack incoming){
        var unique=new ArrayList<Ingredient>();var counts=new ArrayList<Integer>();
        for(var ingredient:recipe.placementInfo().ingredients()){
            int index=unique.indexOf(ingredient);
            if(index<0){unique.add(ingredient);counts.add(1);}else counts.set(index,counts.get(index)+1);
        }
        int empty=0;for(int i=INPUT;i<OUTPUT;i++)if(i!=slot && getItem(i).isEmpty())empty++;
        int missingSlots=0;
        for(int group=0;group<unique.size();group++){
            var ingredient=unique.get(group);int available=0,room=0;
            for(int i=INPUT;i<OUTPUT;i++){
                var existing=i==slot?incoming.copyWithCount(1):getItem(i);
                if(existing.isEmpty() || !ingredient.test(existing))continue;
                available+=existing.getCount();room+=getMaxStackSize(existing)-existing.getCount();
            }
            int missing=Math.max(0,counts.get(group)-available-room);
            if(missing>0){int max=ingredient.items().mapToInt(h->h.value().getDefaultMaxStackSize()).max().orElse(1);
                missingSlots+=(missing+Math.max(1,max)-1)/Math.max(1,max);}
        }
        return missingSlots<=empty;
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
        // The result is fixed for ordinary recipes. If it cannot fit, avoid an
        // expensive ingredient search and leave every input untouched.
        var space=new ArrayList<ItemStack>();for(var stack:items)space.add(stack.copy());
        if(!insertOutput(space,recipe.assemble(CraftingInput.EMPTY)))return false;
        List<Optional<Ingredient>> pattern;int width,height;
        if(recipe instanceof ShapedRecipe shaped){
            width=shaped.getWidth();height=shaped.getHeight();pattern=shaped.getIngredients();
        }else{
            var ingredients=recipe.placementInfo().ingredients();if(ingredients.isEmpty() || ingredients.size()>9)return false;
            width=Math.min(3,ingredients.size());height=(ingredients.size()+width-1)/width;
            var list=new ArrayList<Optional<Ingredient>>();for(var ingredient:ingredients)list.add(Optional.of(ingredient));
            while(list.size()<width*height)list.add(Optional.empty());pattern=list;
        }
        if(width<1 || height<1 || width>3 || height>3 || pattern.size()!=width*height)return false;
        var needs=new ArrayList<Need>();
        for(int pos=0;pos<pattern.size();pos++)if(pattern.get(pos).isPresent()){
            var ingredient=pattern.get(pos).get();int choices=0;
            for(int i=INPUT;i<OUTPUT;i++)if(!getItem(i).isEmpty() && ingredient.test(getItem(i)))choices++;
            if(choices==0)return false;needs.add(new Need(pos,ingredient,choices));
        }
        if(needs.isEmpty())return false;
        for(var need:needs){
            int required=0,available=0;
            for(var other:needs)if(other.ingredient().equals(need.ingredient()))required++;
            for(int i=INPUT;i<OUTPUT;i++)if(need.ingredient().test(getItem(i)))available+=getItem(i).getCount();
            if(available<required)return false;
        }
        needs.sort(Comparator.comparingInt(Need::alternatives));
        int[] left=new int[9],assignment=new int[needs.size()];for(int i=0;i<9;i++)left[i]=getItem(INPUT+i).getCount();
        // Vanilla shaped/shapeless outputs and remainders depend on the consumed
        // multiset, so equivalent search states need not be explored repeatedly.
        Set<String> failed=recipe.getClass()==ShapedRecipe.class || recipe.getClass()==ShapelessRecipe.class?new HashSet<>():null;
        return assign(world,recipe,target,width,height,needs,0,left,assignment,new int[]{50000},failed);
    }
    private boolean assign(ServerLevel world,CraftingRecipe recipe,Item target,int width,int height,List<Need> needs,int at,int[] left,int[] assignment,int[] budget,Set<String> failed){
        String key=failed==null?null:at+":"+Arrays.toString(left);
        if(failed!=null && failed.contains(key))return false;
        if(--budget[0]<0)return false;
        if(at==needs.size()){
            boolean success=commitRecipe(world,recipe,target,width,height,needs,assignment);
            if(!success && failed!=null)failed.add(key);return success;
        }
        var need=needs.get(at);
        for(int i=0;i<9;i++){
            var stack=getItem(INPUT+i);if(left[i]<=0 || !stack.isItemEnabled(world.enabledFeatures()) || !need.ingredient().test(stack))continue;
            boolean duplicate=false;
            for(int j=0;j<i;j++)if(left[j]==left[i] && left[j]>0 && ItemStack.isSameItemSameComponents(getItem(INPUT+j),stack)){duplicate=true;break;}
            if(duplicate)continue;
            left[i]--;assignment[at]=i;
            if(assign(world,recipe,target,width,height,needs,at+1,left,assignment,budget,failed))return true;
            left[i]++;
        }
        if(failed!=null)failed.add(key);
        return false;
    }
    private boolean commitRecipe(ServerLevel world,CraftingRecipe recipe,Item target,int width,int height,List<Need> needs,int[] assignment){
        var grid=new ArrayList<ItemStack>(Collections.nCopies(width*height,ItemStack.EMPTY));
        var staged=new ArrayList<ItemStack>();for(var stack:items)staged.add(stack.copy());
        for(int i=0;i<needs.size();i++){
            int slot=INPUT+assignment[i];grid.set(needs.get(i).position(),getItem(slot).copyWithCount(1));staged.get(slot).shrink(1);
        }
        var input=CraftingInput.of(width,height,grid);
        if(!recipe.matches(input,world))return false;
        var result=recipe.assemble(input);if(result.isEmpty() || !result.is(target) || !result.isItemEnabled(world.enabledFeatures()))return false;
        if(!insertOutput(staged,result.copy()))return false;
        for(var remainder:recipe.getRemainingItems(input))if(!remainder.isEmpty() && !insertOutput(staged,remainder.copy()))return false;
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
