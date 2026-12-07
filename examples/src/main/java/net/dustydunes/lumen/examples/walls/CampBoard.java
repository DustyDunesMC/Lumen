package net.dustydunes.lumen.examples.walls;

import net.dustydunes.lumen.Lumen;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.examples.ui.MenuStyle;
import net.dustydunes.lumen.examples.views.JournalView;
import net.dustydunes.lumen.examples.views.SatchelMenu;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.view.ViewContent;
import net.dustydunes.lumen.view.ViewOptions;
import net.dustydunes.lumen.wall.WallContent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.entity.Player;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * A board at camp, on a 4 × 3 wall: pin a notice (a click counter), open the journal fullscreen, or open the satchel as
 * an overlay. Everybody sees the same canvas, so whoever's crosshair is on a row lights it for all.
 */
public final class CampBoard implements WallContent {

    private static final List<String> LABELS = List.of("Pin a notice", "Open journal", "Open satchel");

    private final Lumen lumen;

    private final Canvas canvas;

    private final List<Rectangle> rows;

    private int hovered = -1;

    private int notices;

    public CampBoard(Lumen lumen, Canvas canvas) {
        this.lumen = lumen;
        this.canvas = canvas;
        this.canvas.dither(false);
        this.rows = List.of(new Rectangle(28, 168, 456, 50), new Rectangle(28, 224, 456, 50), new Rectangle(28, 280, 456, 50));
        this.draw();
    }

    @Override
    public Canvas canvas(Player viewer) {
        return this.canvas;
    }

    @Override
    public void look(Player viewer, int x, int y) {
        this.hover(this.rowAt(x, y));
    }

    @Override
    public void lookAway(Player viewer) {
        this.hover(-1);
    }

    @Override
    public void click(Player viewer, int x, int y, Click click) {
        switch (this.rowAt(x, y)) {
            case 0 -> {
                this.notices++;
                this.draw();
            }
            case 1 -> this.open(viewer, new JournalView(this.lumen.canvas(16, 9)), ViewOptions.DEFAULT);
            case 2 -> this.open(viewer, new SatchelMenu(this.lumen.canvas(16, 9)), new ViewOptions(0, true, true));
            default -> {
            }
        }
    }

    private void open(Player viewer, ViewContent content, ViewOptions options) {
        try {
            this.lumen.openView(viewer, content, options);
        } catch (IllegalStateException refused) {
            viewer.sendMessage(Component.text(refused.getMessage(), NamedTextColor.RED));
        }
    }

    private int rowAt(int x, int y) {
        for (int i = 0; i < this.rows.size(); i++) if (this.rows.get(i).contains(x, y)) return i;
        return -1;
    }

    private void hover(int row) {
        if (this.hovered == row) return;

        this.hovered = row;
        this.draw();
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = MenuStyle.begin(image);
        g.setColor(MenuStyle.INK);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());

        MenuStyle.text(g, "VALLEY CAMP", 32, 52, 15, MenuStyle.MUTED);
        MenuStyle.heading(g, "Notice Board", 30, 104, 42);
        MenuStyle.rule(g, 32, 126, 448, 2);
        MenuStyle.text(g, "Notices pinned: " + this.notices, 32, 152, 16, MenuStyle.MUTED);

        for (int i = 0; i < this.rows.size(); i++) MenuStyle.row(g, this.rows.get(i), LABELS.get(i), false, i == this.hovered, 18);

        MenuStyle.rule(g, 32, 346, 448, 1);
        MenuStyle.text(g, "Aim and click to choose", 32, 370, 14, MenuStyle.MUTED);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }
}
