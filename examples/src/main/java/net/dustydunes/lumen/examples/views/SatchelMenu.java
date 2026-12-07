package net.dustydunes.lumen.examples.views;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.examples.ui.MenuStyle;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * A satchel, as an overlay: one flat panel in the middle of the screen, and round it the world as it was when it opened,
 * blurred and darkened by the canvas's tint. Everything outside the panel is transparent, so only the maps the panel
 * covers are sent. W and S with Space choose too, and sneaking or the last row closes it.
 */
public final class SatchelMenu implements ViewContent {

    private static final List<String> ITEMS = List.of("Drink tonic", "Eat beans", "Smoke a cigar", "Close satchel");

    private final Canvas canvas;

    private final Rectangle panel;

    private final List<Rectangle> rows = new ArrayList<>();

    private final int[] used = new int[ITEMS.size()];

    private int chosen;

    private int hovered = -1;

    public SatchelMenu(Canvas canvas) {
        this.canvas = canvas;
        this.canvas.dither(false);
        this.canvas.transparency(true);
        this.canvas.tint(0x66080604);
        this.panel = new Rectangle(canvas.width() / 2 - 460, canvas.height() / 2 - 330, 920, 660);
        for (int i = 0; i < ITEMS.size(); i++) this.rows.add(new Rectangle(this.panel.x + 40, this.panel.y + 170 + i * 96, this.panel.width - 80, 80));
        this.draw();
    }

    @Override
    public Canvas canvas() {
        return this.canvas;
    }

    @Override
    public void pointer(View view, int x, int y) {
        int row = this.rowAt(x, y);
        view.pointer(row >= 0 ? Pointer.HAND : Pointer.ARROW);
        if (row == this.hovered) return;

        this.hovered = row;
        this.draw();
    }

    @Override
    public void click(View view, int x, int y, Click click) {
        int row = this.rowAt(x, y);
        if (row >= 0) this.use(view, row);
    }

    @Override
    public void key(View view, Key key, boolean down) {
        if (!down) return;

        switch (key) {
            case UP -> this.chosen = Math.floorMod(this.chosen - 1, ITEMS.size());
            case DOWN -> this.chosen = Math.floorMod(this.chosen + 1, ITEMS.size());
            case JUMP -> {
                this.use(view, this.chosen);
                return;
            }
            default -> {
                return;
            }
        }
        this.draw();
    }

    private void use(View view, int row) {
        if (row == ITEMS.size() - 1) {
            view.close();
            return;
        }

        this.chosen = row;
        this.used[row]++;
        this.draw();
    }

    private int rowAt(int x, int y) {
        for (int i = 0; i < this.rows.size(); i++) if (this.rows.get(i).contains(x, y)) return i;
        return -1;
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = MenuStyle.begin(image);
        g.setColor(MenuStyle.PANEL);
        g.fillRect(this.panel.x, this.panel.y, this.panel.width, this.panel.height);
        g.setColor(MenuStyle.LINE);
        g.drawRect(this.panel.x, this.panel.y, this.panel.width - 1, this.panel.height - 1);

        MenuStyle.heading(g, "Satchel", this.panel.x + 52, this.panel.y + 100, 64);
        MenuStyle.textRight(g, "Weight 4 / 30", this.panel.x + this.panel.width - 52, this.panel.y + 96, 28, MenuStyle.MUTED);
        MenuStyle.rule(g, this.panel.x + 52, this.panel.y + 130, this.panel.width - 104, 2);

        for (int i = 0; i < this.rows.size(); i++) {
            Rectangle row = this.rows.get(i);
            MenuStyle.row(g, row, ITEMS.get(i), i == this.chosen, i == this.hovered, 30);
            if (i < ITEMS.size() - 1) MenuStyle.textRight(g, "× " + this.used[i], row.x + row.width - 32, row.y + 52, 28, MenuStyle.MUTED);
        }

        int bottom = this.panel.y + this.panel.height - 40;
        int x = MenuStyle.keyHint(g, "W/S", "Choose", this.panel.x + 52, bottom, 26);
        x = MenuStyle.keyHint(g, "SPACE", "Use", x, bottom, 26);
        MenuStyle.keyHint(g, "SHIFT", "Close", x, bottom, 26);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }
}
