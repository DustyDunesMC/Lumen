package net.dustydunes.lumen.wall;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.input.Click;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * What a wall shows, and what happens when somebody looks at it, clicks it or scrolls it. Pixel coordinates are canvas
 * pixels from the top-left.
 *
 * <p>Lumen calls these one at a time for all of its walls, holding its own lock: from its tick task, at the start of
 * each server tick, or from the tick thread of the player who clicked or scrolled. A content may change its canvas from
 * here, but must not wait for another entity's acquirable, which another thread may hold while it waits for Lumen.
 * Every call is guarded: one that throws is logged and costs no other wall or player its turn.
 */
public interface WallContent {

    /**
     * The canvas [viewer] sees: the same one for everybody, or each their own. Asked every tick for every player in
     * range, so it must be cheap. Null shows them nothing new.
     */
    @Nullable Canvas canvas(Player viewer);

    /**
     * [viewer]'s crosshair is over pixel (x, y). Called whenever that pixel changes.
     */
    default void look(Player viewer, int x, int y) {
    }

    /**
     * [viewer]'s crosshair has left the wall, or they went out of reach.
     */
    default void lookAway(Player viewer) {
    }

    /**
     * [viewer] clicked at (x, y).
     */
    default void click(Player viewer, int x, int y, Click click) {
    }

    /**
     * [viewer] turned the scroll wheel by [notches] (positive is down) while looking at (x, y).
     *
     * @return true to take the scroll, which leaves their hotbar selection where it was.
     */
    default boolean scroll(Player viewer, int x, int y, int notches) {
        return false;
    }

    /**
     * [viewer] is out of range: forget anything kept for them.
     */
    default void left(Player viewer) {
    }
}
