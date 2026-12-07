package net.dustydunes.lumen.maps;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.utils.Direction;

/**
 * Where a view's frames all lie: in the camera's block, on its floor ([face] up) when the camera is in the block's lower
 * half and on its ceiling (down) otherwise.
 *
 * <p>The client culls an entity whose box, grown by half a block ({@code EntityRenderer.shouldRender}), is outside the
 * view frustum. A frame holding a map is a block square and a 16th deep, so grown it reaches from half a block below its
 * block's floor to 9/16 above it (or the same from the ceiling down), and the camera is always inside it: inside the box,
 * no turn of the camera can cull it. On the floor whatever the camera's height, an overlay (the player's own eye, 0.65 up
 * its block when standing) lost every map, so its panel, tint and kept world, in a band of looking up round 36° (with a
 * 70° FOV, the bottom of the view just above the frames), and F5's view from the front lost it looking down as much.
 */
public record FrameStack(int x, int y, int z, Direction face) {

    public static FrameStack at(Pos camera) {
        double floor = Math.floor(camera.y());
        Direction face = camera.y() - floor < 0.5 ? Direction.UP : Direction.DOWN;
        return new FrameStack(camera.blockX(), (int) floor, camera.blockZ(), face);
    }
}
