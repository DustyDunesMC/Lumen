package net.dustydunes.lumen.examples.walls;

import net.dustydunes.lumen.Lumen;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.examples.ui.Fonts;
import net.dustydunes.lumen.examples.ui.Ink;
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
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A camp's notice board, on a 4 × 3 wall: planks with three notes pinned to them. One keeps a tally of the notices
 * pinned (click it to add one), one opens the journal fullscreen and one the satchel as an overlay. Everybody sees the
 * same canvas, so whoever's crosshair is on a note lifts it for all.
 *
 * <p>Each player keeps their own journal and satchel for as long as they are online. Opened again, a menu shows the same
 * canvas, whose maps their client still holds, so Lumen sends none of it again and the menu opens at once, where it was
 * left. A new canvas would be drawn and all 144 of its maps sent every time.
 */
public final class CampBoard implements WallContent {

    private static final List<Note> NOTES = List.of(
            new Note("NOTICES", "pin one up", -2.5),
            new Note("JOURNAL", "read it", 1.5),
            new Note("SATCHEL", "look inside", -1)
    );

    private final Lumen lumen;

    private final Canvas canvas;

    private final List<Rectangle> notes;

    private final Map<Player, JournalView> journals = new WeakHashMap<>();

    private final Map<Player, SatchelMenu> satchels = new WeakHashMap<>();

    private int hovered = -1;

    private int notices;

    public CampBoard(Lumen lumen, Canvas canvas) {
        this.lumen = lumen;
        this.canvas = canvas;
        this.canvas.dither(false);
        this.notes = List.of(new Rectangle(26, 118, 144, 196), new Rectangle(184, 118, 144, 196), new Rectangle(342, 118, 144, 196));
        this.draw();
    }

    @Override
    public Canvas canvas(Player viewer) {
        return this.canvas;
    }

    @Override
    public void look(Player viewer, int x, int y) {
        this.hover(this.noteAt(x, y));
    }

    @Override
    public void lookAway(Player viewer) {
        this.hover(-1);
    }

    @Override
    public void click(Player viewer, int x, int y, Click click) {
        switch (this.noteAt(x, y)) {
            case 0 -> {
                this.notices++;
                this.draw();
            }
            case 1 -> this.open(viewer, this.journals.computeIfAbsent(viewer, player -> new JournalView(this.lumen.canvas(16, 9))), ViewOptions.DEFAULT);
            case 2 -> this.open(viewer, this.satchels.computeIfAbsent(viewer, player -> new SatchelMenu(this.lumen.canvas(16, 9))), new ViewOptions(0, true, true));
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

    private int noteAt(int x, int y) {
        for (int i = 0; i < this.notes.size(); i++) if (this.notes.get(i).contains(x, y)) return i;
        return -1;
    }

    private void hover(int note) {
        if (this.hovered == note) return;

        this.hovered = note;
        this.draw();
    }

    private void draw() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = Ink.begin(image);
        Ink.planks(g, 0, 0, image.getWidth(), image.getHeight(), 64, 3);

        Ink.stroke(g, 16, 22, 330, 70, 9, Ink.NIGHT);
        g.setFont(Fonts.condensed(52));
        g.setColor(Ink.BONE);
        g.drawString("CAMP NOTICES", 36, 78);

        for (int i = 0; i < this.notes.size(); i++) this.note(g, i);

        g.setFont(Fonts.condensed(18));
        g.setColor(Ink.PAPER_SHADE);
        g.drawString("AIM AT A NOTE AND CLICK", 28, 360);
        g.dispose();

        this.canvas.draw(image, 0, 0);
    }

    private void note(Graphics2D g, int i) {
        Note note = NOTES.get(i);
        Rectangle at = this.notes.get(i);
        boolean lifted = i == this.hovered;
        int lift = lifted ? 6 : 0;
        int cx = at.x + at.width / 2;

        AffineTransform before = g.getTransform();
        g.rotate(Math.toRadians(note.tilt()), cx, at.y + at.height / 2.0);
        Ink.patch(g, at.x + 5 + lift, at.y + 7 + lift, at.width, at.height, 100 + i, Ink.GRAIN);
        Ink.paper(g, at.x, at.y - lift, at.width, at.height, 200 + i, lifted ? Ink.BONE : Ink.PAPER, Ink.PAPER_SHADE);

        int top = at.y - lift;
        g.setFont(Fonts.display(30));
        g.setColor(Ink.INK);
        g.drawString(note.title(), cx - g.getFontMetrics().stringWidth(note.title()) / 2, top + 58);
        Ink.line(g, at.x + 18, top + 70, at.width - 36, 2, 300 + i, Ink.INK);
        if (lifted) Ink.stroke(g, at.x + 14, top + 152, at.width - 28, 12, 400 + i, Ink.BLOOD);

        if (i == 0) this.tallyOn(g, at, top);
        else this.scribble(g, at, top, i);

        g.setFont(Fonts.hand(17));
        g.setColor(Ink.FADED);
        g.drawString(note.hint(), cx - g.getFontMetrics().stringWidth(note.hint()) / 2, top + 184);
        g.setTransform(before);

        Ink.pin(g, cx, top + 16, 7);
    }

    private void tallyOn(Graphics2D g, Rectangle at, int top) {
        if (this.notices == 0) {
            g.setFont(Fonts.hand(18));
            g.setColor(Ink.FADED);
            g.drawString("none yet", at.x + 40, top + 112);
            return;
        }

        Ink.tally(g, Math.min(this.notices, 15), at.x + 18, top + 88, 30, Ink.INK);
        if (this.notices > 15) {
            g.setFont(Fonts.condensed(22));
            g.setColor(Ink.BLOOD);
            g.drawString(this.notices + " IN ALL", at.x + 18, top + 146);
        }
    }

    private void scribble(Graphics2D g, Rectangle at, int top, int seed) {
        for (int line = 0; line < 3; line++) {
            int width = at.width - 40 - (line == 2 ? 40 : 0);
            Ink.line(g, at.x + 20, top + 92 + line * 18, width, 1, 500 + seed * 10 + line, Ink.FADED);
        }
    }

    private record Note(String title, String hint, double tilt) {
    }
}
