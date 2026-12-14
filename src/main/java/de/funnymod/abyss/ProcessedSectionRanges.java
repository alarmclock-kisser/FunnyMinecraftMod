package de.funnymod.abyss;

import java.util.ArrayList;
import java.util.List;

/** Compact half-open section-index ranges used to remember both air and solid generation work. */
final class ProcessedSectionRanges {
    private ProcessedSectionRanges() {}

    static boolean contains(List<Integer> ranges, int sectionIndex) {
        if (ranges == null) return false;
        for (int i = 0; i + 1 < ranges.size(); i += 2) {
            int start = ranges.get(i);
            int end = ranges.get(i + 1);
            if (sectionIndex < start) return false;
            if (sectionIndex < end) return true;
        }
        return false;
    }

    static List<Integer> add(List<Integer> ranges, int start, int end) {
        if (start >= end) return ranges == null ? List.of() : ranges;
        List<Integer> source = ranges == null ? List.of() : ranges;
        List<Integer> merged = new ArrayList<>(source.size() + 2);
        int mergedStart = start;
        int mergedEnd = end;
        boolean inserted = false;
        for (int i = 0; i + 1 < source.size(); i += 2) {
            int rangeStart = source.get(i);
            int rangeEnd = source.get(i + 1);
            if (rangeEnd < mergedStart) {
                merged.add(rangeStart);
                merged.add(rangeEnd);
            } else if (mergedEnd < rangeStart) {
                if (!inserted) {
                    merged.add(mergedStart);
                    merged.add(mergedEnd);
                    inserted = true;
                }
                merged.add(rangeStart);
                merged.add(rangeEnd);
            } else {
                mergedStart = Math.min(mergedStart, rangeStart);
                mergedEnd = Math.max(mergedEnd, rangeEnd);
            }
        }
        if (!inserted) {
            merged.add(mergedStart);
            merged.add(mergedEnd);
        }
        return List.copyOf(merged);
    }
}
