package net.dustydunes.lumen;

import lombok.extern.slf4j.Slf4j;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.cpu.Cpu;
import net.dustydunes.lumen.delivery.PackDelivery;
import net.dustydunes.lumen.delivery.PackServerOptions;
import net.dustydunes.lumen.encoding.Palette;
import net.dustydunes.lumen.listeners.ConnectionListener;
import net.dustydunes.lumen.listeners.ViewInputListener;
import net.dustydunes.lumen.listeners.WallInputListener;
import net.dustydunes.lumen.maps.MapColors;
import net.dustydunes.lumen.pack.PackBuilder;
import net.dustydunes.lumen.pack.ResourcePack;
import net.dustydunes.lumen.send.MapSender;
import net.dustydunes.lumen.send.MinestomWire;
import net.dustydunes.lumen.view.CloseReason;
import net.dustydunes.lumen.view.PlayerSettings;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;
import net.dustydunes.lumen.view.ViewOptions;
import net.dustydunes.lumen.views.Views;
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
import net.minestom.server.timer.ExecutionType;
import net.minestom.server.timer.TaskSchedule;
import org.jetbrains.annotations.Nullable;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Predicate;

/**
 * Lumen: full-colour pictures in a Minestom server, for vanilla clients with Lumen's resource pack, on walls of maps and
 * in fullscreen views. A host draws into a {@link Canvas} and places it on a {@link Wall} or opens it as a {@link View};
 * Lumen sends each player only the parts of each map that changed, within a byte budget, and reports where their
 * crosshair or pointer is and what they click.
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

    private final ReentrantLock lock = new ReentrantLock();

    private final Palette palette;

    private final MinestomWire wire;

    private final MapSender sender;

    private final Walls walls;

    private final Views views;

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

        this.views = new Views(this.lock, this.wire, this.sender, this.palette, builder.mapIdBase, builder.pointerSpeed, builder.hoverLayers, builder.shadersNotice);
        int firstWallMap = builder.mapIdBase + Views.VIEW_ID_SPAN;
        this.walls = new Walls(this.lock, this.wire, this.sender, firstWallMap, builder.viewDistance, builder.reach, this::receives, this.views::seated, this.views::hides);

        new ViewInputListener(this.lock, this.views).register(this.node);
        new WallInputListener(this.walls).register(this.node);
        new ConnectionListener(this.wire, this.sender, this.walls, this.pack).register(this.node);
        this.parent.addChild(this.node);

        this.sender.start();
        this.tick = MinecraftServer.getSchedulerManager().buildTask(this::tick).repeat(TaskSchedule.tick(1)).executionType(ExecutionType.TICK_END).schedule();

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
     * Opens a fullscreen view of [content] for [player], closing the one they had: they are held still where they stand,
     * the picture fills their window, and their mouse moves a pointer over it until they sneak or the view closes. An
     * overlay ({@link ViewOptions#overlay}) keeps the world round its panel as it was when it opened. Takes the player's
     * acquirable, so it may be called from any thread.
     *
     * @throws IllegalStateException if the player cannot have a view now: they have not loaded the pack (it is offered to
     *                               them again), they cannot see views, or there is nowhere to hold them still. The
     *                               message is one to show the player.
     */
    public View openView(Player player, ViewContent content, ViewOptions options) {
        if (!this.canSee.test(player)) throw new IllegalStateException("Your game can't show these menus.");
        if (!this.pack.has(player)) {
            this.pack.send(player);
            throw new IllegalStateException("You haven't loaded the resource pack these menus need. It has been offered to you again.");
        }

        View[] opened = new View[1];
        player.acquirable().sync(held -> this.locked(() -> opened[0] = this.views.open(held, content, options)));
        return opened[0];
    }

    /**
     * The view [player] has open, or null.
     */
    public @Nullable View viewOf(Player player) {
        return this.views.viewOf(player);
    }

    /**
     * Closes [player]'s view, if they have one, and puts them back where they were. Any thread.
     */
    public void closeView(Player player) {
        player.acquirable().sync(held -> this.locked(() -> this.views.close(held, CloseReason.CLOSED)));
    }

    /**
     * [player]'s own settings for views: their FOV and pointer speed.
     */
    public PlayerSettings settings(Player player) {
        return this.views.settings(player);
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
            var online = MinecraftServer.getConnectionManager().getOnlinePlayers();
            this.assigning.clear();
            this.views.tick(online);
            this.views.assignments(this.assigning);
            this.walls.tick(online, this.assigning);
            if (this.assigning.equals(this.assigned)) return;

            this.assigned = List.copyOf(this.assigning);
            this.sender.update(this.assigned);
        } catch (RuntimeException e) {
            log.error("Lumen's tick failed", e);
        } finally {
            this.lock.unlock();
        }
    }

    private void locked(Runnable work) {
        this.lock.lock();
        try {
            work.run();
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * Closes every view, takes every wall down, stops sending pictures and serving the pack, and leaves the event node.
     */
    @Override
    public void close() {
        this.tick.cancel();
        this.parent.removeChild(this.node);
        this.locked(() -> this.views.closeAll(CloseReason.SHUTDOWN));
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

        private double pointerSpeed = 1;

        private int hoverLayers;

        private String shadersNotice = "This menu can't be shown while shaders are on. Turn them off (Iris: press K; OptiFine: Video Settings, Shaders, OFF), then open it again.";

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
         * Whether a player can see walls and views at all, beyond having the pack: false for a client that cannot draw them, such
         * as a Bedrock player through a translating proxy. Everybody by default.
         */
        public Builder canSee(Predicate<Player> canSee) {
            this.canSee = canSee;
            return this;
        }

        /**
         * How fast a view's pointer moves: 1 crosses a view in 1920 counts of the mouse, as a desktop pointer at Windows'
         * default speed crosses a 1920-pixel-wide screen. Each player scales it with their own settings. 1 by default.
         */
        public Builder pointerSpeed(double pointerSpeed) {
            this.pointerSpeed = pointerSpeed;
            return this;
        }

        /**
         * How many maps a view may hold for hover layers, which the client switches to by itself as the pointer goes over
         * them; 0, the default, for none. Each held map costs the client a draw call every frame.
         */
        public Builder hoverLayers(int hoverLayers) {
            this.hoverLayers = hoverLayers;
            return this;
        }

        /**
         * What a player whose shaders are not the pack's (a shader pack in Iris or OptiFine) sees in place of a view. Blank
         * for nothing.
         */
        public Builder shadersNotice(String shadersNotice) {
            this.shadersNotice = shadersNotice;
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
