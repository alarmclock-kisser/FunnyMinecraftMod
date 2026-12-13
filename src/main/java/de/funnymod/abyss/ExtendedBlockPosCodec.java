package de.funnymod.abyss;

/**
 * Escape encoding for packed BlockPos values above/below vanilla's 12-bit Y range.
 * Ordinary positions keep their vanilla bit representation unchanged.
 *
 * <p>Escape values use the otherwise-invalid 12-bit Y value {@code 0x7ff} as a
 * marker and store three signed 17-bit coordinates in the remaining 52 bits.
 * This supports the Abyss range and its bounded 64,000 by 64,000 X/Z footprint
 * without stealing horizontal bits from ordinary BlockPos values.</p>
 */
public final class ExtendedBlockPosCodec {
    public static final int VANILLA_Y_MIN = -2048;
    public static final int VANILLA_Y_MAX = 2046; // 2047 is the escape marker
    public static final int EXTENDED_COORD_MIN = -(1 << 16);
    public static final int EXTENDED_COORD_MAX = (1 << 16) - 1;

    private static final int Y_BITS = 12;
    private static final long Y_MASK = (1L << Y_BITS) - 1L;
    private static final long ESCAPE_Y = (1L << (Y_BITS - 1)) - 1L; // 0x7ff; never aliases vanilla Y=-1 (0xfff)
    private static final long COORD_MASK = (1L << 17) - 1L;

    private ExtendedBlockPosCodec() {}

    public static boolean needsEscape(int y) {
        return y < VANILLA_Y_MIN || y > VANILLA_Y_MAX;
    }

    public static boolean isEscaped(long packed) {
        return (packed & Y_MASK) == ESCAPE_Y;
    }

    public static long pack(int x, int y, int z) {
        if (!needsEscape(y)) {
            // The caller should use vanilla's existing implementation here.
            throw new IllegalArgumentException("Vanilla-range Y must use vanilla BlockPos packing");
        }
        checkCoordinate("x", x);
        checkCoordinate("y", y);
        checkCoordinate("z", z);
        long payload = ((long) x & COORD_MASK) << 34
                | ((long) y & COORD_MASK) << 17
                | ((long) z & COORD_MASK);
        return (payload << Y_BITS) | ESCAPE_Y;
    }

    public static int unpackX(long packed) {
        requireEscaped(packed);
        return signExtend((packed >>> (Y_BITS + 34)) & COORD_MASK);
    }

    public static int unpackY(long packed) {
        requireEscaped(packed);
        return signExtend((packed >>> (Y_BITS + 17)) & COORD_MASK);
    }

    public static int unpackZ(long packed) {
        requireEscaped(packed);
        return signExtend((packed >>> Y_BITS) & COORD_MASK);
    }

    private static int signExtend(long value) {
        int result = (int) value;
        return (result << 15) >> 15;
    }

    private static void checkCoordinate(String axis, int value) {
        if (value < EXTENDED_COORD_MIN || value > EXTENDED_COORD_MAX) {
            throw new IllegalArgumentException("Extended BlockPos " + axis + " outside supported range: " + value);
        }
    }

    private static void requireEscaped(long packed) {
        if (!isEscaped(packed)) throw new IllegalArgumentException("Not an extended BlockPos value");
    }
}
