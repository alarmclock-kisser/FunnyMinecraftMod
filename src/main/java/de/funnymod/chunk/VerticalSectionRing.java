package de.funnymod.chunk;

/** Circular physical-row mapping for reusing overlapping client render sections as a Y-window rolls. */
public final class VerticalSectionRing {
    private VerticalSectionRing() {}

    public static int nextOffset(int currentOffset, int sectionShift, int sectionCount) {
        if (sectionCount <= 0) return 0;
        return Math.floorMod(currentOffset + sectionShift, sectionCount);
    }

    public static int physicalIndex(int logicalIndex, int offset, int sectionCount) {
        return Math.floorMod(logicalIndex + offset, sectionCount);
    }

    public static int logicalIndex(int physicalIndex, int offset, int sectionCount) {
        return Math.floorMod(physicalIndex - offset, sectionCount);
    }
}
