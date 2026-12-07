package net.dustydunes.lumen.views;

import lombok.experimental.UtilityClass;
import net.dustydunes.lumen.maps.MapWall;
import net.dustydunes.lumen.pack.Shaders;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where a view puts a player: their eye on a flagged spot where they can be held still, and the wall a fullscreen view's
 * picture belongs to. The shaders know a seated camera only by its position, so the eye has to be exactly there, and the
 * client must have no reason to move it.
 */
@UtilityClass
class Seats {

    private static final double MAX_LIFT = 1.5;

    /**
     * A standing player's eye height, as their client works it out: 1.62F times their scale, in float
     * ({@code Avatar.STANDING_DIMENSIONS}, {@code EntityDimensions.scale}). Their camera is that far above their feet
     * once it has settled ({@code Camera.tick} and {@code alignWithEntity}), so feet this far below the flagged spot put
     * the camera on it, to a rounding error far inside the shader's tolerance.
     */
    double standingEyeHeight(Player player) {
        return 1.62f * scaleOf(player);
    }

    /**
     * The player's scale as their client reads it, a float.
     */
    float scaleOf(Player player) {
        return (float) player.getAttribute(Attribute.SCALE).getValue();
    }

    /**
     * Where a fullscreen view puts [player]'s eye, or null if there is nowhere to hold them: the middle of a block, 3/128
     * off it along [facing]'s axis, so the shader sees the camera as flagged. The block their eye is in, or the nearest
     * one above or below within 1.5 blocks where (1) that block is air, so a look in any direction hits the click target
     * round the eye before any block, the client draws no in-wall overlay or fluid fog, and every face is at least 0.27
     * away; (2) their whole standing box is clear of every collision, or their client would crouch them (which moves the
     * eye) or push them out sideways ({@code Player.updatePlayerPose}, {@code LocalPlayer.moveTowardsClosestSpace}); and
     * (3) no lava touches it. Water may: a flying player is not pushed by it.
     */
    @Nullable Pos clientEye(Player player, BlockFace facing) {
        Instance instance = player.getInstance();
        if (instance == null) return null;

        Pos feet = player.getPosition();
        double eyeY = feet.y() + player.getEyeHeight();
        int blockX = feet.blockX();
        int blockZ = feet.blockZ();
        int from = (int) Math.floor(eyeY);
        Direction normal = facing.toDirection();
        double x = blockX + 0.5 + (normal.normalX() != 0 ? Shaders.FLAG_PHASE : 0);
        double z = blockZ + 0.5 + (normal.normalX() != 0 ? 0 : Shaders.FLAG_PHASE);

        List<Integer> rows = new ArrayList<>();
        for (int y = from - 2; y <= from + 2; y++) if (Math.abs(y + 0.5 - eyeY) <= MAX_LIFT) rows.add(y);
        rows.sort(Comparator.comparingDouble(y -> Math.abs(y + 0.5 - eyeY)));

        for (int y : rows) {
            double eye = y + 0.5;
            if (!instance.getBlock(blockX, y, blockZ).air()) continue;
            if (blocked(instance, player, x, eye - standingEyeHeight(player), z)) continue;

            return new Pos(x, eye, z);
        }
        return null;
    }

    /**
     * Where an overlay puts [player]'s eye: their own, standing, with each coordinate moved to a block fraction of
     * k/16 + 3/128 (at most 1/32 of a block), the flag the shaders know an overlay's camera by. Of the eight such spots
     * round it, the nearest where their standing box is clear of every collision and of lava, as for
     * {@link #clientEye}. Null if none is (squeezed into a gap).
     */
    @Nullable Pos overlayEye(Player player) {
        Instance instance = player.getInstance();
        if (instance == null) return null;

        Pos feet = player.getPosition();
        double eyeHeight = standingEyeHeight(player);
        Pos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (double x : flagged(feet.x())) {
            for (double y : flagged(feet.y() + eyeHeight)) {
                for (double z : flagged(feet.z())) {
                    double distance = square(x - feet.x()) + square(y - eyeHeight - feet.y()) + square(z - feet.z());
                    if (distance >= bestDistance || blocked(instance, player, x, y - eyeHeight, z)) continue;

                    best = new Pos(x, y, z, feet.yaw(), feet.pitch());
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /**
     * A wall in front of [player] at eye level, far enough away to fill their view from about their own block column, its
     * maps from [firstMap]. Its frames can be inside the ground: they are drawn in front of it. Null if it would be outside
     * the instance or in an unloaded chunk.
     */
    @Nullable MapWall inFront(Player player, int cols, int rows, double fov, int firstMap) {
        Instance instance = player.getInstance();
        if (instance == null) return null;

        BlockFace toward = BlockFace.fromYaw(player.getPosition().yaw());
        BlockFace facing = toward.getOppositeFace();
        Direction ahead = toward.toDirection();
        Direction normal = facing.toDirection();

        int minY = instance.getCachedDimensionType().minY();
        int maxY = minY + instance.getCachedDimensionType().height();
        int eyeY = (int) Math.floor(player.getPosition().y() + player.getEyeHeight());
        int top = Math.min(maxY - 1, Math.max(minY + rows - 1, eyeY + rows / 2));
        int distance = (int) Math.ceil(MapWall.viewDistance(cols, rows, fov)) + 1;
        int centreX = player.getPosition().blockX() + ahead.normalX() * distance;
        int centreZ = player.getPosition().blockZ() + ahead.normalZ() * distance;
        int half = (cols - 1) / 2;

        MapWall wall = new MapWall(instance, centreX - normal.normalZ() * half, top, centreZ + normal.normalX() * half, facing, cols, rows, firstMap);
        return wall.placeable() ? wall : null;
    }

    /**
     * The two flagged values (k/16 + 3/128) either side of [v], the nearer first.
     */
    double[] flagged(double v) {
        double below = Math.floor((v - Shaders.FLAG_PHASE) / Shaders.FLAG_STEP) * Shaders.FLAG_STEP + Shaders.FLAG_PHASE;
        double above = below + Shaders.FLAG_STEP;
        return v - below <= above - v ? new double[]{below, above} : new double[]{above, below};
    }

    /**
     * Whether a standing box of [player]'s size with its feet at (x, feetY, z) would collide with a block, touch lava, or
     * leave the instance. The box is the client's ({@code EntityDimensions.makeBoundingBox}), less the 1e-7 it allows
     * when it tests a pose.
     */
    private boolean blocked(Instance instance, Player player, double x, double feetY, double z) {
        float scale = scaleOf(player);
        double width = 0.6f * scale - 2e-7;
        double height = 1.8f * scale - 2e-7;
        int minY = instance.getCachedDimensionType().minY();
        int maxY = minY + instance.getCachedDimensionType().height();
        if (feetY < minY || feetY + height > maxY) return true;

        BoundingBox box = new BoundingBox(width, height, width);
        Vec bottom = new Vec(x, feetY + 1e-7, z);
        for (int bx = (int) Math.floor(x - width / 2); bx <= (int) Math.floor(x + width / 2); bx++) {
            for (int by = (int) Math.floor(feetY); by <= (int) Math.floor(feetY + height); by++) {
                for (int bz = (int) Math.floor(z - width / 2); bz <= (int) Math.floor(z + width / 2); bz++) {
                    if (!instance.isChunkLoaded(bx >> 4, bz >> 4)) return true;

                    Block block = instance.getBlock(bx, by, bz);
                    if (block.compare(Block.LAVA)) return true;
                    if (block.collisionShape().intersectBox(bottom.sub(bx, by, bz), box)) return true;
                }
            }
        }
        return false;
    }

    private static double square(double v) {
        return v * v;
    }
}
