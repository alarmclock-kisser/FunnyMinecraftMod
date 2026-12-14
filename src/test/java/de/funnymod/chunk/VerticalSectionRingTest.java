package de.funnymod.chunk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VerticalSectionRingTest {
    @Test
    void upwardWindowRollReusesEveryOverlappingPhysicalRow() {
        assertOverlappingRowsArePreserved(57, 0, 4);
    }

    @Test
    void downwardWindowRollReusesEveryOverlappingPhysicalRow() {
        assertOverlappingRowsArePreserved(57, 0, -4);
    }

    private static void assertOverlappingRowsArePreserved(int sectionCount, int oldOffset, int shift) {
        int nextOffset = VerticalSectionRing.nextOffset(oldOffset, shift, sectionCount);
        int oldMin = -100;
        int newMin = oldMin + shift;
        int overlapMin = Math.max(oldMin, newMin);
        int overlapMax = Math.min(oldMin + sectionCount, newMin + sectionCount);

        for (int worldSection = overlapMin; worldSection < overlapMax; worldSection++) {
            int oldLogical = worldSection - oldMin;
            int newLogical = worldSection - newMin;
            int oldPhysical = VerticalSectionRing.physicalIndex(oldLogical, oldOffset, sectionCount);
            int newPhysical = VerticalSectionRing.physicalIndex(newLogical, nextOffset, sectionCount);
            assertEquals(oldPhysical, newPhysical, "overlap row for world section " + worldSection);
            assertEquals(newLogical,
                    VerticalSectionRing.logicalIndex(newPhysical, nextOffset, sectionCount));
        }
    }
}
