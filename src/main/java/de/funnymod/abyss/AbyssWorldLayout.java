package de.funnymod.abyss;

/** Fixed coordinates for the Abyss playable surface and its 3,600-block depth boundary. */
public final class AbyssWorldLayout {
    public static final int DEPTH_FLOOR_Y = -2_032;
    public static final int MAX_VISIBLE_DEPTH = 3_600;
    public static final int SURFACE_Y = DEPTH_FLOOR_Y + MAX_VISIBLE_DEPTH;

    private AbyssWorldLayout() {}
}
