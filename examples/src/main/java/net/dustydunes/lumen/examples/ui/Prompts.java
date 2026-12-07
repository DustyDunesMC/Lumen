package net.dustydunes.lumen.examples.ui;

import lombok.experimental.UtilityClass;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * Key prompts along the foot of a menu: the key on a small solid tile, then what it does.
 */
@UtilityClass
public class Prompts {

    /**
     * A prompt starting at x, its text's baseline at y, in [ink] on a tile of [tile]. Returns the area it covers, so the
     * next one can start after it or a click on it can be told.
     */
    public Rectangle prompt(Graphics2D g, String key, String label, int x, int y, float size, Color tile, Color ink, Color text) {
        g.setFont(Fonts.condensed(size));
        FontMetrics keys = g.getFontMetrics();
        int pad = Math.round(size * 0.4f);
        int keyWidth = Math.max(keys.stringWidth(key) + pad * 2, Math.round(size * 1.3f));
        int top = y - keys.getAscent() - pad / 2;
        int height = keys.getAscent() + pad + pad / 2;

        g.setColor(tile);
        g.fillRoundRect(x, top, keyWidth, height, pad, pad);
        g.setColor(ink);
        g.drawString(key, x + (keyWidth - keys.stringWidth(key)) / 2, y - pad / 4);

        g.setFont(Fonts.condensed(size));
        int after = x + keyWidth + Math.round(size * 0.45f);
        g.setColor(text);
        g.drawString(label.toUpperCase(), after, y - pad / 4);

        int width = after + g.getFontMetrics().stringWidth(label.toUpperCase()) - x;
        return new Rectangle(x, top, width, height);
    }

    /**
     * Prompts in a row from x, given as key, label, key, label. Returns where the row ends.
     */
    public int row(Graphics2D g, int x, int y, float size, Color tile, Color ink, Color text, String... keysAndLabels) {
        int at = x;
        for (int i = 0; i + 1 < keysAndLabels.length; i += 2) {
            Rectangle drawn = prompt(g, keysAndLabels[i], keysAndLabels[i + 1], at, y, size, tile, ink, text);
            at = drawn.x + drawn.width + Math.round(size * 1.4f);
        }
        return at;
    }

    /**
     * How wide a row of prompts would be, to right-align one.
     */
    public int width(Graphics2D g, float size, String... keysAndLabels) {
        g.setFont(Fonts.condensed(size));
        FontMetrics metrics = g.getFontMetrics();
        int pad = Math.round(size * 0.4f);
        int total = 0;
        for (int i = 0; i + 1 < keysAndLabels.length; i += 2) {
            int keyWidth = Math.max(metrics.stringWidth(keysAndLabels[i]) + pad * 2, Math.round(size * 1.3f));
            total += keyWidth + Math.round(size * 0.45f) + metrics.stringWidth(keysAndLabels[i + 1].toUpperCase());
            if (i + 2 < keysAndLabels.length) total += Math.round(size * 1.4f);
        }
        return total;
    }
}
