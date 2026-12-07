package net.dustydunes.lumen.examples.ui;

import lombok.experimental.UtilityClass;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * The demo's type, made from the fonts Lumen's renderer bundles. Squeezed sideways, Inter Black becomes a tall condensed
 * grotesk for menu labels and Source Serif Bold a woodtype-like display face; Source Serif Italic stands in for the
 * journal's hand.
 */
@UtilityClass
public class Fonts {

    private static final Font BLACK = load("fonts/Inter-Black.ttf");

    private static final Font SEMI_BOLD = load("fonts/Inter-SemiBold.ttf");

    private static final Font SERIF_BOLD = load("fonts/SourceSerif4-Bold.ttf");

    private static final Font SERIF_ITALIC = load("fonts/SourceSerif4-It.ttf");

    /**
     * Tall condensed capitals for menu labels and titles.
     */
    public Font condensed(float size) {
        return squeezed(tracked(BLACK, 0.03f), size, 0.72);
    }

    /**
     * A narrow bold serif for headings, spaced a little wide.
     */
    public Font display(float size) {
        return squeezed(tracked(SERIF_BOLD, 0.06f), size, 0.84);
    }

    /**
     * Handwriting's stand-in, for the journal's pages.
     */
    public Font hand(float size) {
        return SERIF_ITALIC.deriveFont(size);
    }

    /**
     * Small plain labels.
     */
    public Font label(float size) {
        return SEMI_BOLD.deriveFont(size);
    }

    private static Font tracked(Font font, float tracking) {
        return font.deriveFont(Map.of(TextAttribute.TRACKING, tracking));
    }

    private static Font squeezed(Font font, float size, double width) {
        return font.deriveFont(size).deriveFont(AffineTransform.getScaleInstance(width, 1));
    }

    private static Font load(String path) {
        try (InputStream in = Fonts.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("No font at " + path);
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (FontFormatException e) {
            throw new IllegalStateException("Cannot read the font at " + path, e);
        }
    }
}
