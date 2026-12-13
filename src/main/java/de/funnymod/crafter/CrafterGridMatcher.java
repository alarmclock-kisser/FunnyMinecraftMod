package de.funnymod.crafter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Pure 3x3 partial-recipe matching used to place pulled ingredients safely. */
final class CrafterGridMatcher<T> {
    static final int WIDTH=3;
    static final int SIZE=WIDTH*WIDTH;

    record Need<T>(int slot,Predicate<T> ingredient) {}
    record Plan<T>(List<Need<T>> missing,int matched) {
        Plan { missing=List.copyOf(missing); }
    }

    private CrafterGridMatcher() {}

    /** Finds the best exact shaped placement, including the vanilla mirrored form. */
    static <T> Optional<Plan<T>> shaped(List<T> grid,Predicate<T> empty,int width,int height,
                                       List<Predicate<T>> pattern){
        if(!validGrid(grid,empty) || width<1 || height<1 || width>WIDTH || height>WIDTH
                || pattern.size()!=width*height)return Optional.empty();

        Plan<T> best=null;
        for(int offsetY=0;offsetY<=WIDTH-height;offsetY++)for(int offsetX=0;offsetX<=WIDTH-width;offsetX++)
            for(int mirror=0;mirror<2;mirror++){
                @SuppressWarnings("unchecked") Predicate<T>[] expected=(Predicate<T>[])new Predicate<?>[SIZE];
                for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                    Predicate<T> ingredient=pattern.get(y*width+x);
                    if(ingredient==null)continue;
                    int column=offsetX+(mirror==0?x:width-1-x);
                    expected[(offsetY+y)*WIDTH+column]=ingredient;
                }

                var missing=new ArrayList<Need<T>>();int matched=0;boolean compatible=true;
                for(int slot=0;slot<SIZE;slot++){
                    T value=grid.get(slot);Predicate<T> ingredient=expected[slot];
                    if(empty.test(value)){
                        if(ingredient!=null)missing.add(new Need<>(slot,ingredient));
                    }else if(ingredient==null || !ingredient.test(value)){
                        compatible=false;break;
                    }else matched++;
                }
                if(!compatible)continue;
                if(best==null || matched>best.matched()
                        || matched==best.matched() && missing.size()<best.missing().size()){
                    best=new Plan<>(missing,matched);
                }
            }
        return Optional.ofNullable(best);
    }

    /** Matches each occupied cell to one distinct shapeless ingredient; extra cells fail. */
    static <T> Optional<Plan<T>> shapeless(List<T> grid,Predicate<T> empty,List<Predicate<T>> ingredients){
        if(!validGrid(grid,empty) || ingredients.size()>SIZE || ingredients.stream().anyMatch(i->i==null))
            return Optional.empty();

        var occupied=new ArrayList<Integer>();
        for(int slot=0;slot<SIZE;slot++)if(!empty.test(grid.get(slot)))occupied.add(slot);
        if(occupied.size()>ingredients.size())return Optional.empty();

        int[] ingredientForItem=new int[ingredients.size()];Arrays.fill(ingredientForItem,-1);
        for(int item=0;item<occupied.size();item++){
            if(!assign(item,occupied,grid,ingredients,ingredientForItem,new boolean[ingredients.size()]))
                return Optional.empty();
        }

        boolean[] filled=new boolean[ingredients.size()];
        for(int item:ingredientForItem)if(item>=0)filled[item]=true;
        boolean[] reserved=new boolean[SIZE];for(int slot:occupied)reserved[slot]=true;
        var missing=new ArrayList<Need<T>>();int nextEmpty=0;
        for(int ingredient=0;ingredient<ingredients.size();ingredient++)if(!filled[ingredient]){
            while(nextEmpty<SIZE && reserved[nextEmpty])nextEmpty++;
            if(nextEmpty>=SIZE)return Optional.empty();
            missing.add(new Need<>(nextEmpty,ingredients.get(ingredient)));
            reserved[nextEmpty++]=true;
        }
        return Optional.of(new Plan<>(missing,occupied.size()));
    }

    private static <T> boolean assign(int item,List<Integer> occupied,List<T> grid,
                                      List<Predicate<T>> ingredients,int[] ingredientForItem,
                                      boolean[] visited){
        T value=grid.get(occupied.get(item));
        for(int ingredient=0;ingredient<ingredients.size();ingredient++){
            if(visited[ingredient] || !ingredients.get(ingredient).test(value))continue;
            visited[ingredient]=true;
            if(ingredientForItem[ingredient]<0
                    || assign(ingredientForItem[ingredient],occupied,grid,ingredients,ingredientForItem,visited)){
                ingredientForItem[ingredient]=item;return true;
            }
        }
        return false;
    }

    private static <T> boolean validGrid(List<T> grid,Predicate<T> empty){
        return grid!=null && grid.size()==SIZE && empty!=null;
    }
}
