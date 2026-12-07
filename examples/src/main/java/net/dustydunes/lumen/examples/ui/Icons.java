package net.dustydunes.lumen.examples.ui;

import lombok.experimental.UtilityClass;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;

/**
 * The satchel's items, drawn in flat colour on a square of [size] whose centre is (x, y).
 */
@UtilityClass
public class Icons {

    /**
     * A stoppered bottle of tonic with a paper label.
     */
    public void tonic(Graphics2D g, int x, int y, int size) {
        int u = size / 16;
        g.setColor(new Color(0x8A4A1C));
        g.fillRoundRect(x - u * 4, y - u * 2, u * 8, u * 8, u * 2, u * 2);
        g.fillRect(x - u * 2, y - u * 5, u * 4, u * 3);
        g.setColor(new Color(0x5A3A22));
        g.fillRect(x - u * 2 - u / 2, y - u * 7, u * 5, u * 2);
        g.setColor(Ink.PAPER);
        g.fillRect(x - u * 3, y, u * 6, u * 3);
        g.setColor(Ink.BLOOD);
        g.fillRect(x - u * 2, y + u, u * 4, u);
        g.setColor(new Color(0xC07A3A));
        g.fillRect(x + u * 2, y - u, u, u * 6);
    }

    /**
     * A tin of beans, its label wrapped round it.
     */
    public void beans(Graphics2D g, int x, int y, int size) {
        int u = size / 16;
        g.setColor(new Color(0x8C8C86));
        g.fillRect(x - u * 4, y - u * 5, u * 8, u * 10);
        g.setColor(new Color(0xB5B5AE));
        g.fillRect(x - u * 4, y - u * 5, u * 8, u);
        g.fillRect(x - u * 4, y + u * 4, u * 8, u);
        g.setColor(Ink.BLOOD);
        g.fillRect(x - u * 4, y - u * 3, u * 8, u * 6);
        g.setColor(Ink.PAPER);
        g.fillOval(x - u * 2, y - u * 2, u * 4, u * 4);
        g.setColor(new Color(0x6B3A1E));
        g.fillOval(x - u, y - u, u * 2, u * 2);
    }

    /**
     * A cigar lying across, banded, its tip ash.
     */
    public void cigar(Graphics2D g, int x, int y, int size) {
        int u = size / 16;
        AffineTransform before = g.getTransform();
        g.rotate(Math.toRadians(-20), x, y);
        g.setColor(new Color(0x6A4024));
        g.fillRoundRect(x - u * 6, y - u, u * 12, u * 2 + u / 2, u * 2, u * 2);
        g.setColor(new Color(0x845030));
        g.fillRect(x - u * 5, y - u, u * 10, u / 2 + 1);
        g.setColor(Ink.BLOOD);
        g.fillRect(x - u * 3, y - u, u * 2, u * 2 + u / 2);
        g.setColor(new Color(0xC9A04A));
        g.fillRect(x - u * 3, y, u * 2, u / 2 + 1);
        g.setColor(Ink.ASH);
        g.fillRoundRect(x + u * 5, y - u, u * 2, u * 2 + u / 2, u, u);
        g.setTransform(before);
    }
}
