package net.dustydunes.lumen.maps;

import lombok.Getter;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A wall of invisible glow item frames, each holding a map id Lumen owns. (anchorX, anchorY, anchorZ) is the block
 * holding the top-left frame as seen by somebody facing the wall, and the pictures face [facing]. Map ids Lumen owns
 * have no saved data, so the game never sends anything for them: every pixel a client sees comes from the sender.
 *
 * <p>The frames exist on clients only, never as server entities. A placed wall's frames reach the clients of the
 * players near it once its picture has ({@link #appearFor}), and each frame's entity id comes from Minestom's own
 * counter, so no real entity ever takes it. As server entities they would be checked against every nearby player
 * every tick and reach clients further out than pictures are sent, where they showed the filled map item.
 *
 * <p>Which players have the frames is kept here and changed only by whoever holds Lumen's lock; the entity ids and
 * which tiles are sent are read by the sender's thread too, and are replaced whole, never changed in place.
 */
public final class MapWall {

    @Getter
    private final @Nullable Instance instance;

    public final int anchorX;

    public final int anchorY;

    public final int anchorZ;

    @Getter
    private final BlockFace facing;

    public final int cols;

    public final int rows;

    public final int firstMapId;

    private final int rightX;

    private final int rightZ;

    private final double centreX;

    private final double centreY;

    private final double centreZ;

    private final int[] ownMaps;

    private volatile int[] entityIds = new int[0];

    private volatile Map<Integer, Integer> tileOf = Map.of();

    private volatile boolean @Nullable [] sent;

    private volatile int sendsVersion;

    volatile @Nullable MapPool pool;

    private final List<Player> shown = new ArrayList<>();

    private final Set<Player> shownSet = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * @param instance where the wall hangs; null only in tests that never show its frames.
     * @param facing   north, south, east or west: which way the pictures face.
     * @throws IllegalArgumentException if [facing] is up or down.
     */
    public MapWall(@Nullable Instance instance, int anchorX, int anchorY, int anchorZ, BlockFace facing, int cols, int rows, int firstMapId) {
        Direction direction = facing.toDirection();
        if (!direction.horizontal()) throw new IllegalArgumentException("A wall faces north, south, east or west");

        this.instance = instance;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.facing = facing;
        this.cols = cols;
        this.rows = rows;
        this.firstMapId = firstMapId;
        this.rightX = direction.normalZ();
        this.rightZ = -direction.normalX();

        double lateral = this.rightX + this.rightZ > 0 ? cols / 2.0 : 1 - cols / 2.0;
        double surface = direction.normalX() + direction.normalZ() > 0 ? 1.0 / 16 : 1 - 1.0 / 16;
        this.centreX = direction.normalX() != 0 ? anchorX + surface : anchorX + lateral;
        this.centreY = anchorY + 1 - rows / 2.0;
        this.centreZ = direction.normalX() != 0 ? anchorZ + lateral : anchorZ + surface;

        this.ownMaps = new int[cols * rows];
        for (int t = 0; t < this.ownMaps.length; t++) this.ownMaps[t] = this.mapId(t);
    }

    public int tiles() {
        return this.cols * this.rows;
    }

    public int mapId(int tile) {
        return this.firstMapId + tile;
    }

    /**
     * Each tile's own map id, in tile order: one array for the wall's life, which nobody may change.
     */
    public int[] ownMaps() {
        return this.ownMaps;
    }

    /**
     * The pool this wall's frames share maps in, or null if they show its own maps alone.
     */
    public @Nullable MapPool pool() {
        return this.pool;
    }

    /**
     * The entity id of the frame showing [tile], or -1 while the frames have no ids.
     */
    public int entityId(int tile) {
        int[] ids = this.entityIds;
        return tile < ids.length ? ids[tile] : -1;
    }

    /**
     * Which tile the frame with entity id [entityId] shows, or -1 if it is not one of this wall's.
     */
    public int tileOfEntity(int entityId) {
        Integer tile = this.tileOf.get(entityId);
        return tile == null ? -1 : tile;
    }

    /**
     * Gives the frames entity ids of their own, from Minestom's counter.
     */
    public void giveIds() {
        int[] ids = new int[this.tiles()];
        Map<Integer, Integer> tiles = new HashMap<>();
        for (int t = 0; t < ids.length; t++) {
            ids[t] = Entity.generateId();
            tiles.put(ids[t], t);
        }

        this.tileOf = Map.copyOf(tiles);
        this.entityIds = ids;
    }

    /**
     * The block that holds the frame of the tile at column [c] and row [r].
     */
    public int[] tileBlock(int c, int r) {
        return new int[]{this.anchorX + this.rightX * c, this.anchorY - r, this.anchorZ + this.rightZ * c};
    }

    /**
     * The square of the distance from (x, y, z) to the picture's centre, on its surface: what every player's range and
     * aim test, every tick.
     */
    public double distanceSquared(double x, double y, double z) {
        double dx = x - this.centreX;
        double dy = y - this.centreY;
        double dz = z - this.centreZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * How far the picture's corners are from its centre, in blocks.
     */
    public double radius() {
        return Math.hypot(this.cols, this.rows) / 2;
    }

    /**
     * Where a ray from [eye] along [dir] meets the picture, as {surface pixel x, surface pixel y, distance}, or null if
     * it misses, comes from behind, or meets it further than [maxDistance] blocks away. Surface pixels are 128 to a
     * block, from the top-left.
     */
    public double @Nullable [] pixelAlong(Vec eye, Vec dir, double maxDistance) {
        Direction normal = this.facing.toDirection();
        double denominator = dir.x() * normal.normalX() + dir.z() * normal.normalZ();
        if (denominator >= -1e-6) return null;

        double t = ((this.centreX - eye.x()) * normal.normalX() + (this.centreZ - eye.z()) * normal.normalZ()) / denominator;
        if (t < 0 || t > maxDistance) return null;

        double hitX = eye.x() + dir.x() * t;
        double hitY = eye.y() + dir.y() * t;
        double hitZ = eye.z() + dir.z() * t;
        double lateral = (hitX - this.centreX) * this.rightX + (hitZ - this.centreZ) * this.rightZ;
        double px = (lateral + this.cols / 2.0) * 128;
        double py = (this.centreY + this.rows / 2.0 - hitY) * 128;
        if (px < 0 || py < 0 || px >= this.cols * 128 || py >= this.rows * 128) return null;

        return new double[]{px, py, t};
    }

    /**
     * Sends only the tiles [tiles] says, and frames only those (an overlay's panel: nothing is drawn where the rest
     * would be). Never fewer than before: a tile once sent keeps being sent.
     */
    public void sendOnly(boolean[] tiles) {
        boolean[] was = this.sent;
        boolean[] now = tiles.clone();
        if (was != null) for (int t = 0; t < now.length; t++) now[t] |= was[t];
        if (was != null && java.util.Arrays.equals(was, now)) return;

        this.sent = now;
        this.sendsVersion++;
    }

    /**
     * Bumped each time {@link #sendOnly} grows what is sent.
     */
    public int sendsVersion() {
        return this.sendsVersion;
    }

    /**
     * Whether tile [t] is sent at all (see {@link #sendOnly}).
     */
    public boolean sends(int t) {
        boolean[] tiles = this.sent;
        return tiles == null || (t < tiles.length && tiles[t]);
    }

    /**
     * Whether [player]'s client has this wall's frames.
     */
    public boolean shownTo(Player player) {
        return this.shownSet.contains(player);
    }

    /**
     * The players whose clients have this wall's frames: read it, never keep it.
     */
    public List<Player> shown() {
        return this.shown;
    }

    /**
     * The packets that bring this wall's frames to [player]'s client, and the player counted as having them; empty if
     * they have them already. Each frame shows the map [pointing] gives its tile (where the sender has pointed it at
     * another map that holds its tile on that client), or its own when [pointing] is null. Its maps must have reached
     * the player first, or a frame shows the map item.
     */
    public List<ServerPacket> appearFor(Player player, int @Nullable [] pointing) {
        if (!this.shownSet.add(player)) return List.of();
        this.shown.add(player);

        int[] ids = this.entityIds;
        Direction direction = this.facing.toDirection();
        List<ServerPacket> out = new ArrayList<>(ids.length * 2);
        for (int t = 0; t < ids.length; t++) {
            int[] block = this.tileBlock(t % this.cols, t / this.cols);
            int map = pointing != null && pointing.length == ids.length ? pointing[t] : this.mapId(t);
            out.addAll(FramePackets.appear(ids[t], block[0], block[1], block[2], direction, map));
        }
        return out;
    }

    /**
     * The packet that takes this wall's frames off [player]'s client, and the player counted as not having them; null
     * if they did not have them.
     */
    public @Nullable ServerPacket disappearFor(Player player) {
        if (!this.shownSet.remove(player)) return null;

        this.shown.remove(player);
        return FramePackets.remove(this.entityIds);
    }

    /**
     * [player]'s client no longer has this wall's frames: they left, or their client dropped its entities.
     */
    public void forget(Player player) {
        if (this.shownSet.remove(player)) this.shown.remove(player);
    }

    /**
     * Every player who has the frames, and the packet that takes them off: the wall is going.
     */
    public Map<Player, ServerPacket> disappearForAll() {
        ServerPacket gone = FramePackets.remove(this.entityIds);
        Map<Player, ServerPacket> out = new IdentityHashMap<>();
        for (Player player : this.shown) out.put(player, gone);

        this.shown.clear();
        this.shownSet.clear();
        return out;
    }
}
