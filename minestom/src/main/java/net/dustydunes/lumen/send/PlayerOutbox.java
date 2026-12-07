package net.dustydunes.lumen.send;

import lombok.Getter;
import net.dustydunes.lumen.maps.MapWall;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.common.PingPacket;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What Lumen keeps about one connection: which map each wall's frames show on its client, the map bytes written to it
 * that its client has not yet answered for, and one lock that Lumen's writes to it take.
 *
 * <p>Minestom writes a connection's packets on a thread of its own and says nothing once they are out, so how far a
 * client is behind is told by the client: after each batch of map patches comes a ping of Lumen's own, and the patches
 * count as on their way until its pong comes back. Upstream counted bytes the socket had not taken yet; this counts
 * bytes the client has not handled yet, which is one round trip longer but just as bounded, so a slow link gets fewer
 * pictures and never a growing backlog. A ping unanswered for {@link #PONG_TIMEOUT_NANOS} counts as answered: a client
 * whose pongs go missing must not stop getting pictures for good.
 *
 * <p>Writes take {@link #lock()} so that a bundle of Lumen's never has one of Lumen's own between its delimiters, which
 * would split it. Another packet of the server's landing inside is harmless: the client handles it in order with the rest.
 */
final class PlayerOutbox implements Wire.Frames {

    static final int PING_BASE = 0x4C550000;

    private static final long PONG_TIMEOUT_NANOS = 2_000_000_000L;

    @Getter
    private final Player player;

    private final Map<MapWall, int[]> pointing = new ConcurrentHashMap<>();

    private final ArrayDeque<long[]> unanswered = new ArrayDeque<>();

    private long outstanding;

    private int nextPing;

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
            if (bytes <= 0) return;

            int id = PING_BASE | (this.nextPing++ & 0xFFFF);
            this.unanswered.addLast(new long[]{id, bytes, System.nanoTime()});
            this.outstanding += bytes;
            this.player.sendPacket(new PingPacket(id));
        }
    }

    /**
     * The client answered ping [id]: everything written up to it has been handled.
     *
     * @return whether it was one of Lumen's.
     */
    boolean answered(int id) {
        if ((id & 0xFFFF0000) != PING_BASE) return false;

        synchronized (this.lock()) {
            while (!this.unanswered.isEmpty()) {
                long[] ping = this.unanswered.pollFirst();
                this.outstanding -= ping[1];
                if (ping[0] == id) break;
            }
        }
        return true;
    }

    /**
     * Map bytes written that the client has not answered for, leaving out pings it has taken too long to answer.
     */
    long outstanding() {
        long now = System.nanoTime();
        synchronized (this.lock()) {
            while (!this.unanswered.isEmpty() && now - this.unanswered.peekFirst()[2] > PONG_TIMEOUT_NANOS) {
                this.outstanding -= this.unanswered.pollFirst()[1];
            }
            return this.outstanding;
        }
    }
}
