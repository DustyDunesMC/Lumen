package net.dustydunes.lumen.examples.ui;

import lombok.experimental.UtilityClass;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * The demo's menus' look: dark, flat panels, bone-white serif headings with wide letter spacing, thin muted rules, and a
 * red marker beside the chosen row. No gradients and no soft shadows: every area is one flat colour, so a canvas drawn
 * with this needs no dithering and comes out as clean map colours. The fonts are the ones Lumen's renderer bundles.
 */
@UtilityClass
public class MenuStyle {

    public static final Color INK = new Color(0x121110);

    public static final Color PANEL = new Color(0x1B1916);

    public static final Color ROW = new Color(0x2A2520);

    public static final Color LINE = new Color(0x5C5549);

    public static final Color TEXT = new Color(0xEDE6D6);

    public static final Color MUTED = new Color(0x978F80);

    public static final Color ACCENT = new Color(0xA8261D);

    private static final Font SERIF = load("fonts/SourceSerif4-Bold.ttf");

    private static final Font SANS = load("fonts/Inter-Medium.ttf");

    private static final Font SANS_BOLD = load("fonts/Inter-Bold.ttf");

    /**
     * A picture to draw a menu into, with text and shapes antialiased.
     */
    public Graphics2D begin(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }

    /**
     * A heading in capitals, spaced wide, its baseline at (x, y).
     */
    public void heading(Graphics2D g, String text, int x, int y, float size) {
        g.setFont(SERIF.deriveFont(size).deriveFont(Map.of(TextAttribute.TRACKING, 0.14f)));
        g.setColor(TEXT);
        g.drawString(text.toUpperCase(), x, y);
    }

    /**
     * Body text, its baseline at (x, y).
     */
    public void text(Graphics2D g, String text, int x, int y, float size, Color color) {
        g.setFont(SANS.deriveFont(size));
        g.setColor(color);
        g.drawString(text, x, y);
    }

    /**
     * Body text ending at [right], its baseline at y.
     */
    public void textRight(Graphics2D g, String text, int right, int y, float size, Color color) {
        g.setFont(SANS.deriveFont(size));
        g.setColor(color);
        g.drawString(text, right - g.getFontMetrics().stringWidth(text), y);
    }

    /**
     * A thin horizontal rule.
     */
    public void rule(Graphics2D g, int x, int y, int width, int thickness) {
        g.setColor(LINE);
        g.fillRect(x, y, width, thickness);
    }

    /**
     * One row of a menu: a darker band under the pointer, and a red marker and bright text when [chosen].
     */
    public void row(Graphics2D g, Rectangle at, String label, boolean chosen, boolean hovered, float size) {
        if (hovered || chosen) {
            g.setColor(ROW);
            g.fillRect(at.x, at.y, at.width, at.height);
        }
        if (chosen) {
            g.setColor(ACCENT);
            g.fillRect(at.x, at.y, Math.max(4, Math.round(size / 5)), at.height);
        }

        g.setFont(SANS_BOLD.deriveFont(size).deriveFont(Map.of(TextAttribute.TRACKING, 0.06f)));
        g.setColor(chosen || hovered ? TEXT : MUTED);
        int baseline = at.y + (at.height + g.getFontMetrics().getAscent() - g.getFontMetrics().getDescent()) / 2;
        g.drawString(label.toUpperCase(), at.x + Math.round(size * 1.2f), baseline);
    }

    /**
     * A key hint: the key in a thin box, then what it does. Returns where the next hint can start.
     */
    public int keyHint(Graphics2D g, String key, String label, int x, int y, float size) {
        g.setFont(SANS_BOLD.deriveFont(size));
        int keyWidth = g.getFontMetrics().stringWidth(key);
        int pad = Math.round(size * 0.45f);
        int boxHeight = Math.round(size * 1.6f);
        int top = y - Math.round(size * 1.15f);
        g.setColor(LINE);
        g.setStroke(new BasicStroke(Math.max(2, size / 12)));
        g.drawRect(x, top, keyWidth + pad * 2, boxHeight);
        g.setColor(TEXT);
        g.drawString(key, x + pad, y);

        int after = x + keyWidth + pad * 2 + Math.round(size * 0.6f);
        text(g, label, after, y, size, MUTED);
        return after + g.getFontMetrics().stringWidth(label) + Math.round(size * 1.6f);
    }

    private static Font load(String path) {
        try (InputStream in = MenuStyle.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("No font at " + path);
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (FontFormatException e) {
            throw new IllegalStateException("Cannot read the font at " + path, e);
        }
    }
}
