package de.funnymod.abyss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtendedBlockPosCodecTest {
    @Test
    void extendedCoordinatesRoundTripAtAbyssAndBorderExtremes() {
        assertRoundTrip(-32_000, -20_000, 32_000);
        assertRoundTrip(32_000, 20_000, -32_000);
        assertRoundTrip(-65_536, 32_751, 65_535);
    }

    @Test
    void vanillaYRangeKeepsExistingEncodingPath() {
        assertFalse(ExtendedBlockPosCodec.needsEscape(-2048));
        assertFalse(ExtendedBlockPosCodec.needsEscape(2046));
        assertTrue(ExtendedBlockPosCodec.needsEscape(2047));
        assertTrue(ExtendedBlockPosCodec.needsEscape(-2049));
    }

    @Test
    void escapeMarkerDoesNotCollideWithVanillaNegativeOneY() {
        assertFalse(ExtendedBlockPosCodec.isEscaped(0xFFF));
        assertTrue(ExtendedBlockPosCodec.isEscaped(0x7FF));
        assertEquals(0x7FFL, ExtendedBlockPosCodec.pack(12, 20_000, -7) & 0xFFFL);
    }

    @Test
    void rejectsCoordinatesThatWouldOverflowEscapeEncoding() {
        assertThrows(IllegalArgumentException.class, () -> ExtendedBlockPosCodec.pack(65_536, 20_000, 0));
    }

    private static void assertRoundTrip(int x, int y, int z) {
        long packed = ExtendedBlockPosCodec.pack(x, y, z);
        assertTrue(ExtendedBlockPosCodec.isEscaped(packed));
        assertEquals(x, ExtendedBlockPosCodec.unpackX(packed));
        assertEquals(y, ExtendedBlockPosCodec.unpackY(packed));
        assertEquals(z, ExtendedBlockPosCodec.unpackZ(packed));
    }
}
