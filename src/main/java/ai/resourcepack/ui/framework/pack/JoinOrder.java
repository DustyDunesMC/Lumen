package ai.resourcepack.ui.framework.pack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Whether a join should hold our pack back a moment, because another plugin on
 * this server sends a pack of its own as players join.
 *
 * <p>Two plugins that each send a pack at join cost a player two or three
 * loading screens: ours, theirs, and ours again to get back on top (theirs may
 * have taken ours off, or replaced a file of ours). Sent after theirs, ours is
 * one loading screen. Nothing says in advance that another plugin will send
 * one, so this is learned: the first time a pack that is not ours reaches a
 * player after ours had gone, {@link #sawLate} remembers it, in a file, and
 * every join after that waits ({@link #waits}). A server where it stops
 * happening (the other plugin was removed, or its pack was merged into ours)
 * forgets it again after {@link #MISSES} joins in a row waited for nothing.
 *
 * <p>The same rule RP Engine and Dialog Engine keep. The caller owns the wait
 * itself, how long it is and what ends it; this only keeps the answer. Safe
 * from any thread.
 */
public final class JoinOrder {
    /** Joins in a row that waited and saw no other pack, after which joins stop waiting. */
    public static final int MISSES = 8;

    private final Path file;
    private boolean waits;
    private int misses;

    /** [file] is where the answer is kept between restarts, in the plugin's own folder; null keeps it in memory. */
    public JoinOrder(Path file) {
        this.file = file;
        this.waits = file != null && Files.isRegularFile(file);
    }

    /** Whether a join should wait for another plugin's pack before ours is sent. */
    public synchronized boolean waits() {
        return waits;
    }

    /**
     * Another plugin's pack reached a player after ours had been sent.
     * True the first time, for a line in the console.
     */
    public synchronized boolean sawLate() {
        misses = 0;
        if (waits) return false;
        waits = true;
        if (file != null) {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, "Another plugin sends players a resource pack as they join, so this one waits a moment "
                        + "for it and sends its own after, for one loading screen. Delete this file to stop waiting.\n",
                        StandardCharsets.UTF_8);
            } catch (IOException | RuntimeException e) {
                // Remembered until the restart, then learned again from the next join.
            }
        }
        return true;
    }

    /**
     * A join's wait is over: [arrived] if another plugin's pack came while it
     * waited. True when that was the last of {@link #MISSES} waits for nothing,
     * and joins no longer wait.
     */
    public synchronized boolean waited(boolean arrived) {
        if (!waits) return false;
        if (arrived) {
            misses = 0;
            return false;
        }
        if (++misses < MISSES) return false;
        waits = false;
        misses = 0;
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException | RuntimeException e) {
                // Read again at the next start, and forgotten again eight joins later.
            }
        }
        return true;
    }
}
