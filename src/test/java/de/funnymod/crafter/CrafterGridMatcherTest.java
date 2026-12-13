package de.funnymod.crafter;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class CrafterGridMatcherTest {
    private record Stack(String item,int count) {}

    private static final Predicate<Stack> EMPTY=stack->stack==null;
    private static Predicate<Stack> item(String item){
        return stack->stack!=null && stack.item().equals(item);
    }
    private static List<Stack> emptyGrid(){return new ArrayList<>(Collections.nCopies(9,null));}
    private static Stack stack(String item){return new Stack(item,1);}

    @Test
    void shapedPlanPlacesMissingIngredientsInTheirRealRecipeCells(){
        var grid=emptyGrid();grid.set(0,stack("cobble"));grid.set(1,stack("cobble"));
        var plan=CrafterGridMatcher.shaped(grid,EMPTY,3,2,
                Arrays.asList(item("cobble"),item("cobble"),item("cobble"),null,item("stick"),null));

        assertTrue(plan.isPresent());
        assertEquals(2,plan.get().matched());
        assertEquals(List.of(2,4),plan.get().missing().stream().map(CrafterGridMatcher.Need::slot).toList());
        assertTrue(plan.get().missing().get(0).ingredient().test(stack("cobble")));
        assertTrue(plan.get().missing().get(1).ingredient().test(stack("stick")));
    }

    @Test
    void shapedPlanAcceptsAValidOffsetAndMirroredRecipe(){
        var grid=emptyGrid();grid.set(4,stack("stick"));grid.set(5,stack("plank"));
        var plan=CrafterGridMatcher.shaped(grid,EMPTY,2,1,List.of(item("plank"),item("stick")));

        assertTrue(plan.isPresent());
        assertTrue(plan.get().missing().isEmpty());
        assertEquals(2,plan.get().matched());
    }

    @Test
    void shapedPlanRejectsWrongOrAdditionalOccupiedCells(){
        var pattern=List.<Predicate<Stack>>of(item("cobble"),item("cobble"),item("stick"));
        var wrong=emptyGrid();wrong.set(0,stack("cobble"));wrong.set(1,stack("stick"));
        assertTrue(CrafterGridMatcher.shaped(wrong,EMPTY,3,1,pattern).isEmpty());

        var extra=emptyGrid();extra.set(0,stack("cobble"));extra.set(1,stack("cobble"));
        extra.set(2,stack("stick"));extra.set(8,stack("cobble"));
        assertTrue(CrafterGridMatcher.shaped(extra,EMPTY,3,1,pattern).isEmpty());
    }

    @Test
    void shapelessPlanAcceptsAnyOrderAndFindsTheMissingIngredient(){
        var grid=emptyGrid();grid.set(7,stack("stick"));grid.set(2,stack("plank"));
        var plan=CrafterGridMatcher.shapeless(grid,EMPTY,
                List.of(item("plank"),item("stick"),item("stick")));

        assertTrue(plan.isPresent());
        assertEquals(2,plan.get().matched());
        assertEquals(1,plan.get().missing().size());
        assertTrue(plan.get().missing().getFirst().ingredient().test(stack("stick")));
    }

    @Test
    void shapelessPlanBacktracksForOverlappingIngredientTags(){
        var grid=emptyGrid();grid.set(0,stack("cobble"));grid.set(5,stack("stone"));
        Predicate<Stack> stoneOrCobble=s->s!=null && (s.item().equals("stone") || s.item().equals("cobble"));
        var plan=CrafterGridMatcher.shapeless(grid,EMPTY,List.of(stoneOrCobble,item("cobble")));

        assertTrue(plan.isPresent());
        assertTrue(plan.get().missing().isEmpty());
        assertEquals(2,plan.get().matched());
    }

    @Test
    void shapelessPlanRejectsExtraItemsAndWrongStacks(){
        var needs=List.of(item("stick"),item("plank"));
        var extra=emptyGrid();extra.set(0,stack("stick"));extra.set(1,stack("plank"));extra.set(2,stack("stick"));
        assertTrue(CrafterGridMatcher.shapeless(extra,EMPTY,needs).isEmpty());

        var wrong=emptyGrid();wrong.set(0,stack("stick"));wrong.set(4,stack("cobble"));
        assertTrue(CrafterGridMatcher.shapeless(wrong,EMPTY,needs).isEmpty());
    }

    @Test
    void oneStackCannotStandInForSeveralOccupiedRecipeCells(){
        var grid=emptyGrid();grid.set(0,new Stack("cobble",64));
        var shaped=CrafterGridMatcher.shaped(grid,EMPTY,3,1,
                List.of(item("cobble"),item("cobble"),item("cobble"))).orElseThrow();
        assertEquals(1,shaped.matched());
        assertEquals(2,shaped.missing().size());

        var shapeless=CrafterGridMatcher.shapeless(grid,EMPTY,
                List.of(item("cobble"),item("cobble"),item("cobble"))).orElseThrow();
        assertEquals(1,shapeless.matched());
        assertEquals(2,shapeless.missing().size());
    }
}
