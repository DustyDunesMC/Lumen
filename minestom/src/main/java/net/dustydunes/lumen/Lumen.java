package net.dustydunes.lumen;

import lombok.extern.slf4j.Slf4j;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.cpu.Cpu;
import net.dustydunes.lumen.delivery.PackDelivery;
import net.dustydunes.lumen.delivery.PackServerOptions;
import net.dustydunes.lumen.encoding.Palette;
import net.dustydunes.lumen.listeners.ConnectionListener;
import net.dustydunes.lumen.listeners.WallInputListener;
import net.dustydunes.lumen.maps.MapColors;
import net.dustydunes.lumen.pack.PackBuilder;
import net.dustydunes.lumen.pack.ResourcePack;
import net.dustydunes.lumen.send.MapSender;
import net.dustydunes.lumen.send.MinestomWire;
import net.dustydunes.lumen.wall.Wall;
import net.dustydunes.lumen.wall.WallContent;
import net.dustydunes.lumen.walls.Walls;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.timer.Task;
import net.minestom.server.timer.TaskSchedule;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;

/**
 * Lumen: full-colour pictures on walls of maps in a Minestom server, for vanilla clients with Lumen's resource pack. A
 * host draws into a {@link Canvas} and places it on a {@link Wall}; Lumen sends each player in range only the parts of
 * each map that changed, within a byte budget, and reports where their crosshair is and what they click.
 *
 * <pre>{@code
 * Lumen lumen = Lumen.builder().build();
 * Canvas canvas = lumen.canvas(4, 3);
 * canvas.draw(image, 0, 0);
 * Wall wall = lumen.placeWall(instance, new BlockVec(0, 70, 0), BlockFace.SOUTH, 4, 3, viewer -> canvas);
 * }</pre>
 *
 * <p>Each Lumen is an instance of its own with its own event node, map ids, walls and pack, so a server may hold
 * several. They share one pool of threads for drawing and encoding ({@link Cpu}). Lumen's own work runs in a task at the
 * start of each server tick and on the threads of players as their input arrives, one at a time under one lock; every
 * method here may be called from any thread.
 */
@Slf4j
public final class Lumen implements AutoCloseable {

    /**
     * Map ids from the map id base that fullscreen views take; walls count up after them.
     */
    static final int VIEW_ID_SPAN = 1024;

    private final ReentrantLock lock = new ReentrantLock();

    private final Palette palette;

    private final MinestomWire wire;

    private final MapSender sender;

    private final Walls walls;

    private final PackDelivery pack;

    private final Predicate<Player> canSee;

    private final EventNode<Event> node = EventNode.all("lumen");

    private final EventNode<Event> parent;

    private final Task tick;

    private final List<MapSender.Assignment> assigning = new ArrayList<>();

    private List<MapSender.Assignment> assigned = List.of();

    private Lumen(Builder builder) {
        Cpu.configure(builder.cpuThreads);
        this.palette = MapColors.palette(builder.dither);
        this.canSee = builder.canSee;
        this.parent = builder.parent != null ? builder.parent : MinecraftServer.getGlobalEventHandler();

        PackBuilder packBuilder = new PackBuilder(this.palette);
        builder.sounds.forEach(packBuilder::sound);
        builder.cursors.forEach(packBuilder::cursor);
        this.pack = new PackDelivery(packBuilder.build(), builder.packServer, builder.packRequired, builder.packPrompt);

        long window = Math.max(800_000L, builder.bytesPerSecondPerPlayer / 10L);
        this.wire = new MinestomWire(window);
        this.sender = new MapSender(this.wire, builder.bytesPerSecondPerPlayer);
        this.wire.onRoom(this.sender::wake);

        int firstWallMap = builder.mapIdBase + VIEW_ID_SPAN;
        this.walls = new Walls(this.lock, this.wire, this.sender, firstWallMap, builder.viewDistance, builder.reach, this::receives);

        new WallInputListener(this.walls).register(this.node);
        new ConnectionListener(this.wire, this.sender, this.walls, this.pack).register(this.node);
        this.parent.addChild(this.node);

        this.sender.start();
        this.tick = MinecraftServer.getSchedulerManager().buildTask(this::tick).repeat(TaskSchedule.tick(1)).schedule();

        String version = Lumen.class.getPackage().getImplementationVersion();
        log.info("Lumen {} started. Based on MC GUI by resourcepack.ai (https://mcgui.dev)", version == null ? "dev" : version);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * A new canvas [cols] × [rows] maps big, 128 pixels a map. Draw into it from any one thread at a time; only the maps
     * a drawing changed are sent again.
     */
    public Canvas canvas(int cols, int rows) {
        return new Canvas(this.palette, cols, rows, this.sender::wake);
    }

    /**
     * Places a wall of [cols] × [rows] maps whose top-left map hangs in block [topLeft], facing [facing] (north, south,
     * east or west). Its frames exist only on the clients of players near it, so no block is touched.
     *
     * @throws IllegalArgumentException if [facing] is up or down.
     */
    public Wall placeWall(Instance instance, Point topLeft, BlockFace facing, int cols, int rows, WallContent content) {
        return this.walls.place(instance, topLeft, facing, cols, rows, content);
    }

    /**
     * The resource pack walls and views need: its zip and SHA-1, to serve elsewhere or merge into a pack of the host's.
     */
    public ResourcePack pack() {
        return this.pack.getPack();
    }

    /**
     * Sends [player] the pack, beside any other pack they have. Nothing when Lumen serves no pack and has no link.
     */
    public void sendPack(Player player) {
        this.pack.send(player);
    }

    /**
     * Whether [player]'s client has the pack loaded. Walls draw only for players who have.
     */
    public boolean hasPack(Player player) {
        return this.pack.has(player);
    }

    /**
     * Map bytes sent to players since Lumen started.
     */
    public long bytesSent() {
        return this.sender.bytesSent();
    }

    private boolean receives(Player player) {
        return this.pack.has(player) && this.canSee.test(player);
    }

    private void tick() {
        this.lock.lock();
        try {
            this.assigning.clear();
            this.walls.tick(MinecraftServer.getConnectionManager().getOnlinePlayers(), this.assigning);
            if (this.assigning.equals(this.assigned)) return;

            this.assigned = List.copyOf(this.assigning);
            this.sender.update(this.assigned);
        } catch (RuntimeException e) {
            log.error("Lumen's tick failed", e);
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * Takes every wall down, stops sending pictures and serving the pack, and leaves the event node.
     */
    @Override
    public void close() {
        this.tick.cancel();
        this.parent.removeChild(this.node);
        this.walls.removeAll();
        this.sender.close();
        this.pack.close();
    }

    /**
     * How a Lumen is made. Every option has upstream MC GUI's default.
     */
    public static final class Builder {

        private EventNode<Event> parent;

        private boolean dither = true;

        private int mapIdBase = 2_000_000_000;

        private double viewDistance = 48;

        private double reach = 8;

        private int bytesPerSecondPerPlayer = 8_000_000;

        private int cpuThreads;

        private Predicate<Player> canSee = player -> true;

        private PackServerOptions packServer = PackServerOptions.defaults();

        private boolean packRequired;

        private Component packPrompt = Component.text("This server's screens need a small resource pack for full colour.");

        private final Map<String, byte[]> sounds = new LinkedHashMap<>();

        private final Map<String, BufferedImage> cursors = new LinkedHashMap<>();

        private Builder() {
        }

        /**
         * The event node Lumen's own node goes under. The global event handler by default.
         */
        public Builder eventNode(EventNode<Event> parent) {
            this.parent = parent;
            return this;
        }

        /**
         * Whether canvases dither by default, so a gradient does not band. On by default.
         */
        public Builder dither(boolean dither) {
            this.dither = dither;
            return this;
        }

        /**
         * The first map id Lumen uses. Views take the next 1024 and walls count up from there. Pick ids no map of the
         * host's uses: 2,000,000,000 by default.
         */
        public Builder mapIdBase(int mapIdBase) {
            this.mapIdBase = mapIdBase;
            return this;
        }

        /**
         * How far from a wall's centre, in blocks, a player is sent its pictures and frames. 48 by default.
         */
        public Builder viewDistance(double viewDistance) {
            this.viewDistance = viewDistance;
            return this;
        }

        /**
         * How far away, in blocks, a player's crosshair reaches a wall. 8 by default.
         */
        public Builder reach(double reach) {
            this.reach = reach;
            return this;
        }

        /**
         * The most map bytes a player is sent a second. 8,000,000 by default.
         */
        public Builder bytesPerSecondPerPlayer(int bytesPerSecondPerPlayer) {
            this.bytesPerSecondPerPlayer = bytesPerSecondPerPlayer;
            return this;
        }

        /**
         * The most threads that draw and encode pictures at once, for every Lumen on the server; 0 for the cores less
         * one, the default.
         */
        public Builder cpuThreads(int cpuThreads) {
            this.cpuThreads = cpuThreads;
            return this;
        }

        /**
         * Whether a player can see walls at all, beyond having the pack: false for a client that cannot draw them, such
         * as a Bedrock player through a translating proxy. Everybody by default.
         */
        public Builder canSee(Predicate<Player> canSee) {
            this.canSee = canSee;
            return this;
        }

        /**
         * How Lumen serves its pack. Served from port 25602 by default.
         */
        public Builder packServer(PackServerOptions packServer) {
            this.packServer = packServer;
            return this;
        }

        /**
         * Whether a player who declines the pack is disconnected. Off by default.
         */
        public Builder packRequired(boolean packRequired) {
            this.packRequired = packRequired;
            return this;
        }

        /**
         * What the client shows when it asks a player to accept the pack.
         */
        public Builder packPrompt(Component packPrompt) {
            this.packPrompt = packPrompt;
            return this;
        }

        /**
         * A sound for the pack, played as {@code lumen:<name>}.
         *
         * @param ogg an Ogg Vorbis file.
         */
        public Builder sound(String name, byte[] ogg) {
            this.sounds.put(name, ogg);
            return this;
        }

        /**
         * A cursor for the pack, which a page asks for with {@code cursor: url(<name>.png)}.
         */
        public Builder cursor(String name, BufferedImage image) {
            this.cursors.put(name, image);
            return this;
        }

        /**
         * Builds the pack, starts serving it if asked, and starts Lumen: its node joins the parent node and its tick
         * task starts. Needs Minestom's server to be initialised.
         */
        public Lumen build() {
            return new Lumen(this);
        }
    }
}
