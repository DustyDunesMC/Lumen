package net.dustydunes.lumen.examples.ui;

import lombok.experimental.UtilityClass;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * Paper, ink and wood, drawn flat: every shape is one colour with a ragged, hand-made edge, and texture is specks and
 * strokes of a second flat colour, never a gradient. Maps then show the shapes as they are without dithering. Each shape
 * takes a seed, so it comes out the same at every redraw and only what changed is sent again.
 */
@UtilityClass
public class Ink {

    public static final Color NIGHT = new Color(0x0F0C0A);

    public static final Color DESK = new Color(0x1A120C);

    public static final Color LEATHER = new Color(0x3B2417);

    public static final Color PAPER = new Color(0xE6D9BB);

    public static final Color PAPER_SHADE = new Color(0xCDBD98);

    public static final Color INK = new Color(0x1E1812);

    public static final Color FADED = new Color(0x6B5B49);

    public static final Color BLOOD = new Color(0x8E1C14);

    public static final Color BONE = new Color(0xF1EBDD);

    public static final Color ASH = new Color(0x9B9183);

    public static final Color WOOD = new Color(0x4E3523);

    public static final Color WOOD_DARK = new Color(0x3C281A);

    public static final Color GRAIN = new Color(0x2C1D13);

    public static final Color BRASS = new Color(0xA88A4E);

    public static final Color BRASS_LIGHT = new Color(0xD9C08A);

    /**
     * A picture to draw into, with shapes and text antialiased.
     */
    public Graphics2D begin(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }

    /**
     * One sweep of a broad, dry brush across x to x + width: a solid body with ragged top and bottom edges, and at both
     * ends the bristles running out, as a fringe of thin streaks of every length.
     */
    public void stroke(Graphics2D g, int x, int y, int width, int height, long seed, Color color) {
        Random random = new Random(seed);
        int fringe = Math.min(height, width / 8);
        int bodyLeft = x + fringe;
        int bodyWidth = width - fringe * 2;
        int steps = Math.max(6, bodyWidth / 18);
        int rough = Math.max(1, height / 10);
        Polygon body = new Polygon();
        for (int i = 0; i <= steps; i++) body.addPoint(bodyLeft + bodyWidth * i / steps, y + random.nextInt(rough));
        for (int i = steps; i >= 0; i--) body.addPoint(bodyLeft + bodyWidth * i / steps, y + height - random.nextInt(rough));

        g.setColor(color);
        g.fillPolygon(body);
        bristles(g, bodyLeft, bodyLeft + bodyWidth, y, height, fringe, random);
    }

    /**
     * A broad panel laid on with a dry brush: square-ish, its long edges uneven, and its left and right ends fringed where
     * each pass of the brush ran out.
     */
    public void panel(Graphics2D g, int x, int y, int width, int height, long seed, Color color, Color scratches) {
        Random random = new Random(seed);
        int fringe = Math.max(12, width / 40);
        g.setColor(color);
        g.fillPolygon(ragged(x + fringe, y, width - fringe * 2, height, Math.max(4, height / 70), random));
        bristles(g, x + fringe, x + width - fringe, y + height / 40, height - height / 20, fringe, random);

        g.setColor(scratches);
        int count = width * height / 9000;
        for (int i = 0; i < count; i++) {
            int sx = x + fringe * 2 + random.nextInt(Math.max(1, width - fringe * 4));
            int sy = y + 20 + random.nextInt(Math.max(1, height - 40));
            if (random.nextInt(4) == 0) g.fillRect(sx, sy, 20 + random.nextInt(90), 1);
            else g.fillRect(sx, sy, 2, 2);
        }
    }

    /**
     * An item's slot: a wooden frame, mitred at the corners under small brass caps, round a dark felt.
     */
    public void slot(Graphics2D g, int x, int y, int size, long seed, Color felt) {
        int frame = Math.max(6, size / 14);
        Random random = new Random(seed);
        g.setColor(WOOD);
        g.fillRect(x, y, size, size);
        g.setColor(GRAIN);
        for (int i = 0; i < 6; i++) {
            int along = random.nextInt(Math.max(1, size - 20));
            int at = 2 + random.nextInt(Math.max(1, frame - 4));
            g.fillRect(x + along, y + at, 8 + random.nextInt(14), 1);
            g.fillRect(x + along, y + size - frame + at, 8 + random.nextInt(14), 1);
            g.fillRect(x + at, y + along, 1, 8 + random.nextInt(14));
            g.fillRect(x + size - frame + at, y + along, 1, 8 + random.nextInt(14));
        }
        g.drawRect(x, y, size - 1, size - 1);
        g.fillRect(x + frame - 2, y + frame - 2, size - frame * 2 + 4, size - frame * 2 + 4);

        g.setColor(felt);
        g.fillRect(x + frame, y + frame, size - frame * 2, size - frame * 2);

        int cap = frame + 2;
        for (int corner = 0; corner < 4; corner++) {
            int cx = corner % 2 == 0 ? x : x + size - cap;
            int cy = corner < 2 ? y : y + size - cap;
            g.setColor(GRAIN);
            g.fillRect(cx, cy, cap, cap);
            g.setColor(BRASS);
            g.fillRect(cx + 1, cy + 1, cap - 2, cap - 2);
            g.setColor(BRASS_LIGHT);
            g.fillRect(cx + 2, cy + 2, cap / 2 - 1, 2);
        }
    }

    /**
     * A sheet of paper with torn edges and specks in its weave.
     */
    public void paper(Graphics2D g, int x, int y, int width, int height, long seed, Color color, Color specks) {
        Random random = new Random(seed);
        g.setColor(color);
        g.fillPolygon(ragged(x, y, width, height, Math.max(3, Math.min(width, height) / 90), random));

        g.setColor(specks);
        int count = width * height / 2600;
        for (int i = 0; i < count; i++) {
            int size = 1 + random.nextInt(3);
            g.fillRect(x + 12 + random.nextInt(Math.max(1, width - 24)), y + 12 + random.nextInt(Math.max(1, height - 24)), size, size);
        }
        int fibres = width * height / 40000;
        for (int i = 0; i < fibres; i++) {
            int fx = x + 20 + random.nextInt(Math.max(1, width - 80));
            int fy = y + 20 + random.nextInt(Math.max(1, height - 40));
            g.fillRect(fx, fy, 14 + random.nextInt(40), 1);
        }
    }

    /**
     * A flat area with an uneven edge, as a brush or a tear leaves it.
     */
    public void patch(Graphics2D g, int x, int y, int width, int height, long seed, Color color) {
        g.setColor(color);
        g.fillPolygon(ragged(x, y, width, height, Math.max(4, Math.min(width, height) / 60), new Random(seed)));
    }

    /**
     * A line drawn by hand: never quite straight, a little thicker in the middle than at its ends.
     */
    public void line(Graphics2D g, int x, int y, int width, int thickness, long seed, Color color) {
        Random random = new Random(seed);
        int steps = Math.max(4, width / 60);
        Polygon line = new Polygon();
        for (int i = 0; i <= steps; i++) line.addPoint(x + width * i / steps, y + random.nextInt(3) - 1);
        for (int i = steps; i >= 0; i--) {
            int middle = i == 0 || i == steps ? 0 : thickness;
            line.addPoint(x + width * i / steps, y + Math.max(1, middle) + random.nextInt(2));
        }

        g.setColor(color);
        g.fillPolygon(line);
    }

    /**
     * Wooden planks across the whole of an area, with grain and a nail at each end.
     */
    public void planks(Graphics2D g, int x, int y, int width, int height, int plank, long seed) {
        Random random = new Random(seed);
        for (int top = y, row = 0; top < y + height; top += plank, row++) {
            g.setColor(row % 2 == 0 ? WOOD : WOOD_DARK);
            g.fillRect(x, top, width, plank);
            g.setColor(GRAIN);
            for (int i = 0; i < 4; i++) {
                int gy = top + 8 + random.nextInt(Math.max(1, plank - 16));
                int gx = x + random.nextInt(Math.max(1, width / 2));
                g.fillRect(gx, gy, width / 4 + random.nextInt(Math.max(1, width / 3)), 1);
            }
            g.fillRect(x, top + plank - 3, width, 3);
            nail(g, x + 14, top + plank / 2);
            nail(g, x + width - 18, top + plank / 2);
        }
    }

    /**
     * A round-headed pin, as a notice is pinned up with.
     */
    public void pin(Graphics2D g, int x, int y, int radius) {
        g.setColor(GRAIN);
        g.fillOval(x - radius + 2, y - radius + 3, radius * 2, radius * 2);
        g.setColor(BLOOD);
        g.fillOval(x - radius, y - radius, radius * 2, radius * 2);
        g.setColor(BONE);
        g.fillOval(x - radius / 2, y - radius / 2, Math.max(2, radius / 2), Math.max(2, radius / 2));
    }

    /**
     * Tally marks for [count]: strokes in fives, every fifth across the four before it.
     */
    public void tally(Graphics2D g, int count, int x, int y, int height, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(Math.max(2, height / 12f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int gap = height / 4;
        int group = gap * 4 + gap * 2;
        for (int i = 0; i < count; i++) {
            int left = x + (i / 5) * group;
            if (i % 5 == 4) g.drawLine(left - gap / 2, y + height - height / 5, left + gap * 4, y + height / 5);
            else g.drawLine(left + (i % 5) * gap, y, left + (i % 5) * gap + 2, y + height);
        }
        g.setStroke(new BasicStroke(1));
    }

    private static void bristles(Graphics2D g, int left, int right, int y, int height, int fringe, Random random) {
        int lanes = Math.max(6, Math.min(40, height / 3));
        for (int lane = 0; lane < lanes; lane++) {
            int top = y + height * lane / lanes;
            int thickness = Math.max(1, y + height * (lane + 1) / lanes - top - (random.nextInt(4) == 0 ? 1 : 0));
            boolean edge = lane < 2 || lane >= lanes - 2;
            streak(g, left, top, thickness, -reach(fringe, edge, random));
            streak(g, right, top, thickness, reach(fringe, edge, random));
        }
    }

    private static int reach(int fringe, boolean edge, Random random) {
        int roll = random.nextInt(10);
        int share = roll < 2 ? random.nextInt(3) : roll < 7 ? 3 + random.nextInt(4) : 6 + random.nextInt(5);
        return fringe * share / (edge ? 20 : 10);
    }

    private static void streak(Graphics2D g, int from, int top, int thickness, int length) {
        int body = length * 4 / 5;
        int x0 = Math.min(from, from + body);
        g.fillRect(x0, top, Math.abs(body) + 1, thickness);
        int tipStart = from + body;
        int tipEnd = from + length;
        int middle = top + thickness / 2;
        g.fillPolygon(new int[]{tipStart, tipEnd, tipStart}, new int[]{top, middle, top + thickness}, 3);
    }

    private static Polygon ragged(int x, int y, int width, int height, int roughness, Random random) {
        Polygon shape = new Polygon();
        int across = Math.max(6, width / 24);
        int down = Math.max(4, height / 24);
        for (int i = 0; i < across; i++) shape.addPoint(x + width * i / across, y + random.nextInt(roughness));
        for (int i = 0; i < down; i++) shape.addPoint(x + width - random.nextInt(roughness), y + height * i / down);
        for (int i = across; i > 0; i--) shape.addPoint(x + width * i / across, y + height - random.nextInt(roughness));
        for (int i = down; i > 0; i--) shape.addPoint(x + random.nextInt(roughness), y + height * i / down);
        return shape;
    }

    private static void nail(Graphics2D g, int x, int y) {
        g.setColor(GRAIN);
        g.fillOval(x - 4, y - 4, 8, 8);
        g.setColor(ASH);
        g.fillOval(x - 2, y - 3, 3, 3);
    }
}
