package net.dustydunes.lumen.wall;

import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.BlockFace;

/**
 * A wall of maps placed with {@code Lumen.placeWall}. Its frames exist only on the clients of the players near it, so
 * it touches no block and holds no entity. Gone after {@link #remove()}, or when its Lumen closes.
 */
public interface Wall {

    int cols();

    int rows();

    /**
     * Which way the pictures face.
     */
    BlockFace facing();

    Instance instance();

    /**
     * The block that holds the top-left map, as seen by somebody facing the wall.
     */
    BlockVec topLeft();

    WallContent content();

    /**
     * Takes the wall down: its frames go from every client, and its content hears that each player in range left.
     */
    void remove();

    boolean removed();
}
