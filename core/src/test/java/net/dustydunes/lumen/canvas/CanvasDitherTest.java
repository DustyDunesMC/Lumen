package ai.resourcepack.ui.framework.api;

import ai.resourcepack.ui.framework.render.Palette;
import ai.resourcepack.ui.html.Page;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** A canvas's own dither choice ({@link Canvas#dither(boolean)}) and a page's {@code ui:dither}. */
class CanvasDitherTest {
    private static final java.util.function.IntUnaryOperator COLOURS = c -> 0xFF000000 | (c * 0x9E3779B1);
    private static final Palette DITHERS = new Palette(COLOURS, true);
    private static final Palette FLAT = new Palette(COLOURS, false);

    /** One map of a grey between two luma levels: dithered, a pattern; not, one 2×2 block repeated. */
    private static BufferedImage grey() {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
        int[] px = new int[128 * 128];
        Arrays.fill(px, 0x888888);
        img.setRGB(0, 0, 128, 128, px, 0, 128);
        return img;
    }

    /** The distinct 2×2 blocks of [hi] below its header rows. */
    private static int blocks(byte[] hi) {
        Set<String> seen = new HashSet<>();
        for (int by = 4; by < 128; by += 2) {
            for (int bx = 0; bx < 128; bx += 2) {
                int o = by * 128 + bx;
                seen.add(hi[o] + "," + hi[o + 1] + "," + hi[o + 128] + "," + hi[o + 129]);
            }
        }
        return seen.size();
    }

    @Test
    void startsWithTheServersSetting() {
        assertTrue(new Canvas(DITHERS, 1, 1).dither());
        assertFalse(new Canvas(FLAT, 1, 1).dither());
        assertFalse(new Canvas(FLAT, 1, 1).ditherByDefault());
    }

    @Test
    void aCanvasCanTurnItOffOrOnForItsOwnDrawings() {
        Canvas off = new Canvas(DITHERS, 1, 1);
        off.dither(false);
        off.draw(grey(), 0, 0);
        assertEquals(1, blocks(off.tile(0, Canvas.Encoding.HI)), "off on a dithering server: flat");

        Canvas on = new Canvas(FLAT, 1, 1);
        on.dither(true);
        on.draw(grey(), 0, 0);
        assertTrue(blocks(on.tile(0, Canvas.Encoding.HI)) > 1, "on on a flat server: a pattern");

        Canvas plain = new Canvas(DITHERS, 1, 1);
        plain.dither(false);
        plain.draw(grey(), 0, 0);
        Set<Byte> colours = new HashSet<>();
        for (byte b : plain.tile(0, Canvas.Encoding.PLAIN)) colours.add(b);
        assertEquals(1, colours.size(), "off: PLAIN is one colour too");
    }

    @Test
    void sharedTilesAreNotSharedAcrossTheChoice() {
        Canvas a = new Canvas(DITHERS, 1, 1), b = new Canvas(DITHERS, 1, 1);
        a.shareAlike(true);
        b.shareAlike(true);
        b.dither(false);
        a.draw(grey(), 0, 0);
        b.draw(grey(), 0, 0);
        assertNotSame(a.tile(0, Canvas.Encoding.HI), b.tile(0, Canvas.Encoding.HI));
        assertFalse(Arrays.equals(a.tile(0, Canvas.Encoding.HI), b.tile(0, Canvas.Encoding.HI)));
    }

    @Test
    void aCopyKeepsTheChoice() {
        Canvas a = new Canvas(DITHERS, 1, 1);
        a.dither(false);
        assertFalse(a.copy().dither());
    }

    private static Page page(String head) {
        return Page.of("<html><head>" + head + "</head><body></body></html>", Path.of(".").toAbsolutePath(), new Page.Loader(false, null));
    }

    @Test
    void aPageSaysWithUiDither() {
        assertNull(page("").dither());
        assertTrue(page("").dither(true));
        assertFalse(page("").dither(false));
        assertEquals(Boolean.FALSE, page("<meta name=\"ui:dither\" content=\"off\">").dither());
        assertEquals(Boolean.FALSE, page("<meta name=\"ui:dither\" content=\" None \">").dither());
        assertEquals(Boolean.TRUE, page("<meta name=\"ui:dither\" content=\"on\">").dither());
        assertFalse(page("<meta name=\"ui:dither\" content=\"off\">").dither(true));
        assertNull(page("<meta name=\"ui:dither\" content=\"sometimes\">").dither());
    }
}
