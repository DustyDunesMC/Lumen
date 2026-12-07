package net.dustydunes.lumen.view;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.input.Key;
import org.jetbrains.annotations.Nullable;

/**
 * What a fullscreen view shows, and what the seated player does with it. Pixel coordinates are canvas pixels from the
 * top-left.
 *
 * <p>Lumen calls these one at a time, holding its own lock, as it calls a wall's content: from its tick task, from the
 * seated player's tick thread as their input arrives, or from the sender's thread when a picture reaches them between
 * ticks. Every call is guarded: one that throws is logged, and never leaves the player seated.
 */
public interface ViewContent {

    /**
     * The view's picture. Asked every tick; the same canvas for the life of the view is usual. Must not be null when the
     * view opens (its size is the view's); after that, null sends nothing new, and a view not shown yet waits for its
     * first picture (three seconds at most) rather than showing a blank one.
     */
    @Nullable Canvas canvas();

    /**
     * The pointer moved to (x, y).
     */
    default void pointer(View view, int x, int y) {
    }

    default void click(View view, int x, int y, Click click) {
    }

    /**
     * The wheel turned by [notches] (positive is down).
     */
    default void scroll(View view, int x, int y, int notches) {
    }

    default void key(View view, Key key, boolean down) {
    }

    /**
     * The player typed [text] into chat while seated. It is not sent to chat.
     */
    default void chat(View view, String text) {
    }

    /**
     * The view is gone, and the player is back where they were.
     */
    default void closed(View view, CloseReason reason) {
    }
}
