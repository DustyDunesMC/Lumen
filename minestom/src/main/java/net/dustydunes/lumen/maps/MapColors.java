package net.dustydunes.lumen.maps;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.experimental.UtilityClass;
import net.dustydunes.lumen.encoding.Palette;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * The client's map colour table, as the game has it ({@code MapColor.getColorFromPackedId}): a packed id is a base
 * colour's id times four plus a brightness, and its colour is the base colour scaled by that brightness (180, 220, 255
 * or 135 out of 255), opaque. The base colours come from Minestom's data for the version it speaks
 * ({@code net/minestom/data/map_colors.json} in its data jar, on the classpath beside it). Base colour 0 is transparent,
 * and so is any id the table has no base colour for.
 *
 * <p>The table has to be the client's exactly: the pack's text shader turns each map colour back into the symbol the
 * {@link Palette} gave it, so a colour off by one level decodes as another symbol.
 */
@UtilityClass
public class MapColors {

    private static final int[] BRIGHTNESS = {180, 220, 255, 135};

    /**
     * The table, as ARGB by packed id.
     */
    public int[] load() {
        int[] base = new int[64];
        try (InputStream in = MapColors.class.getClassLoader().getResourceAsStream("net/minestom/data/map_colors.json")) {
            if (in == null) throw new IllegalStateException("Minestom's data has no map_colors.json");

            for (JsonElement element : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject color = element.getAsJsonObject();
                base[color.get("id").getAsInt()] = color.get("color").getAsInt();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        int[] table = new int[256];
        for (int id = 4; id < 256; id++) {
            int rgb = base[id >> 2];
            if (rgb == 0) continue;

            int scale = BRIGHTNESS[id & 3];
            int red = (rgb >> 16 & 255) * scale / 255;
            int green = (rgb >> 8 & 255) * scale / 255;
            int blue = (rgb & 255) * scale / 255;
            table[id] = 0xFF000000 | red << 16 | green << 8 | blue;
        }
        return table;
    }

    /**
     * A palette of the client's map colours.
     *
     * @param dither whether canvases dither by default.
     */
    public Palette palette(boolean dither) {
        int[] table = load();
        return new Palette(id -> table[id], dither);
    }
}
