package de.funnymod.abyss;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbyssProcessedSectionRangesTest {
    @Test
    void adjacentAirAndTerrainSectionsMergeIntoCompactPersistentRanges() {
        List<Integer> ranges = ProcessedSectionRanges.add(List.of(), 10, 14);
        ranges = ProcessedSectionRanges.add(ranges, 14, 19);
        ranges = ProcessedSectionRanges.add(ranges, 25, 27);

        assertEquals(List.of(10, 19, 25, 27), ranges);
        assertTrue(ProcessedSectionRanges.contains(ranges, 10));
        assertTrue(ProcessedSectionRanges.contains(ranges, 18));
        assertFalse(ProcessedSectionRanges.contains(ranges, 19));
        assertFalse(ProcessedSectionRanges.contains(ranges, 22));
        assertTrue(ProcessedSectionRanges.contains(ranges, 26));
    }

    @Test
    void insertedRangesMergeAcrossBothNeighbors() {
        List<Integer> ranges = List.of(2, 5, 9, 12);

        assertEquals(List.of(2, 12), ProcessedSectionRanges.add(ranges, 5, 9));
        assertEquals(List.of(2, 12), ProcessedSectionRanges.add(ranges, 4, 10));
    }
}
