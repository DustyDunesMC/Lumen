package net.dustydunes.lumen.examples.views;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * A picture drawn with plain Java2D, fullscreen or as an overlay, to see views working without any page: a button that
 * lights up under the pointer and counts clicks, the last key pressed, and a close button. As an overlay it is a panel
 * over the world, which shows round it, still, under a tint.
 */
public final class TestView implements ViewContent {

    private final Canvas canvas;

    private final boolean overlay;

    private final Rectangle panel;

    private final Rectangle button;

    private final Rectangle close;

    private Rectangle hovered;

    private int clicks;

    private String lastKey = "none";

    public TestView(Canvas canvas, boolean overlay) {
        this.canvas = canvas;
        this.overlay = overlay;
        int width = canvas.width();
        int height = canvas.height();
        this.panel = overlay ? new Rectangle(width / 4, height / 4, width / 2, height / 2) : new Rectangle(0, 0, width, height);
        this.button = new Rectangle(this.panel.x + this.panel.width / 2 - 160, this.panel.y + this.panel.height / 2 - 40, 320, 80);
        this.close = new Rectangle(this.panel.x + this.panel.width - 220, this.panel.y + 30, 190, 60);

        this.canvas.transparency(overlay);
        if (overlay) this.canvas.tint(0x5508121E);
        this.draw();
    }

    @Override
    public Canvas canvas() {
        return this.canvas;
    }

    @Override
    public void pointer(View view, int x, int y) {
        Rectangle now = this.button.contains(x, y) ? this.button : this.close.contains(x, y) ? this.close : null;
        view.pointer(now == null ? Pointer.ARROW : Pointer.HAND);
        if (now == this.hovered) return;

        this.hovered = now;
        this.draw();
    }

    @Override
    public void click(View view, int x, int y, Click click) {
        if (this.close.contains(x, y)) {
            view.close();
            return;
        }
        if (!this.button.contains(x, y)) return;

        this.clicks++;
        this.draw();
    }

    @Override
    public void key(View view, Key key, boolean down) {
        if (!down) return;

        this.lastKey = key.name();
        this.draw();
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        g.setPaint(new GradientPaint(this.panel.x, this.panel.y, new Color(0x13233F), this.panel.x + this.panel.width, this.panel.y + this.panel.height, new Color(0x5B2C83)));
        if (this.overlay) g.fillRoundRect(this.panel.x, this.panel.y, this.panel.width, this.panel.height, 48, 48);
        else g.fillRect(0, 0, this.canvas.width(), this.canvas.height());

        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 64));
        g.drawString(this.overlay ? "Lumen overlay" : "Lumen view", this.panel.x + 50, this.panel.y + 100);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 30));
        g.drawString("Clicks: " + this.clicks + "   Last key: " + this.lastKey + "   Sneak to leave", this.panel.x + 50, this.panel.y + 160);

        this.button(g, this.button, "Click me");
        this.button(g, this.close, "Close");
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }

    private void button(Graphics2D g, Rectangle at, String label) {
        boolean lit = at == this.hovered;
        g.setColor(lit ? new Color(0xF2C14E) : new Color(0x3C8DBC));
        g.fillRoundRect(at.x, at.y, at.width, at.height, 24, 24);
        g.setColor(lit ? Color.BLACK : Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
        int width = g.getFontMetrics().stringWidth(label);
        g.drawString(label, at.x + (at.width - width) / 2, at.y + at.height / 2 + 12);
    }
}
