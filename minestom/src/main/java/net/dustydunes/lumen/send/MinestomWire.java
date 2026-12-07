package net.dustydunes.lumen.send;

import net.dustydunes.lumen.maps.FramePackets;
import net.dustydunes.lumen.maps.MapWall;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.CachedPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.BundlePacket;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The {@link Wire} to Minestom players. Each connection's state is a {@link PlayerOutbox}, made for a player object the
 * first time Lumen writes to it, so a player who comes back on a new connection starts afresh, as their client does.
 *
 * <p>A patch more than one player is sent ({@link Wire.MapPatch#shared()}) is made once as a {@link CachedPacket}, which
 * Minestom encodes and compresses once and writes to every connection that takes it. Upstream did that by hand
 * (SharedCompression), behind checks that no other plugin's handler rewrote packets; Minestom has no such handlers. The
 * cached patches are kept by their tile, weakly: a tile is never changed once published, and one nobody shows any more
 * is never asked for again.
 *
 * <p>Writes come from the sender's thread and Lumen's tick, and Minestom takes a packet from any thread. A write is
 * reported done as soon as it is queued, which is when the client is sure to get it before anything written after it
 * (frames after their maps). How far behind the client is, which upstream read from the socket, is the outbox's count of
 * unanswered map bytes ({@link #full}).
 */
public final class MinestomWire implements Wire {

    private final Map<UUID, PlayerOutbox> outboxes = new ConcurrentHashMap<>();

    private final Map<byte[], Map<Cached, CachedPacket>> shared = Collections.synchronizedMap(new WeakHashMap<>());

    private final long window;

    private final ThreadLocal<Player> bundling = new ThreadLocal<>();

    private volatile Runnable room = () -> {};

    /**
     * @param window the map bytes a player's client may have unanswered before more are written.
     */
    public MinestomWire(long window) {
        this.window = window;
    }

    /**
     * [room] runs whenever a client answers for map bytes, so the sender can write more.
     */
    public void onRoom(Runnable room) {
        this.room = room;
    }

    @Override
    public Object patch(int mapId, int x, int y, int w, int h, byte[] colors) {
        return FramePackets.patch(mapId, x, y, w, h, colors);
    }

    @Override
    public Object patch(UUID player, int mapId, int x, int y, int w, int h, byte[] tile, boolean others) {
        if (!others) return Wire.super.patch(player, mapId, x, y, w, h, tile, false);

        Map<Cached, CachedPacket> byRectangle = this.shared.computeIfAbsent(tile, k -> new ConcurrentHashMap<>());
        Cached key = new Cached(mapId, x, y, w, h);
        return byRectangle.computeIfAbsent(key, k -> new CachedPacket(FramePackets.patch(mapId, x, y, w, h, Wire.rectangle(tile, x, y, w, h))));
    }

    @Override
    public @Nullable Object repoint(MapWall wall, int tile, int mapId) {
        int entity = wall.entityId(tile);
        return entity < 0 ? null : FramePackets.shows(entity, mapId);
    }

    @Override
    public @Nullable Frames frames(UUID player) {
        Player online = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(player);
        return online == null ? null : this.outbox(online);
    }

    @Override
    public boolean full(UUID player) {
        PlayerOutbox outbox = this.outboxes.get(player);
        return outbox != null && outbox.outstanding() >= this.window;
    }

    @Override
    public boolean write(UUID player, List<Object> packets, boolean together, Consumer<Boolean> done) {
        Player online = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(player);
        if (online == null) return false;

        List<SendablePacket> sendable = new ArrayList<>(packets.size());
        long bytes = 0;
        for (Object packet : packets) {
            SendablePacket p = (SendablePacket) packet;
            sendable.add(p);
            bytes += mapBytes(p);
        }

        this.outbox(online).write(together ? FramePackets.bundled(sendable) : sendable, bytes);
        done.accept(true);
        return true;
    }

    /**
     * Writes [packets] to [player] in order, through the same lock as the sender's writes: the frames of walls. Inside
     * {@link #bundled} for the same player they join that bundle, whatever [together] says.
     */
    public void send(Player player, List<? extends SendablePacket> packets, boolean together) {
        if (packets.isEmpty()) return;

        boolean nested = this.bundling.get() == player;
        this.outbox(player).write(together && !nested ? FramePackets.bundled(packets) : packets, 0);
    }

    /**
     * Runs [work] with everything it sends [player] in one bundle, which the client applies whole between two frames:
     * Minestom's own packets from a game mode, an attribute, an ability or a teleport changed in [work] as much as Lumen's.
     * A view changes several of those at once to hold a player, and their client works out the width of its view from
     * them: applied a frame apart, the view zoomed in and out as it opened. Holds the player's write lock meanwhile, so
     * the sender's bundles cannot start inside this one; [work] must not wait for the sender.
     */
    public void bundled(Player player, Runnable work) {
        if (this.bundling.get() == player) {
            work.run();
            return;
        }

        PlayerOutbox outbox = this.outbox(player);
        synchronized (outbox.lock()) {
            this.bundling.set(player);
            player.sendPacket(new BundlePacket());
            try {
                work.run();
            } finally {
                player.sendPacket(new BundlePacket());
                this.bundling.remove();
            }
        }
    }

    /**
     * Runs [then] once [player]'s client has handled everything Lumen wrote to it so far, on their tick thread as their
     * pong arrives. Never, if they leave or the pong goes missing: whoever waits gives up in time of their own.
     */
    public void afterCaughtUp(Player player, Runnable then) {
        this.outbox(player).afterCaughtUp(then);
    }

    /**
     * Whether [player]'s pongs are not reaching Lumen, so waiting for one is waiting for nothing.
     */
    public boolean pongsLost(Player player) {
        PlayerOutbox outbox = this.outboxes.get(player.getUuid());
        return outbox != null && outbox.getPlayer() == player && outbox.pongsLost();
    }

    /**
     * [player] answered ping [id]. Whether it was one of Lumen's, which nothing else needs to see.
     */
    public boolean answered(Player player, int id) {
        PlayerOutbox outbox = this.outboxes.get(player.getUuid());
        if (outbox == null || outbox.getPlayer() != player || !outbox.answered(id)) return false;

        this.room.run();
        return true;
    }

    /**
     * [player] left: what their client held went with them.
     */
    public void left(Player player) {
        this.outboxes.computeIfPresent(player.getUuid(), (id, outbox) -> outbox.getPlayer() == player ? null : outbox);
    }

    private PlayerOutbox outbox(Player player) {
        return this.outboxes.compute(player.getUuid(), (id, outbox) -> outbox != null && outbox.getPlayer() == player ? outbox : new PlayerOutbox(player));
    }

    private static long mapBytes(SendablePacket packet) {
        ServerPacket p = packet instanceof CachedPacket cached ? cached.packet(net.minestom.server.network.ConnectionState.PLAY) : (ServerPacket) packet;
        if (!(p instanceof MapDataPacket map) || map.colorContent() == null) return 0;

        return map.colorContent().data().length;
    }

    private record Cached(int mapId, int x, int y, int w, int h) {}
}
