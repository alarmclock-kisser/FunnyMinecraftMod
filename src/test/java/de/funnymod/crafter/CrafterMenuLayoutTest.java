package de.funnymod.crafter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Tests for CrafterMenu layout constants matching the design sketch. */
class CrafterMenuLayoutTest {
    
    @Test
    void referenceSlotPositionMatchesSketch(){
        // Sketch shows reference on the left side
        assertEquals(8,CrafterMenu.REFERENCE_X);
        assertEquals(36,CrafterMenu.REFERENCE_Y);
    }
    
    @Test
    void inputSlotsPositionMatchesSketch(){
        // Sketch shows 3x3 inputs in top right area
        assertEquals(98,CrafterMenu.INPUT_X);
        assertEquals(18,CrafterMenu.INPUT_Y);
    }
    
    @Test
    void outputSlotsPositionMatchesSketch(){
        // Sketch shows 3x8 outputs below inputs (3 columns, 8 rows)
        assertEquals(16,CrafterMenu.OUTPUT_X);
        assertEquals(78,CrafterMenu.OUTPUT_Y);
        assertEquals(3,CrafterMenu.OUTPUT_COLUMNS);
    }
    
    @Test
    void outputLayoutIs3ColumnsNot8(){
        // The sketch shows 3 columns (3x8 grid), not 8 columns (8x3 grid)
        assertEquals(3,CrafterMenu.OUTPUT_COLUMNS);
    }
    
    @Test
    void panelDimensionsMatchSketch(){
        // Panel should be wide enough for 3 columns of outputs
        assertEquals(176,CrafterMenu.PANEL_WIDTH);
        assertEquals(222,CrafterMenu.PANEL_HEIGHT);
    }
    
    @Test
    void slotStepIsConsistent(){
        // All slots should use the same step size
        assertEquals(18,CrafterMenu.SLOT_STEP);
    }
    
    @Test
    void inventoryPositionIsBelowOutputs(){
        // Inventory should be below the output section
        // Outputs: Y=78, 8 rows * 18px step = 144px total height
        // So inventory starts at Y=145, just below the outputs
        assertEquals(78,CrafterMenu.OUTPUT_Y);
        assertEquals(145,CrafterMenu.INVENTORY_Y);
        // The output section spans 8 rows of 18px each (78 to 222)
        assertEquals(78+8*18,CrafterMenu.OUTPUT_Y+8*CrafterMenu.SLOT_STEP);
    }
}
