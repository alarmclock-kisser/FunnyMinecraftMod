package de.funnymod.abyss.layers;

import java.util.List;

/** Canonical layer boundaries, proportionally mapped onto the configured world depth. */
public final class AbyssLayers {
    public static final int CANONICAL_TOTAL_DEPTH = 20_000;

    public static final List<AbyssLayer> ALL = List.of(
            new AbyssLayer("The Edge of the Abyss", 0, 1_350, "plains", "grassy_cliff"),
            new AbyssLayer("The Forest of Temptation", 1_350, 2_600, "dark_forest", "inverted_forest"),
            new AbyssLayer("The Great Fault", 2_600, 7_000, "dripstone_caves", "great_fault"),
            new AbyssLayer("The Goblets of Giants", 7_000, 12_000, "jungle", "giant_goblets"),
            new AbyssLayer("The Sea of Corpses", 12_000, 13_000, "deep_ocean", "coral_sea"),
            new AbyssLayer("The Capital of the Unreturned", 13_000, 15_500, "deep_dark", "crystal_ruins"),
            new AbyssLayer("The Final Maelstrom", 15_500, 20_000, "deep_dark", "maelstrom")
    );

    private AbyssLayers() {}

    /** Returns the layer index at a depth measured downward from Y=0. */
    public static int indexAtDepth(int depth, int maxDepth) {
        int boundedDepth = Math.max(0, Math.min(depth, maxDepth));
        for (int i = 0; i < ALL.size(); i++) {
            if (boundedDepth < ALL.get(i).endDepth(maxDepth) || i == ALL.size() - 1) return i;
        }
        return ALL.size() - 1;
    }
}
