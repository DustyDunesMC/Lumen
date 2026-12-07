package net.dustydunes.lumen.maps;

import net.dustydunes.lumen.encoding.Palette;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MapColorsTest {

    private static final int[] UPSTREAM_BASE = {0, 8368696, 16247203, 13092807, 16711680, 10526975, 10987431, 31744, 16777215, 10791096, 9923917,
            7368816, 4210943, 9402184, 16776437, 14188339, 11685080, 6724056, 15066419, 8375321, 15892389, 5000268, 10066329, 5013401, 8339378,
            3361970, 6704179, 6717235, 10040115, 1644825, 16445005, 6085589, 4882687, 55610, 8476209, 7340544, 13742497, 10441252, 9787244,
            7367818, 12223780, 6780213, 10505550, 3746083, 8874850, 5725276, 8014168, 4996700, 4993571, 5001770, 9321518, 2430480, 12398641,
            9715553, 6035741, 1474182, 3837580, 5647422, 1356933, 6579300, 14200723, 8365974};

    private static final int[] SHADE = {180, 220, 255, 135};

    @Test
    void theTableIsTheOneUpstreamDrewWith() {
        int[] table = MapColors.load();

        for (int id = 4; id < UPSTREAM_BASE.length * 4; id++) {
            int base = UPSTREAM_BASE[id >> 2];
            int shade = SHADE[id & 3];
            int expected = 0xFF000000 | (base >> 16 & 255) * shade / 255 << 16 | (base >> 8 & 255) * shade / 255 << 8 | (base & 255) * shade / 255;
            assertEquals(expected, table[id], "packed id " + id);
        }
    }

    @Test
    void theTransparentColoursAreTransparent() {
        int[] table = MapColors.load();

        for (int id = 0; id < 4; id++) assertEquals(0, table[id] >>> 24);
    }

    @Test
    void aPaletteCanBeMadeFromIt() {
        Palette palette = assertDoesNotThrow(() -> MapColors.palette(true));

        assertEquals(palette.symbolRgb.length, Palette.SYMBOLS);
    }
}
