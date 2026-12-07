package net.dustydunes.lumen.examples.views;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.examples.lobby.Lobby;
import net.dustydunes.lumen.examples.ui.Fonts;
import net.dustydunes.lumen.examples.ui.Ink;
import net.dustydunes.lumen.examples.ui.Prompts;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The minigame servers, as an overlay that every player shares: one canvas, opened by anybody in a view of their own.
 * It is drawn once for all of them, each tile is compressed once however many are sent it, each client is sent it once,
 * and a client that has it opens it again without being sent anything.
 *
 * <p>So nothing on the canvas belongs to one player. A row under somebody's pointer is not lit, or everybody would see
 * it lit; the pointer turns to a hand over it instead, which is each player's own. Only the lobby's counts change it:
 * {@link #refresh} redraws the rows whose counts moved, and only the tiles under them are sent again, to everybody who
 * has the list. Call it from one thread only; nothing else draws into the canvas.
 */
public final class ServerList implements ViewContent {

    private final Canvas canvas;

    private final Lobby lobby;

    private final List<Rectangle> rows = new ArrayList<>();

    private final Rectangle header = new Rectangle(1100, 250, 500, 50);

    private Rectangle close = new Rectangle();

    public ServerList(Canvas canvas, Lobby lobby) {
        this.canvas = canvas;
        this.lobby = lobby;
        this.canvas.dither(false);
        this.canvas.transparency(true);
        this.canvas.tint(0x70080604);
        for (int i = 0; i < lobby.games().size(); i++) this.rows.add(new Rectangle(440, 400 + i * 104, 1170, 96));
        this.canvas.draw(this.render(), 0, 0);
    }

    @Override
    public Canvas canvas() {
        return this.canvas;
    }

    /**
     * Lets the lobby's counts drift and redraws only the rows that changed, and the total.
     */
    public void refresh() {
        List<Integer> changed = this.lobby.drift();
        if (changed.isEmpty()) return;

        List<Rectangle> areas = new ArrayList<>();
        areas.add(this.header);
        for (int game : changed) areas.add(this.rows.get(game));
        this.canvas.draw(this.render(), 0, 0, areas);
    }

    @Override
    public void pointer(View view, int x, int y) {
        boolean onSomething = this.rowAt(x, y) >= 0 || this.close.contains(x, y);
        Pointer shape = onSomething ? Pointer.HAND : Pointer.ARROW;
        if (view.pointer() != shape) view.pointer(shape);
    }

    @Override
    public void click(View view, int x, int y, Click click) {
        if (this.close.contains(x, y)) {
            view.close();
            return;
        }

        int row = this.rowAt(x, y);
        if (row < 0) return;

        String name = this.lobby.games().get(row).name();
        if (this.lobby.status(row) == Lobby.Status.FULL) {
            view.player().sendMessage(Component.text(name + " is full. Try again in a moment.", NamedTextColor.RED));
            return;
        }

        view.player().sendMessage(Component.text("Sending you to " + name + "… (the demo has no other servers to send you to)", NamedTextColor.GOLD));
        view.close();
    }

    private int rowAt(int x, int y) {
        for (int i = 0; i < this.rows.size(); i++) if (this.rows.get(i).contains(x, y)) return i;
        return -1;
    }

    private BufferedImage render() {
        BufferedImage image = new BufferedImage(this.canvas.width(), this.canvas.height(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = Ink.begin(image);
        Ink.panel(g, 360, 140, 1330, 880, 17, new Color(0x080706), new Color(0x1A1715));

        g.setFont(Fonts.condensed(104));
        g.setColor(Ink.BONE);
        g.drawString("SERVERS", 440, 280);
        Ink.stroke(g, 438, 302, 220, 14, 19, Ink.BLOOD);
        g.setFont(Fonts.condensed(34));
        g.setColor(Ink.ASH);
        String online = this.lobby.online() + " PLAYERS ONLINE";
        g.drawString(online, 1600 - g.getFontMetrics().stringWidth(online), 280);
        g.fillRect(440, 330, 1170, 2);

        g.setFont(Fonts.condensed(26));
        g.drawString("GAME", 470, 380);
        g.drawString("PLAYERS", 1080, 380);
        g.drawString("STATUS", 1440, 380);

        for (int i = 0; i < this.rows.size(); i++) this.row(g, i);

        g.setColor(Ink.ASH);
        g.fillRect(440, 930, 1170, 2);
        Prompts.row(g, 440, 990, 34, Ink.BONE, Ink.NIGHT, Ink.BONE, "CLICK", "Join");
        int width = Prompts.width(g, 34, "SHIFT", "Close");
        this.close = Prompts.prompt(g, "SHIFT", "Close", 1610 - width, 990, 34, Ink.ASH, Ink.NIGHT, Ink.ASH);
        g.dispose();
        return image;
    }

    private void row(Graphics2D g, int i) {
        Rectangle at = this.rows.get(i);
        Lobby.Game game = this.lobby.games().get(i);
        int players = this.lobby.players(i);
        Lobby.Status status = this.lobby.status(i);

        g.setColor(new Color(0x080706));
        g.fillRect(at.x, at.y, at.width, at.height);
        if (i > 0) {
            g.setColor(new Color(0x2A2622));
            g.fillRect(at.x, at.y - 4, at.width, 2);
        }

        g.setFont(Fonts.display(46));
        g.setColor(status == Lobby.Status.FULL ? Ink.ASH : Ink.BONE);
        g.drawString(game.name().toUpperCase(), at.x + 30, at.y + 52);
        g.setFont(Fonts.label(24));
        g.setColor(Ink.ASH);
        g.drawString(game.mode(), at.x + 32, at.y + 84);

        g.setFont(Fonts.condensed(40));
        g.setColor(Ink.BONE);
        g.drawString(players + " / " + game.max(), at.x + 640, at.y + 50);
        this.bar(g, at.x + 640, at.y + 66, 300, players, game.max());

        int tagX = at.x + 1000;
        switch (status) {
            case FULL -> {
                Ink.stroke(g, tagX - 14, at.y + 22, 170, 50, 40 + i, Ink.BLOOD);
                this.tag(g, "FULL", tagX + 20, at.y + 60, Ink.BONE);
            }
            case STARTING -> this.tag(g, "STARTING", tagX, at.y + 60, Ink.BRASS_LIGHT);
            case OPEN -> this.tag(g, "OPEN", tagX, at.y + 60, Ink.BONE);
        }
    }

    private void bar(Graphics2D g, int x, int y, int width, int players, int max) {
        int gap = 4;
        int slots = Math.min(max, 20);
        int slot = (width - gap * (slots - 1)) / slots;
        int filled = (int) Math.round((double) players * slots / max);
        for (int s = 0; s < slots; s++) {
            g.setColor(s < filled ? Ink.BONE : new Color(0x2A2622));
            g.fillRect(x + s * (slot + gap), y, slot, 10);
        }
    }

    private void tag(Graphics2D g, String text, int x, int baseline, Color color) {
        g.setFont(Fonts.condensed(38));
        g.setColor(color);
        g.drawString(text, x, baseline);
    }
}
