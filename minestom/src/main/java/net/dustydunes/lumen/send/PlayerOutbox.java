package net.dustydunes.lumen.send;

import lombok.Getter;
import net.dustydunes.lumen.maps.MapWall;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What Lumen keeps about one connection: which map each wall's frames show on its client, Lumen's pings it has not
 * answered yet, and one lock that Lumen's writes to it take.
 *
 * <p>Minestom writes a connection's packets on a thread of its own and says nothing once they are out, so how far a
 * client is behind is told by the client: after each batch of map patches comes a ping of Lumen's own, and the patches
 * count as on their way until its pong comes back. Upstream counted bytes the socket had not taken yet; this counts
 * bytes the client has not handled yet, which is one round trip longer but just as bounded, so a slow link gets fewer
 * pictures and never a growing backlog. A ping unanswered for {@link #PONG_TIMEOUT_NANOS} no longer counts its bytes: a
 * client whose pongs go missing must not stop getting pictures for good.
 *
 * <p>A client answers a ping only after every packet sent before it, so a ping also says when the client has handled
 * something ({@link #afterCaughtUp}): a view's turn, an overlay's take. Pongs come back in the order the pings went, so
 * one answer answers every ping before it too.
 *
 * <p>Writes take {@link #lock()} so that a bundle of Lumen's never has one of Lumen's own between its delimiters, which
 * would split it. Another packet of the server's landing inside is harmless: the client handles it in order with the rest.
 */
final class PlayerOutbox implements Wire.Frames {

    static final int PING_BASE = 0x4C550000;

    private static final long PONG_TIMEOUT_NANOS = 2_000_000_000L;

    private static final long LOST_NANOS = 1_000_000_000L;

    @Getter
    private final Player player;

    private final Map<MapWall, int[]> pointing = new ConcurrentHashMap<>();

    private final ArrayDeque<Ping> unanswered = new ArrayDeque<>();

    private long outstanding;

    private int nextPing;

    private long lastAnswered = Long.MIN_VALUE;

    private record Ping(int id, long bytes, long sentAt, @Nullable Runnable then) {}

    PlayerOutbox(Player player) {
        this.player = player;
    }

    @Override
    public int[] pointing(MapWall wall) {
        return this.pointing.get(wall);
    }

    @Override
    public void point(MapWall wall, int[] pointing) {
        this.pointing.put(wall, pointing);
    }

    /**
     * The lock every write of Lumen's to this connection holds.
     */
    Object lock() {
        return this;
    }

    /**
     * Writes [packets] and then, when [bytes] map bytes are among them, a ping that answers for them.
     */
    void write(Collection<? extends SendablePacket> packets, long bytes) {
        synchronized (this.lock()) {
            this.player.sendPackets(packets);
            if (bytes > 0) this.ping(bytes, null);
        }
    }

    /**
     * Runs [then] once the client has handled everything written to it so far, on the thread that hears its pong (the
     * player's tick thread). Never, if the player leaves or the pong goes missing.
     */
    void afterCaughtUp(Runnable then) {
        synchronized (this.lock()) {
            this.ping(0, then);
        }
    }

    private void ping(long bytes, @Nullable Runnable then) {
        int id = PING_BASE | (this.nextPing++ & 0xFFFF);
        this.unanswered.addLast(new Ping(id, bytes, System.nanoTime(), then));
        this.outstanding += bytes;
        this.player.sendPacket(new PingPacket(id));
    }

    /**
     * The client answered ping [id]: everything written up to it has been handled, and what waited for that runs.
     *
     * @return whether it was one of Lumen's.
     */
    boolean answered(int id) {
        if ((id & 0xFFFF0000) != PING_BASE) return false;

        List<Runnable> run = new ArrayList<>();
        synchronized (this.lock()) {
            this.lastAnswered = System.nanoTime();
            while (!this.unanswered.isEmpty()) {
                Ping ping = this.unanswered.pollFirst();
                this.outstanding -= ping.bytes();
                if (ping.then() != null) run.add(ping.then());
                if (ping.id() == id) break;
            }
        }

        run.forEach(Runnable::run);
        return true;
    }

    /**
     * Map bytes written that the client has not answered for, leaving out pings it has taken too long to answer.
     */
    long outstanding() {
        long now = System.nanoTime();
        synchronized (this.lock()) {
            for (Ping ping : this.unanswered) {
                if (now - ping.sentAt() <= PONG_TIMEOUT_NANOS) break;
                if (ping.bytes() == 0) continue;

                this.outstanding -= ping.bytes();
                this.unanswered.remove(ping);
                break;
            }
            return this.outstanding;
        }
    }

    /**
     * Whether this client's pongs are not reaching Lumen: a ping has waited over a second with nothing answered since it
     * went. Something between (a proxy) keeps them back, and whatever waits for one should not wait again.
     */
    boolean pongsLost() {
        long now = System.nanoTime();
        synchronized (this.lock()) {
            Ping oldest = this.unanswered.peekFirst();
            return oldest != null && now - oldest.sentAt() > LOST_NANOS && this.lastAnswered - oldest.sentAt() < 0;
        }
    }
}
