package net.dustydunes.lumen.examples.views;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.examples.ui.Fonts;
import net.dustydunes.lumen.examples.ui.Icons;
import net.dustydunes.lumen.examples.ui.Ink;
import net.dustydunes.lumen.examples.ui.Prompts;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * A satchel, as an overlay: a broad panel of black laid on with a dry brush, holding a row of item slots in wooden frames
 * and the chosen item's details, and round it the world as it was when it opened, blurred and darkened by the canvas's tint.
 * Everything outside the panel is transparent, so only the maps it covers are sent. A/D or W/S choose, Space uses, and
 * sneaking or the Close prompt closes it.
 */
public final class SatchelMenu implements ViewContent {

    private static final List<Item> ITEMS = List.of(
            new Item("Tonic", "A bitter draught from the doctor in town. Steadies the hand and clears the head.", 3),
            new Item("Beans", "A tin of baked beans. Not much, but it keeps a body going till supper.", 5),
            new Item("Cigar", "A fine cigar from the general store, for a quiet hour by the fire.", 2)
    );

    private final Canvas canvas;

    private final List<Rectangle> tiles = new ArrayList<>();

    private final int[] left = ITEMS.stream().mapToInt(Item::count).toArray();

    private Rectangle close = new Rectangle();

    private int chosen;

    private int hovered = -1;

    private boolean closeHovered;

    public SatchelMenu(Canvas canvas) {
        this.canvas = canvas;
        this.canvas.dither(false);
        this.canvas.transparency(true);
        this.canvas.tint(0x70080604);
        for (int i = 0; i < ITEMS.size(); i++) this.tiles.add(new Rectangle(500 + i * 215, 410, 190, 190));
        this.draw();
    }

    @Override
    public Canvas canvas() {
        return this.canvas;
    }

    @Override
    public void pointer(View view, int x, int y) {
        int tile = this.tileAt(x, y);
        boolean onClose = this.close.contains(x, y);
        view.pointer(tile >= 0 || onClose ? Pointer.HAND : Pointer.ARROW);
        if (tile == this.hovered && onClose == this.closeHovered) return;

        this.hovered = tile;
        this.closeHovered = onClose;
        this.draw();
    }

    @Override
    public void click(View view, int x, int y, Click click) {
        if (this.close.contains(x, y)) {
            view.close();
            return;
        }

        int tile = this.tileAt(x, y);
        if (tile < 0) return;
        if (tile == this.chosen) this.use(tile);
        else this.chosen = tile;
        this.draw();
    }

    @Override
    public void key(View view, Key key, boolean down) {
        if (!down) return;

        switch (key) {
            case LEFT, UP -> this.chosen = Math.floorMod(this.chosen - 1, ITEMS.size());
            case RIGHT, DOWN -> this.chosen = Math.floorMod(this.chosen + 1, ITEMS.size());
            case JUMP -> this.use(this.chosen);
            default -> {
                return;
            }
        }
        this.draw();
    }

    private void use(int item) {
        if (this.left[item] > 0) this.left[item]--;
    }

    private int tileAt(int x, int y) {
        for (int i = 0; i < this.tiles.size(); i++) if (this.tiles.get(i).contains(x, y)) return i;
        return -1;
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Ink.begin(image);
        Ink.panel(g, 400, 190, 1250, 640, 7, new Color(0x080706), new Color(0x1A1715));

        g.setFont(Fonts.condensed(104));
        g.setColor(Ink.BONE);
        g.drawString("SATCHEL", 500, 330);
        Ink.stroke(g, 498, 352, 200, 14, 11, Ink.BLOOD);
        g.setFont(Fonts.condensed(34));
        g.setColor(Ink.ASH);
        String weight = "PROVISIONS  ·  WEIGHT " + this.weight() + " / 30";
        g.drawString(weight, 1560 - g.getFontMetrics().stringWidth(weight), 330);
        g.setColor(Ink.ASH);
        g.fillRect(500, 378, 1060, 2);

        for (int i = 0; i < this.tiles.size(); i++) this.tile(g, i);
        this.details(g);

        g.setColor(Ink.ASH);
        g.fillRect(500, 650, 1060, 2);
        this.prompts(g);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }

    private void tile(Graphics2D g, int i) {
        Rectangle at = this.tiles.get(i);
        boolean chosen = i == this.chosen;
        boolean hovered = i == this.hovered;

        Ink.slot(g, at.x, at.y, at.width, 80 + i, chosen ? new Color(0x26302B) : new Color(0x161B18));
        if (chosen || hovered) {
            int inset = Math.max(6, at.width / 14) + 4;
            int line = chosen ? 4 : 2;
            g.setColor(chosen ? Ink.BONE : Ink.ASH);
            g.fillRect(at.x + inset, at.y + inset, at.width - inset * 2, line);
            g.fillRect(at.x + inset, at.y + at.height - inset - line, at.width - inset * 2, line);
            g.fillRect(at.x + inset, at.y + inset, line, at.height - inset * 2);
            g.fillRect(at.x + at.width - inset - line, at.y + inset, line, at.height - inset * 2);
        }

        int cx = at.x + at.width / 2;
        int cy = at.y + at.height / 2 - 10;
        switch (i) {
            case 0 -> Icons.tonic(g, cx, cy, 144);
            case 1 -> Icons.beans(g, cx, cy, 144);
            default -> Icons.cigar(g, cx, cy, 150);
        }

        g.setFont(Fonts.condensed(40));
        g.setColor(this.left[i] == 0 ? Ink.BLOOD : Ink.BONE);
        String count = "×" + this.left[i];
        g.drawString(count, at.x + at.width - 26 - g.getFontMetrics().stringWidth(count), at.y + at.height - 24);
    }

    private void details(Graphics2D g) {
        Item item = ITEMS.get(this.chosen);
        g.setFont(Fonts.display(62));
        g.setColor(Ink.BONE);
        g.drawString(item.name().toUpperCase(), 1180, 456);

        g.setFont(Fonts.condensed(30));
        g.setColor(this.left[this.chosen] == 0 ? Ink.BLOOD : Ink.BONE);
        g.drawString(this.left[this.chosen] == 0 ? "NONE LEFT" : this.left[this.chosen] + " IN THE SATCHEL", 1180, 500);

        g.setFont(Fonts.label(27));
        g.setColor(Ink.ASH);
        List<String> lines = wrap(g, item.description(), 380);
        for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), 1180, 550 + i * 38);
    }

    private void prompts(Graphics2D g) {
        Color tile = Ink.BONE;
        Color ink = Ink.NIGHT;
        Prompts.row(g, 500, 740, 34, tile, ink, Ink.BONE, "A/D", "Choose", "SPACE", "Use");

        int width = Prompts.width(g, 34, "SHIFT", "Close");
        Color text = this.closeHovered ? Ink.BONE : Ink.ASH;
        this.close = Prompts.prompt(g, "SHIFT", "Close", 1560 - width, 740, 34, this.closeHovered ? Ink.BONE : Ink.ASH, ink, text);
    }

    private int weight() {
        int total = 0;
        for (int count : this.left) total += count;
        return total / 2;
    }

    private static List<String> wrap(Graphics2D g, String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String tried = line.isEmpty() ? word : line + " " + word;
            if (g.getFontMetrics().stringWidth(tried) > width && !line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(tried);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    private record Item(String name, String description, int count) {
    }
}
