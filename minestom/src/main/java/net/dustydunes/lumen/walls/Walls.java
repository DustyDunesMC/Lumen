package net.dustydunes.lumen.walls;

import lombok.extern.slf4j.Slf4j;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.maps.MapPool;
import net.dustydunes.lumen.maps.MapWall;
import net.dustydunes.lumen.send.MapSender;
import net.dustydunes.lumen.send.MinestomWire;
import net.dustydunes.lumen.send.Wire;
import net.dustydunes.lumen.wall.Wall;
import net.dustydunes.lumen.wall.WallContent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.utils.block.BlockIterator;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Placed walls, and what players do to them: who is in range of each, when each player's client gets a wall's frames
 * and loses them, the pixel each player's crosshair is on (so a page can show hover states), clicks and the scroll
 * wheel.
 *
 * <p>Everything here runs under Lumen's lock, from Lumen's tick task (at the end of each server tick, once every
 * instance has ticked and while none is, so players' positions and blocks can be read, as this tick's packets left them) or from a player's tick thread as their input
 * arrives. One lock for all of it is upstream's answer to Folia, which ran players on several threads too: Lumen's own
 * work per tick is small, so the threads seldom wait on each other.
 *
 * <p>A wall's frames reach a player once its picture has ({@link MapSender#delivered}), on the same connection after the
 * maps, so a frame never shows the map item. They go again {@link #KEEP_BEYOND} blocks past the view-distance, so walking
 * to and fro across the edge does not take them off and bring them back each time.
 *
 * <p>Clicks come in several shapes and are taken as one each. A left click is the arm's swing; a right click that the
 * client takes as done (on a frame, or the block behind) swings the arm after it, and that swing is not a left click as
 * well. Attacking a frame and the swing arrive together. Holding the use button repeats it every 4 ticks, and one press
 * can arrive both as a click on a frame and on the block behind.
 *
 * <p>Whether the crosshair is hidden by a block is read with {@link BlockIterator}, block by block, and any solid block
 * hides the picture. Upstream traced against blocks' collision shapes, so a slab or a fence in the way hid a picture there
 * only where its shape was.
 */
@Slf4j
public final class Walls {

    static final double KEEP_BEYOND = 8;

    private final ReentrantLock lock;

    private final MinestomWire wire;

    private final MapSender sender;

    private final double viewDistance;

    private final double reach;

    private final Predicate<Player> receives;

    private final Predicate<Player> seated;

    private final BiPredicate<Player, MapWall> hidden;

    private final MapPool pool;

    private final List<PlacedWall> walls = new ArrayList<>();

    private final Map<UUID, Look> looks = new HashMap<>();

    private final Map<UUID, Long> lastSwing = new HashMap<>();

    private final Map<UUID, Long> lastUse = new HashMap<>();

    private int nextMapId;

    private long tick;

    private record Look(PlacedWall wall, int x, int y) {}

    /**
     * @param firstMapId the first map id walls take, counting up.
     * @param receives   whether a player may be sent walls at all: they have the pack, and the host lets them see them.
     * @param seated     whether a player sits at a view, and so aims at no wall.
     * @param hidden     whether a player's open view hides a wall, which then takes its frames off their client.
     */
    public Walls(ReentrantLock lock, MinestomWire wire, MapSender sender, int firstMapId, double viewDistance, double reach, Predicate<Player> receives,
                 Predicate<Player> seated, BiPredicate<Player, MapWall> hidden) {
        this.lock = lock;
        this.wire = wire;
        this.sender = sender;
        this.nextMapId = firstMapId;
        this.pool = new MapPool(firstMapId);
        this.viewDistance = viewDistance;
        this.reach = reach;
        this.receives = receives;
        this.seated = seated;
        this.hidden = hidden;
    }

    /**
     * Places a wall whose top-left map is in block [topLeft]. Any thread.
     */
    public Wall place(Instance instance, Point topLeft, BlockFace facing, int cols, int rows, WallContent content) {
        this.lock.lock();
        try {
            MapWall map = new MapWall(instance, topLeft.blockX(), topLeft.blockY(), topLeft.blockZ(), facing, cols, rows, this.nextMapId);
            this.nextMapId += cols * rows;
            map.giveIds();
            this.pool.add(map);

            PlacedWall wall = new PlacedWall(map, content, this);
            this.walls.add(wall);
            return wall;
        } finally {
            this.lock.unlock();
        }
    }

    void remove(PlacedWall wall) {
        this.lock.lock();
        try {
            if (wall.removed()) return;

            wall.markRemoved();
            this.walls.remove(wall);
            this.pool.remove(wall.map());
            wall.map().disappearForAll().forEach((player, gone) -> this.wire.send(player, List.of(gone), false));

            for (UUID id : wall.inRange) {
                Player player = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(id);
                if (player != null) this.left(wall, player);
            }
            this.looks.values().removeIf(look -> look.wall() == wall);
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * Takes every wall down.
     */
    public void removeAll() {
        this.lock.lock();
        try {
            for (PlacedWall wall : List.copyOf(this.walls)) this.remove(wall);
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * One tick: who is in range of each wall, where each player's crosshair is, whose frames come and go, and what each
     * viewer is sent, added to [out]. Lumen's tick task, under the lock. Crosshairs come before what is sent: a content
     * that shows a player another canvas when they look at it (a hover) is sent it this tick, not the next.
     */
    public void tick(Collection<Player> online, List<MapSender.Assignment> out) {
        this.tick++;
        for (PlacedWall wall : this.walls) wall.viewers.clear();
        for (Player player : online) {
            for (PlacedWall wall : this.walls) if (this.inRange(player, wall.map())) wall.viewers.add(player);
        }

        boolean aiming = !this.walls.isEmpty() || !this.looks.isEmpty();
        if (aiming) for (Player player : online) this.look(player);

        for (PlacedWall wall : List.copyOf(this.walls)) {
            this.dropFrames(wall);
            this.countViewers(wall);
            if (!wall.removed()) this.assign(wall, out);
        }
    }

    private void dropFrames(PlacedWall wall) {
        List<Player> shown = wall.map().shown();
        for (int i = shown.size() - 1; i >= 0; i--) {
            Player player = shown.get(i);
            if (player.isOnline() && this.inRange(player, wall.map()) && !this.hidden.test(player, wall.map())) continue;

            ServerPacket gone = wall.map().disappearFor(player);
            if (gone != null && player.isOnline()) this.wire.send(player, List.of(gone), false);
        }
    }

    private void countViewers(PlacedWall wall) {
        if (wall.viewers.equals(wall.counted)) return;

        wall.counted.clear();
        wall.counted.addAll(wall.viewers);
        Set<UUID> now = new HashSet<>();
        for (Player player : wall.viewers) now.add(player.getUuid());

        Set<UUID> before = wall.inRange;
        wall.inRange = now;
        for (UUID id : before) {
            if (now.contains(id)) continue;

            Player player = MinecraftServer.getConnectionManager().getOnlinePlayerByUuid(id);
            if (player != null) this.left(wall, player);
        }
    }

    /**
     * What each of [wall]'s viewers is sent, reusing last tick's assignments while the viewer, canvas and encoding are
     * the same, so a quiet tick makes none. Frames come to a viewer once the picture has reached them.
     */
    private void assign(PlacedWall wall, List<MapSender.Assignment> out) {
        List<MapSender.Assignment> last = wall.assignments;
        int kept = 0;
        for (Player viewer : wall.viewers) {
            if (!this.receives.test(viewer)) continue;

            Canvas canvas = this.canvasFor(wall, viewer);
            if (canvas == null) continue;

            MapSender.Assignment assignment = kept < last.size() ? last.get(kept) : null;
            if (assignment == null || !assignment.player().equals(viewer.getUuid()) || assignment.canvas() != canvas) {
                assignment = new MapSender.Assignment(viewer.getUuid(), wall.map(), canvas, Canvas.Encoding.HI);
                if (kept < last.size()) last.set(kept, assignment);
                else last.add(assignment);
            }
            kept++;
            out.add(assignment);

            if (!wall.map().shownTo(viewer) && !this.hidden.test(viewer, wall.map()) && this.sender.delivered(assignment)) this.showFrames(wall, viewer);
        }

        while (last.size() > kept) last.removeLast();
    }

    private void showFrames(PlacedWall wall, Player viewer) {
        Wire.Frames frames = this.wire.frames(viewer.getUuid());
        int[] pointing = frames == null ? null : frames.pointing(wall.map());
        this.wire.send(viewer, wall.map().appearFor(viewer, pointing), true);
    }

    private @Nullable Canvas canvasFor(PlacedWall wall, Player viewer) {
        try {
            return wall.content().canvas(viewer);
        } catch (RuntimeException | LinkageError e) {
            this.failed("asked for its canvas", e);
            return null;
        }
    }

    private boolean inRange(Player player, MapWall map) {
        if (player.getInstance() != map.getInstance()) return false;

        Pos at = player.getPosition();
        double distance = map.distanceSquared(at.x(), at.y(), at.z());
        if (distance <= this.viewDistance * this.viewDistance) return true;

        double keep = this.viewDistance + KEEP_BEYOND;
        return distance <= keep * keep && map.shownTo(player);
    }

    private boolean nearAny(Player player) {
        Pos at = player.getPosition();
        for (PlacedWall wall : this.walls) {
            if (wall.map().getInstance() != player.getInstance()) continue;

            double around = this.reach + wall.map().radius() + 2;
            if (wall.map().distanceSquared(at.x(), at.y(), at.z()) <= around * around) return true;
        }
        return false;
    }

    private void look(Player player) {
        Look now = !this.seated.test(player) && this.nearAny(player) ? this.aim(player) : null;
        Look before = now == null ? this.looks.remove(player.getUuid()) : this.looks.put(player.getUuid(), now);

        if (before != null && (now == null || before.wall() != now.wall())) this.call("on a look away", () -> before.wall().content().lookAway(player));
        if (now != null && !now.equals(before)) this.call("on a look", () -> now.wall().content().look(player, now.x(), now.y()));
    }

    private @Nullable Look aim(Player player) {
        Pos position = player.getPosition();
        Vec eye = position.asVec().add(0, player.getEyeHeight(), 0);
        Vec direction = position.direction();

        Look best = null;
        double bestDistance = Double.MAX_VALUE;
        for (PlacedWall wall : this.walls) {
            if (wall.map().getInstance() != player.getInstance()) continue;

            double[] hit = wall.map().pixelAlong(eye, direction, this.reach);
            if (hit == null || hit[2] >= bestDistance) continue;

            best = new Look(wall, (int) hit[0], (int) hit[1]);
            bestDistance = hit[2];
        }

        if (best == null || this.blocked(player.getInstance(), eye, direction, bestDistance - 0.07)) return null;
        return best;
    }

    private boolean blocked(@Nullable Instance instance, Vec eye, Vec direction, double distance) {
        if (instance == null || distance <= 0) return false;

        BlockIterator blocks = new BlockIterator(eye, direction, 0, distance);
        while (blocks.hasNext()) {
            Point block = blocks.next();
            if (!instance.isChunkLoaded(block)) return false;
            if (instance.getBlock(block).solid()) return true;
        }
        return false;
    }

    /**
     * Whether [player]'s crosshair is on a wall now: a block they break or use there is the wall's, not theirs.
     */
    public boolean aiming(Player player) {
        this.lock.lock();
        try {
            return this.looks.containsKey(player.getUuid());
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * [player] swung their main arm: a left click, unless it came with a right click or another swing.
     */
    public void swung(Player player) {
        this.lock.lock();
        try {
            Look look = this.looks.get(player.getUuid());
            if (look == null) return;

            Long used = this.lastUse.get(player.getUuid());
            if (used != null && this.tick - used <= 1) return;

            Long last = this.lastSwing.put(player.getUuid(), this.tick);
            if (last != null && this.tick - last < 2) return;

            this.call("on a click", () -> look.wall().content().click(player, look.x(), look.y(), Click.LEFT));
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * [player] used their main hand on the frame with entity id [entityId], which only their client has.
     */
    public void usedFrame(Player player, int entityId) {
        this.lock.lock();
        try {
            Look look = this.looks.get(player.getUuid());
            if (look != null && look.wall().map().tileOfEntity(entityId) >= 0) this.rightClick(player, look);
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * [player] used their main hand on a block or in the air.
     *
     * @return whether it was on a wall, which takes it.
     */
    public boolean used(Player player) {
        this.lock.lock();
        try {
            Look look = this.looks.get(player.getUuid());
            if (look == null) return false;

            this.rightClick(player, look);
            return true;
        } finally {
            this.lock.unlock();
        }
    }

    private void rightClick(Player player, Look look) {
        Long last = this.lastUse.put(player.getUuid(), this.tick);
        if (last != null && this.tick - last <= 5) return;

        this.call("on a click", () -> look.wall().content().click(player, look.x(), look.y(), Click.RIGHT));
    }

    /**
     * [player] moved their hotbar selection by [delta] slots. The wheel moves one slot at a time; a bigger jump is a
     * number key, which does not scroll.
     *
     * @return whether the wall took it, which keeps their selection where it was.
     */
    public boolean scrolled(Player player, int delta) {
        if (Math.abs(delta) != 1) return false;

        this.lock.lock();
        try {
            Look look = this.looks.get(player.getUuid());
            if (look == null) return false;

            boolean[] taken = new boolean[1];
            this.call("on a scroll", () -> taken[0] = look.wall().content().scroll(player, look.x(), look.y(), delta));
            return taken[0];
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * [player]'s client dropped every entity it had (it joined another instance or respawned): the frames come again
     * once they are in range.
     */
    public void dropped(Player player) {
        this.lock.lock();
        try {
            for (PlacedWall wall : this.walls) wall.map().forget(player);
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * [player] left the server.
     */
    public void quit(Player player) {
        this.lock.lock();
        try {
            UUID id = player.getUuid();
            this.looks.remove(id);
            this.lastSwing.remove(id);
            this.lastUse.remove(id);
            for (PlacedWall wall : List.copyOf(this.walls)) {
                wall.map().forget(player);
                wall.viewers.remove(player);
                wall.counted.remove(player);
                if (wall.inRange.remove(id)) this.left(wall, player);
            }
        } finally {
            this.lock.unlock();
        }
    }

    private void left(PlacedWall wall, Player player) {
        this.call("when a player left", () -> wall.content().left(player));
    }

    private void call(String when, Runnable callback) {
        try {
            callback.run();
        } catch (RuntimeException | LinkageError e) {
            this.failed(when, e);
        }
    }

    private void failed(String when, Throwable e) {
        log.warn("A wall's content failed {}", when, e);
    }
}
