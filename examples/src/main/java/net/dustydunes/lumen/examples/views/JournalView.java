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
 * A journal, fullscreen: tabs down the left, the chosen tab's page on the right, and key hints along the bottom. The
 * pointer chooses a tab, and so do W and S with Space; the ledger counts clicks and shows the last key pressed. Sneaking or
 * the last tab gets up.
 */
public final class JournalView implements ViewContent {

    private static final List<String> TABS = List.of("Overview", "Ledger", "Bounties", "Skills", "Close journal");

    private static final List<List<String>> PAGES = List.of(
            List.of("Day 12 at Valley Camp.", "The herd crossed the river at dawn, and the wagon held.", "Supplies are low; the store in town opens at eight."),
            List.of(),
            List.of("Three notices on the board, none of them small.", "The sheriff pays on delivery, not on promises."),
            List.of("Riding: steady.", "Aim: improving.", "Patience: needs work.")
    );

    private final Canvas canvas;

    private final List<Rectangle> tabs = new ArrayList<>();

    private int chosen;

    private int hovered = -1;

    private int clicks;

    private String lastKey = "none";

    public JournalView(Canvas canvas) {
        this.canvas = canvas;
        this.canvas.dither(false);
        for (int i = 0; i < TABS.size(); i++) this.tabs.add(new Rectangle(120, 290 + i * 104, 560, 88));
        this.draw();
    }

    @Override
    public Canvas canvas() {
        return this.canvas;
    }

    @Override
    public void pointer(View view, int x, int y) {
        int tab = this.tabAt(x, y);
        view.pointer(tab >= 0 ? Pointer.HAND : Pointer.ARROW);
        if (tab == this.hovered) return;

        this.hovered = tab;
        this.draw();
    }

    @Override
    public void click(View view, int x, int y, Click click) {
        this.clicks++;
        int tab = this.tabAt(x, y);
        if (tab >= 0) this.choose(view, tab);
        else this.draw();
    }

    @Override
    public void key(View view, Key key, boolean down) {
        if (!down) return;

        this.lastKey = key.name();
        switch (key) {
            case UP -> this.chosen = Math.floorMod(this.chosen - 1, TABS.size());
            case DOWN -> this.chosen = Math.floorMod(this.chosen + 1, TABS.size());
            case JUMP -> {
                this.choose(view, this.chosen);
                return;
            }
            default -> {
            }
        }
        this.draw();
    }

    private void choose(View view, int tab) {
        if (tab == TABS.size() - 1) {
            view.close();
            return;
        }

        this.chosen = tab;
        this.draw();
    }

    private int tabAt(int x, int y) {
        for (int i = 0; i < this.tabs.size(); i++) if (this.tabs.get(i).contains(x, y)) return i;
        return -1;
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = MenuStyle.begin(image);
        g.setColor(MenuStyle.INK);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());

        MenuStyle.text(g, "VALLEY CAMP  ·  DAY 12", 124, 120, 30, MenuStyle.MUTED);
        MenuStyle.heading(g, "Journal", 118, 210, 96);
        MenuStyle.rule(g, 120, 240, 1808, 3);

        for (int i = 0; i < this.tabs.size(); i++) MenuStyle.row(g, this.tabs.get(i), TABS.get(i), i == this.chosen, i == this.hovered, 34);

        g.setColor(MenuStyle.PANEL);
        g.fillRect(760, 290, 1168, 712);
        MenuStyle.heading(g, TABS.get(this.chosen), 820, 380, 56);
        MenuStyle.rule(g, 820, 410, 1048, 2);
        List<String> lines = this.chosen == 1
                ? List.of("Clicks recorded: " + this.clicks, "Last key pressed: " + this.lastKey, "Every click and key lands here, wherever you aim.")
                : PAGES.get(this.chosen);
        for (int i = 0; i < lines.size(); i++) MenuStyle.text(g, lines.get(i), 820, 480 + i * 62, 36, i == 0 ? MenuStyle.TEXT : MenuStyle.MUTED);

        MenuStyle.rule(g, 120, 1050, 1808, 2);
        int x = MenuStyle.keyHint(g, "W/S", "Choose", 120, 1112, 30);
        x = MenuStyle.keyHint(g, "SPACE", "Select", x, 1112, 30);
        MenuStyle.keyHint(g, "SHIFT", "Back", x, 1112, 30);
        MenuStyle.textRight(g, "Lumen", 1928, 1112, 30, MenuStyle.LINE);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }
}
