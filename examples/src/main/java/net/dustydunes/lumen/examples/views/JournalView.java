package net.dustydunes.lumen.examples.views;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.examples.ui.Fonts;
import net.dustydunes.lumen.examples.ui.Ink;
import net.dustydunes.lumen.examples.ui.Prompts;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * A journal, fullscreen: an open book on a dark desk. The left page lists its chapters, the chosen one under a stroke of
 * red ink; the right page is that chapter, written and sketched in ink. The pointer chooses a chapter, and so do W and S
 * with Space; the ledger counts clicks and shows the last key pressed. Sneaking or the last entry closes the book.
 */
public final class JournalView implements ViewContent {

    private static final List<String> CHAPTERS = List.of("Overview", "Ledger", "Bounties", "Skills", "Close journal");

    private final Canvas canvas;

    private final List<Rectangle> entries = new ArrayList<>();

    private int chosen;

    private int hovered = -1;

    private int clicks;

    private String lastKey = "none yet";

    public JournalView(Canvas canvas) {
        this.canvas = canvas;
        this.canvas.dither(false);
        for (int i = 0; i < CHAPTERS.size(); i++) this.entries.add(new Rectangle(230, 420 + i * 104 + (i == CHAPTERS.size() - 1 ? 40 : 0), 680, 88));
        this.draw();
    }

    @Override
    public Canvas canvas() {
        return this.canvas;
    }

    @Override
    public void pointer(View view, int x, int y) {
        int entry = this.entryAt(x, y);
        view.pointer(entry >= 0 ? Pointer.HAND : Pointer.ARROW);
        if (entry == this.hovered) return;

        this.hovered = entry;
        this.draw();
    }

    @Override
    public void click(View view, int x, int y, Click click) {
        this.clicks++;
        int entry = this.entryAt(x, y);
        if (entry >= 0) this.choose(view, entry);
        else this.draw();
    }

    @Override
    public void key(View view, Key key, boolean down) {
        if (!down) return;

        this.lastKey = key.name().toLowerCase().replace('_', ' ');
        switch (key) {
            case UP -> this.chosen = Math.floorMod(this.chosen - 1, CHAPTERS.size());
            case DOWN -> this.chosen = Math.floorMod(this.chosen + 1, CHAPTERS.size());
            case JUMP -> {
                this.choose(view, this.chosen);
                return;
            }
            default -> {
            }
        }
        this.draw();
    }

    private void choose(View view, int entry) {
        if (entry == CHAPTERS.size() - 1) {
            view.close();
            return;
        }

        this.chosen = entry;
        this.draw();
    }

    private int entryAt(int x, int y) {
        for (int i = 0; i < this.entries.size(); i++) if (this.entries.get(i).contains(x, y)) return i;
        return -1;
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = Ink.begin(image);
        g.setColor(Ink.DESK);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());

        Ink.patch(g, 130, 90, 1788, 940, 1, Ink.LEATHER);
        Ink.paper(g, 160, 112, 860, 896, 2, Ink.PAPER, Ink.PAPER_SHADE);
        Ink.paper(g, 1028, 112, 860, 896, 3, Ink.PAPER, Ink.PAPER_SHADE);
        g.setColor(Ink.PAPER_SHADE);
        g.fillRect(1010, 118, 30, 884);
        g.setColor(Ink.FADED);
        for (int y = 150; y < 990; y += 60) g.fillRect(1022, y, 4, 22);

        this.contents(g);
        this.chapter(g);

        Prompts.row(g, 160, 1100, 36, Ink.BONE, Ink.NIGHT, Ink.BONE, "W/S", "Choose", "SPACE", "Select", "SHIFT", "Close");
        g.setFont(Fonts.condensed(36));
        g.setColor(Ink.FADED);
        g.drawString("VALLEY CAMP  ·  DAY 12", 1888 - g.getFontMetrics().stringWidth("VALLEY CAMP  ·  DAY 12"), 1100);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }

    private void contents(Graphics2D g) {
        g.setFont(Fonts.display(120));
        g.setColor(Ink.INK);
        g.drawString("JOURNAL", 230, 280);
        g.setFont(Fonts.hand(36));
        g.setColor(Ink.FADED);
        g.drawString("being the account of a long summer", 236, 336);
        Ink.line(g, 230, 366, 680, 3, 21, Ink.INK);

        for (int i = 0; i < this.entries.size(); i++) {
            Rectangle at = this.entries.get(i);
            boolean chosen = i == this.chosen;
            boolean hovered = i == this.hovered;
            if (i == this.entries.size() - 1) Ink.line(g, 230, at.y - 30, 680, 2, 22, Ink.FADED);
            if (chosen) Ink.stroke(g, at.x - 16, at.y + 6, 560, at.height - 10, 30 + i, Ink.BLOOD);

            int baseline = at.y + at.height - 24;
            if (hovered && !chosen) this.marker(g, at.x + 4, baseline - 18);
            g.setFont(Fonts.display(54));
            g.setColor(chosen ? Ink.BONE : Ink.INK);
            g.drawString(CHAPTERS.get(i).toUpperCase(), at.x + (hovered && !chosen ? 44 : 20), baseline);
        }

        g.setFont(Fonts.hand(30));
        g.setColor(Ink.FADED);
        g.drawString("— 11 —", 230, 980);
    }

    private void marker(Graphics2D g, int x, int y) {
        Polygon arrow = new Polygon(new int[]{x, x + 26, x}, new int[]{y - 13, y, y + 13}, 3);
        g.setColor(Ink.INK);
        g.fillPolygon(arrow);
    }

    private void chapter(Graphics2D g) {
        String title = CHAPTERS.get(this.chosen);
        g.setFont(Fonts.display(84));
        g.setColor(Ink.INK);
        g.drawString(title.toUpperCase(), 1110, 260);
        Ink.line(g, 1110, 290, 700, 3, 40 + this.chosen, Ink.INK);

        switch (this.chosen) {
            case 0 -> this.overview(g);
            case 1 -> this.ledger(g);
            case 2 -> this.bounties(g);
            default -> this.skills(g);
        }

        g.setFont(Fonts.hand(30));
        g.setColor(Ink.FADED);
        g.drawString("— 12 —", 1760, 980);
    }

    private void overview(Graphics2D g) {
        this.write(g, 380, "Day twelve at Valley Camp. The herd", "crossed the river at dawn, and the", "wagon held. Supplies run low; the", "store in town opens at eight.");

        g.setColor(Ink.INK);
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawPolyline(new int[]{1130, 1250, 1320, 1420, 1500, 1610, 1700, 1800}, new int[]{850, 690, 750, 620, 730, 660, 740, 850}, 8);
        g.drawOval(1660, 600, 60, 60);
        g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawPolyline(new int[]{1180, 1300, 1420, 1560, 1760}, new int[]{880, 866, 886, 866, 880}, 5);
        g.drawPolyline(new int[]{1240, 1360, 1480, 1620}, new int[]{904, 890, 908, 893}, 4);
        g.setStroke(new BasicStroke(1));
        g.setFont(Fonts.hand(28));
        g.setColor(Ink.FADED);
        g.drawString("the ridge from camp, evening", 1130, 944);
    }

    private void ledger(Graphics2D g) {
        this.write(g, 380, "Every click and every key lands here,", "wherever on the page you aim.");

        String[][] rows = {{"Clicks recorded", String.valueOf(this.clicks)}, {"Last key pressed", this.lastKey}};
        for (int i = 0; i < rows.length; i++) {
            int y = 570 + i * 90;
            g.setFont(Fonts.hand(42));
            g.setColor(Ink.INK);
            g.drawString(rows[i][0], 1110, y);
            g.drawString(rows[i][1], 1810 - g.getFontMetrics().stringWidth(rows[i][1]), y);
            Ink.line(g, 1110, y + 22, 700, 2, 50 + i, Ink.FADED);
        }

        Ink.tally(g, Math.min(this.clicks, 40), 1120, 790, 70, Ink.INK);
        if (this.clicks > 40) {
            g.setFont(Fonts.hand(36));
            g.drawString("and more besides", 1120, 920);
        }
    }

    private void bounties(Graphics2D g) {
        this.write(g, 380, "The sheriff pays on delivery,", "not on promises.");

        AffineTransform before = g.getTransform();
        g.rotate(Math.toRadians(3), 1460, 700);
        Ink.paper(g, 1260, 480, 400, 450, 60, Ink.PAPER_SHADE, Ink.FADED);
        g.setFont(Fonts.display(76));
        g.setColor(Ink.INK);
        g.drawString("WANTED", 1460 - g.getFontMetrics().stringWidth("WANTED") / 2, 570);
        g.setFont(Fonts.condensed(26));
        g.drawString("DEAD OR ALIVE", 1460 - g.getFontMetrics().stringWidth("DEAD OR ALIVE") / 2, 606);
        g.fillOval(1425, 630, 70, 80);
        g.fillRoundRect(1380, 700, 160, 110, 60, 60);
        g.setColor(Ink.PAPER_SHADE);
        g.fillRect(1380, 790, 160, 30);
        g.setFont(Fonts.display(72));
        g.setColor(Ink.BLOOD);
        g.drawString("$200", 1460 - g.getFontMetrics().stringWidth("$200") / 2, 890);
        g.setTransform(before);
        Ink.pin(g, 1462, 498, 12);
    }

    private void skills(Graphics2D g) {
        this.write(g, 380, "Where things stand, honestly told.");

        String[] names = {"Riding", "Aim", "Patience"};
        int[] marks = {4, 3, 1};
        for (int i = 0; i < names.length; i++) {
            int y = 520 + i * 130;
            g.setFont(Fonts.display(48));
            g.setColor(Ink.INK);
            g.drawString(names[i].toUpperCase(), 1110, y + 50);
            for (int box = 0; box < 5; box++) {
                int x = 1480 + box * 66;
                g.setColor(Ink.INK);
                g.setStroke(new BasicStroke(3));
                g.drawRect(x, y, 50, 50);
                if (box < marks[i]) Ink.patch(g, x + 8, y + 8, 35, 35, 70 + i * 5 + box, Ink.INK);
            }
            g.setStroke(new BasicStroke(1));
        }
    }

    private void write(Graphics2D g, int top, String... lines) {
        g.setFont(Fonts.hand(42));
        g.setColor(Ink.INK);
        for (int i = 0; i < lines.length; i++) g.drawString(lines[i], 1110, top + i * 58);
    }
}
