package ai.resourcepack.ui.framework.render;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** screens.dither: a flat grey between two luma levels is a dot pattern with dithering and one colour without. */
class PaletteDitherTest {
    private static final java.util.function.IntUnaryOperator COLOURS = c -> 0xFF000000 | (c * 0x9E3779B1);

    /** A 128x128 picture of one grey, Y 136 (luma level 15.47 of 0..29), neutral chroma. */
    private static byte[] flatGrey() {
        byte[] ycc = new byte[128 * 128 * 3];
        for (int i = 0; i < 128 * 128; i++) {
            ycc[i * 3] = (byte) 136;
            ycc[i * 3 + 1] = (byte) 128;
            ycc[i * 3 + 2] = (byte) 128;
        }
        return ycc;
    }

    /** Colours used below the first four rows (row 0 and 1 carry the marker and the layer hint). */
    private static Set<Byte> coloursBelowHeader(byte[] out) {
        Set<Byte> seen = new HashSet<>();
        for (int i = 4 * 128; i < out.length; i++) seen.add(out[i]);
        return seen;
    }

    @Test
    void hiDithersByDefault() {
        byte[] out = new byte[128 * 128];
        new Palette(COLOURS).encodeHi(flatGrey(), 128, 0, 0, out, false);
        assertTrue(coloursBelowHeader(out).size() > 1, "a grey between two levels should dither");
    }

    @Test
    void hiWithoutDitherIsFlat() {
        Palette palette = new Palette(COLOURS, false);
        byte[] out = new byte[128 * 128];
        palette.encodeHi(flatGrey(), 128, 0, 0, out, false);
        // Every pixel of a block carries a different chroma digit, so a flat block is four symbols; what must not
        // vary is the luma: the same four symbols in every block.
        Set<String> blocks = new HashSet<>();
        for (int by = 4; by < 128; by += 2) {
            for (int bx = 0; bx < 128; bx += 2) {
                int o = by * 128 + bx;
                blocks.add(out[o] + "," + out[o + 1] + "," + out[o + 128] + "," + out[o + 129]);
            }
        }
        assertEquals(1, blocks.size(), "without dithering a flat grey should be one block, repeated");
    }

    @Test
    void plainWithoutDitherIsFlat() {
        byte[] ycc = new byte[128 * 128 * 3];
        for (int i = 0; i < 128 * 128; i++) Palette.rgbToYcc(0x6b6e74, ycc, i * 3);
        byte[] out = new byte[128 * 128];
        new Palette(COLOURS, false).encodePlain(ycc, 128, 0, 0, out, false);
        Set<Byte> seen = new HashSet<>();
        for (byte b : out) seen.add(b);
        assertEquals(1, seen.size(), "without dithering a flat colour should be one map colour");
    }
}
