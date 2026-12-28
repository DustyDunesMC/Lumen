package net.dustydunes.lumen.views;

import net.dustydunes.lumen.maps.MapWall;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a view hides from its player alone. A view's frames are shown to them only, and their client draws each map in
 * its place in the window in front of every block, so the world round the picture stays whole and no block is ever
 * touched. Entities between the camera and where the picture would hang are hidden from them (and level with it: another
 * screen's frames there would fight with it), and placed walls there take their frames off their client ({@link #hides}).
 * Not for an overlay, whose picture is no place in the world.
 *
 * <p>Hiding is the player's viewer rule ({@code Player.updateViewerRule}), set while the view is open and cleared after:
 * a host's own viewer rule for a seated player is replaced meanwhile. Entities that could push a held player (anything
 * living within two blocks: their client pushes itself away from what it overlaps) are hidden the same way. The rule itself
 * changes at the end of a tick ({@link SightRules}).
 */
final class PrivateView {

    private static final double EPS = 1e-6;

    private final MapWall wall;

    private final Pos camera;

    private final boolean hideInView;

    private final SightRules rules;

    private final Set<Entity> unseen = ConcurrentHashMap.newKeySet();

    private final Map<MapWall, Boolean> hidesWall = new IdentityHashMap<>();

    private boolean open;

    PrivateView(MapWall wall, Pos camera, boolean hideInView, SightRules rules) {
        this.wall = wall;
        this.camera = camera;
        this.hideInView = hideInView;
        this.rules = rules;
    }

    void open(Player player) {
        this.open = true;
        this.rules.change(() -> player.updateViewerRule(entity -> !this.unseen.contains(entity)));
        this.refresh(player);
    }

    /**
     * Hides what has come into the way since: an entity that walked in.
     */
    void refresh(Player player) {
        Instance instance = player.getInstance();
        if (!this.open || !this.hideInView || instance != this.wall.getInstance()) return;

        Pyramid pyramid = this.pyramid();
        if (pyramid == null) return;

        boolean changed = false;
        for (Entity entity : instance.getNearbyEntities(pyramid.middle, pyramid.reach)) {
            if (entity == player || this.unseen.contains(entity)) continue;

            Pos at = entity.getPosition();
            BoundingBox box = entity.getBoundingBox();
            if (!pyramid.reaches(at.x() + box.minX(), at.y() + box.minY(), at.z() + box.minZ(), at.x() + box.maxX(), at.y() + box.maxY(), at.z() + box.maxZ(), 0.5)) continue;

            this.unseen.add(entity);
            changed = true;
        }

        if (changed) this.rules.change(player::updateViewerRule);
    }

    /**
     * Stops [player] seeing [entity] until the view closes, like what is in the way.
     */
    void hide(Player player, Entity entity) {
        if (!this.open || entity == player || !this.unseen.add(entity)) return;

        this.rules.change(player::updateViewerRule);
    }

    /**
     * Whether placed wall [other] is in the way, like an entity {@link #refresh} hides. Neither moves, so it is worked
     * out once.
     */
    boolean hides(MapWall other) {
        if (!this.open || !this.hideInView || other.getInstance() != this.wall.getInstance()) return false;

        Boolean known = this.hidesWall.get(other);
        if (known != null) return known;

        Pyramid pyramid = this.pyramid();
        boolean hides = false;
        Direction facing = other.getFacing().toDirection();
        double deep = 1.0 / 16;
        for (int r = 0; r < other.rows && pyramid != null && !hides; r++) {
            for (int c = 0; c < other.cols && !hides; c++) {
                int[] block = other.tileBlock(c, r);
                double x0 = block[0];
                double x1 = block[0] + 1;
                double z0 = block[2];
                double z1 = block[2] + 1;
                if (facing.normalX() > 0) x1 = x0 + deep;
                else if (facing.normalX() < 0) x0 = x1 - deep;
                if (facing.normalZ() > 0) z1 = z0 + deep;
                else if (facing.normalZ() < 0) z0 = z1 - deep;
                hides = pyramid.reaches(x0, block[1], z0, x1, block[1] + 1.0, z1, 0.5);
            }
        }

        this.hidesWall.put(other, hides);
        return hides;
    }

    /**
     * Shows [player] everything this view hid again.
     */
    void close(Player player) {
        this.open = false;
        this.unseen.clear();
        this.rules.change(() -> player.updateViewerRule(null));
    }

    /**
     * The picture's outline as seen from the camera: four planes through the camera plus the picture's own plane.
     * Something can only hide part of the picture if, for each plane, some corner of it is on the inner side; each test is
     * linear, so checking the extreme corner is exact for that plane.
     */
    private record Pyramid(double depth, double a, double b, double av, double bv, Pos camera, int[] axis, int[] right, Vec middle, double reach) {

        boolean reaches(double x0, double y0, double z0, double x1, double y1, double z1, double beyond) {
            double tMin = Double.MAX_VALUE;
            double tMax = -Double.MAX_VALUE;
            double l1 = Double.MAX_VALUE;
            double l2 = -Double.MAX_VALUE;
            double m1 = Double.MAX_VALUE;
            double m2 = -Double.MAX_VALUE;
            for (double x : new double[]{x0, x1}) {
                for (double z : new double[]{z0, z1}) {
                    for (double y : new double[]{y0, y1}) {
                        double t = (x - this.camera.x()) * this.axis[0] + (z - this.camera.z()) * this.axis[1];
                        double u = (x - this.camera.x()) * this.right[0] + (z - this.camera.z()) * this.right[1];
                        double v = y - this.camera.y();
                        tMin = Math.min(tMin, t);
                        tMax = Math.max(tMax, t);
                        l1 = Math.min(l1, u - (this.a + this.b) * t);
                        l2 = Math.max(l2, u - (this.a - this.b) * t);
                        m1 = Math.min(m1, v - (this.av + this.bv) * t);
                        m2 = Math.max(m2, v - (this.av - this.bv) * t);
                    }
                }
            }
            return !(tMax <= 0 || tMin >= this.depth + beyond || l1 > -EPS || l2 < EPS || m1 > -EPS || m2 < EPS);
        }
    }

    private @Nullable Pyramid pyramid() {
        Vec center = this.wall.center();
        Direction facing = this.wall.getFacing().toDirection();
        int[] axis = {-facing.normalX(), -facing.normalZ()};
        int[] right = this.wall.right();
        double depth = (center.x() - this.camera.x()) * axis[0] + (center.z() - this.camera.z()) * axis[1];
        if (depth <= 0) return null;

        double u0 = (center.x() - this.camera.x()) * right[0] + (center.z() - this.camera.z()) * right[1];
        double v0 = center.y() - this.camera.y();
        double halfW = this.wall.cols / 2.0;
        double halfH = this.wall.rows / 2.0;
        Vec middle = center.add(this.camera.asVec()).mul(0.5);
        double reach = middle.distance(this.camera) + Math.hypot(halfW, halfH) + 2;
        return new Pyramid(depth, u0 / depth, halfW / depth, v0 / depth, halfH / depth, this.camera, axis, right, middle, reach);
    }
}
