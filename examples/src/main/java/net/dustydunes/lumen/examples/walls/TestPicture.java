package net.dustydunes.lumen.examples.walls;

import net.dustydunes.lumen.Lumen;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.examples.views.TestView;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.view.ViewOptions;
import net.dustydunes.lumen.wall.WallContent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.entity.Player;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * A picture drawn with plain Java2D, to see walls working without any page: a gradient, some text, a button that lights
 * up under a crosshair and counts the clicks it gets, and two that open {@link TestView} fullscreen and as a blurred
 * overlay. Everybody sees the same canvas, so whoever's crosshair is on a button lights it for all.
 */
public final class TestPicture implements WallContent {

    private final Lumen lumen;

    private final Canvas canvas;

    private final Rectangle counter;

    private final Rectangle fullscreen;

    private final Rectangle overlay;

    private Rectangle hovered;

    private int clicks;

    public TestPicture(Lumen lumen, Canvas canvas) {
        this.lumen = lumen;
        this.canvas = canvas;
        int bottom = canvas.height() - 100;
        this.counter = new Rectangle(30, bottom, 140, 64);
        this.fullscreen = new Rectangle(186, bottom, 140, 64);
        this.overlay = new Rectangle(342, bottom, 140, 64);
        this.draw();
    }

    @Override
    public Canvas canvas(Player viewer) {
        return this.canvas;
    }

    @Override
    public void look(Player viewer, int x, int y) {
        this.hover(this.at(x, y));
    }

    @Override
    public void lookAway(Player viewer) {
        this.hover(null);
    }

    @Override
    public void click(Player viewer, int x, int y, Click click) {
        Rectangle button = this.at(x, y);
        if (button == this.counter) {
            this.clicks++;
            this.draw();
        } else if (button == this.fullscreen) {
            this.open(viewer, false);
        } else if (button == this.overlay) {
            this.open(viewer, true);
        }
    }

    private void open(Player viewer, boolean overlay) {
        Canvas canvas = this.lumen.canvas(16, 9);
        ViewOptions options = overlay ? new ViewOptions(0, true, true) : ViewOptions.DEFAULT;
        try {
            this.lumen.openView(viewer, new TestView(canvas, overlay), options);
        } catch (IllegalStateException refused) {
            viewer.sendMessage(Component.text(refused.getMessage(), NamedTextColor.RED));
        }
    }

    private Rectangle at(int x, int y) {
        for (Rectangle button : List.of(this.counter, this.fullscreen, this.overlay)) if (button.contains(x, y)) return button;
        return null;
    }

    private void hover(Rectangle button) {
        if (this.hovered == button) return;

        this.hovered = button;
        this.draw();
    }

    private void draw() {
        int width = this.canvas.width();
        int height = this.canvas.height();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        g.setPaint(new GradientPaint(0, 0, new Color(0x1B2A49), width, height, new Color(0x7A3E9D)));
        g.fillRect(0, 0, width, height);

        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 56));
        g.drawString("Lumen", 40, 90);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 24));
        g.drawString("A wall of maps, drawn in full colour.", 40, 135);
        g.drawString("Clicks: " + this.clicks, 40, 175);

        this.button(g, this.counter, "Click me");
        this.button(g, this.fullscreen, "Fullscreen");
        this.button(g, this.overlay, "Overlay");
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }

    private void button(Graphics2D g, Rectangle at, String label) {
        boolean lit = at == this.hovered;
        g.setColor(lit ? new Color(0xF2C14E) : new Color(0x3C8DBC));
        g.fillRoundRect(at.x, at.y, at.width, at.height, 20, 20);
        g.setColor(lit ? Color.BLACK : Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        int width = g.getFontMetrics().stringWidth(label);
        g.drawString(label, at.x + (at.width - width) / 2, at.y + 40);
    }
}
