package net.dustydunes.lumen.views;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * What views change about who sees whom, kept until the end of a server tick.
 *
 * <p>Minestom holds an entity's own lock while it applies a new viewer rule to everything near it, and takes the lock of
 * each of those on the way. Anywhere else it takes such two locks in the order of their entity ids. So a rule changed while
 * another thread shows or hides one of them can leave the two waiting for each other for good, and the server with them:
 * a view shown from the sender's thread did that while a player joined. At the end of a tick no other thread shows or
 * hides entities. A change made during a tick still counts in that same tick, one made between ticks at most one later.
 */
final class SightRules {

    private final Queue<Runnable> changes = new ConcurrentLinkedQueue<>();

    /**
     * Keeps [change] for the end of the tick. Changes run in the order they came. From any thread.
     */
    void change(Runnable change) {
        this.changes.add(change);
    }

    /**
     * Runs every change kept so far. Only at the end of a server tick, or once the server has stopped ticking.
     */
    void apply() {
        for (Runnable change = this.changes.poll(); change != null; change = this.changes.poll()) change.run();
    }
}
