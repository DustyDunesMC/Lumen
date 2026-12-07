package net.dustydunes.lumen.walls;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import net.dustydunes.lumen.maps.MapWall;
import net.dustydunes.lumen.send.MapSender;
import net.dustydunes.lumen.wall.Wall;
import net.dustydunes.lumen.wall.WallContent;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.BlockFace;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A wall placed through {@link Walls}: its maps and frames, its content, and what Lumen keeps from tick to tick about
 * who is near it. Changed only under Lumen's lock.
 */
@RequiredArgsConstructor
final class PlacedWall implements Wall {

    @Getter
    @Accessors(fluent = true)
    private final MapWall map;

    @Getter
    @Accessors(fluent = true)
    private final WallContent content;

    private final Walls walls;

    private volatile boolean removed;

    /**
     * Players in range this tick, refilled each tick: read it, never keep it.
     */
    final List<Player> viewers = new ArrayList<>();

    /**
     * Who {@link #inRange} was last worked out from, so a tick in which nobody comes or goes makes nothing new.
     */
    final List<Player> counted = new ArrayList<>();

    /**
     * Who is in range, by id, so a player who walks off is told to the content.
     */
    Set<UUID> inRange = new HashSet<>();

    /**
     * Last tick's assignments to the sender, reused while the viewer, canvas and encoding stay the same.
     */
    final List<MapSender.Assignment> assignments = new ArrayList<>();

    @Override
    public int cols() {
        return this.map.cols;
    }

    @Override
    public int rows() {
        return this.map.rows;
    }

    @Override
    public BlockFace facing() {
        return this.map.getFacing();
    }

    @Override
    public Instance instance() {
        return this.map.getInstance();
    }

    @Override
    public BlockVec topLeft() {
        return new BlockVec(this.map.anchorX, this.map.anchorY, this.map.anchorZ);
    }

    @Override
    public void remove() {
        this.walls.remove(this);
    }

    @Override
    public boolean removed() {
        return this.removed;
    }

    void markRemoved() {
        this.removed = true;
    }
}
