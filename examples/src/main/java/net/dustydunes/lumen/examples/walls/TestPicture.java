package net.dustydunes.lumen.examples.walls;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.wall.WallContent;
import net.minestom.server.entity.Player;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * A picture drawn with plain Java2D, to see walls working without any page: a gradient, some text and one button that
 * lights up under a crosshair and counts the clicks it gets. Everybody sees the same canvas, so whoever's crosshair is on
 * the button lights it for all.
 */
public final class TestPicture implements WallContent {

    private final Canvas canvas;

    private final Rectangle button;

    private boolean hovered;

    private int clicks;

    public TestPicture(Canvas canvas) {
        this.canvas = canvas;
        this.button = new Rectangle(canvas.width() / 2 - 120, canvas.height() - 110, 240, 64);
        this.draw();
    }

    @Override
    public Canvas canvas(Player viewer) {
        return this.canvas;
    }

    @Override
    public void look(Player viewer, int x, int y) {
        this.hover(this.button.contains(x, y));
    }

    @Override
    public void lookAway(Player viewer) {
        this.hover(false);
    }

    @Override
    public void click(Player viewer, int x, int y, Click click) {
        if (!this.button.contains(x, y)) return;

        this.clicks++;
        this.draw();
    }

    private void hover(boolean hovered) {
        if (this.hovered == hovered) return;

        this.hovered = hovered;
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

        g.setColor(this.hovered ? new Color(0xF2C14E) : new Color(0x3C8DBC));
        g.fillRoundRect(this.button.x, this.button.y, this.button.width, this.button.height, 24, 24);
        g.setColor(this.hovered ? Color.BLACK : Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        g.drawString("Click me", this.button.x + 62, this.button.y + 42);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }
}
