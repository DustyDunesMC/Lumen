package net.dustydunes.lumen.examples.ui;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.Nullable;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * The demo's type. Headings and menu labels are set in Chinese Rocks when the server has it: the font is Typodermic's
 * freeware, not open source, so Lumen does not ship it, and the demo reads it from {@code fonts/chinese-rocks.ttf} in its
 * working directory ({@code examples/run}). Without it they fall back to fonts Lumen's renderer bundles, squeezed
 * sideways: Inter Black as a condensed grotesk and Source Serif Bold as a woodtype-like display face. Source Serif Italic
 * stands in for the journal's hand.
 */
@Slf4j
@UtilityClass
public class Fonts {

    private static final @Nullable Font ROCKS = local(Path.of("fonts", "chinese-rocks.ttf"));

    private static final Font BLACK = load("fonts/Inter-Black.ttf");

    private static final Font SEMI_BOLD = load("fonts/Inter-SemiBold.ttf");

    private static final Font SERIF_BOLD = load("fonts/SourceSerif4-Bold.ttf");

    private static final Font SERIF_ITALIC = load("fonts/SourceSerif4-It.ttf");

    /**
     * Tall condensed capitals for menu labels and titles.
     */
    public Font condensed(float size) {
        if (ROCKS != null) return tracked(ROCKS, 0.02f).deriveFont(size * 1.12f);
        return squeezed(tracked(BLACK, 0.03f), size, 0.72);
    }

    /**
     * Headings: Chinese Rocks spaced a little wide, or else a narrow bold serif.
     */
    public Font display(float size) {
        if (ROCKS != null) return tracked(ROCKS, 0.05f).deriveFont(size * 1.18f);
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

    private static @Nullable Font local(Path path) {
        if (!Files.isRegularFile(path)) {
            log.info("No {}, so the demo's menus use Lumen's bundled fonts; put Chinese Rocks there for the frontier type", path.toAbsolutePath());
            return null;
        }

        try (InputStream in = Files.newInputStream(path)) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (IOException | FontFormatException e) {
            log.warn("Cannot read the font at {}, so the demo's menus use Lumen's bundled fonts", path.toAbsolutePath(), e);
            return null;
        }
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
