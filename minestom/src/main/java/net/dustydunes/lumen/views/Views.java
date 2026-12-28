package net.dustydunes.lumen.views;

import lombok.extern.slf4j.Slf4j;
import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.encoding.Palette;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.maps.FramePackets;
import net.dustydunes.lumen.maps.FrameStack;
import net.dustydunes.lumen.maps.MapWall;
import net.dustydunes.lumen.maps.ViewFrames;
import net.dustydunes.lumen.pack.Shaders;
import net.dustydunes.lumen.send.MapSender;
import net.dustydunes.lumen.send.MinestomWire;
import net.dustydunes.lumen.view.CloseReason;
import net.dustydunes.lumen.view.PlayerSettings;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;
import net.dustydunes.lumen.view.ViewOptions;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.RelativeFlags;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.PlayerRotationPacket;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiConsumer;

/**
 * Fullscreen views and overlays. A seated player's own eye is the camera, held still on a flagged spot, and their client
 * places the picture and the pointer itself, every frame, from where it looks (see Shaders): turning the mouse moves the
 * pointer, the attack and use keys click, the wheel scrolls (the hotbar snaps back), movement keys are keys, and sneaking
 * gets up. A player who cannot be held still (a one-block shaft, buried) gets no view: upstream's armor-stand camera and
 * server-placed pointer went with the no-pack fallback.
 *
 * <p>An overlay ({@link ViewOptions#overlay}) keeps the player where they are: their eye moves at most 1/32 of a block (to
 * the flag on all three axes) and keeps its rotation, so the view does not jump. Their client takes the world as it is
 * from the next frames, keeps it, and shows it round the panel, still, however their camera then turns with the pointer
 * (Shaders.overlayChain, see {@link #take} and {@link #keep}). Only the maps the panel covers are sent and drawn. Closing
 * puts them back exactly where they were.
 *
 * <p>Everything here runs under Lumen's lock: from its tick task, from the seated player's tick thread as their packets
 * and events arrive, and from the sender's thread when a picture is out between ticks ({@link #progressed}). Upstream read
 * the mouse on the netty thread as each packet arrived; Minestom hands a player's packets to their tick, so what the
 * server works out from the pointer (hover, the click's place) can be up to a tick later. The pointer itself the client
 * draws every frame.
 */
@Slf4j
public final class Views {

    private static final double STRETCHED_FIT = 0.6;

    private static final int SETTLE_TIMEOUT = 20;

    private static final int KEEP_TIMEOUT = 20;

    private static final long KEEP_AFTER_NANOS = 100_000_000L;

    private static final double CLIENT_MAX_YAW = 150;

    private static final double CLIENT_MAX_PITCH = 75;

    private static final double PUSH_MARGIN = 2.0;

    private static final double DESKTOP_WIDTH = 1920;

    /**
     * Map ids every view shares, from the map id base: each player only ever sees their own view's frames.
     */
    public static final int VIEW_ID_SPAN = 1024;

    private final ReentrantLock lock;

    private final MinestomWire wire;

    private final MapSender sender;

    private final Palette palette;

    private final int firstMapId;

    private final double pointerSpeed;

    private final int hoverLayers;

    private final String shadersNotice;

    private final Map<UUID, OpenView> views = new ConcurrentHashMap<>();

    private final Set<OpenView> waiting = ConcurrentHashMap.newKeySet();

    private final Map<UUID, PlayerSettings> settings = new ConcurrentHashMap<>();

    private final Map<UUID, MouseSteps> mice = new ConcurrentHashMap<>();

    private final SightRules rules = new SightRules();

    private long now;

    public Views(ReentrantLock lock, MinestomWire wire, MapSender sender, Palette palette, int firstMapId, double pointerSpeed, int hoverLayers, String shadersNotice) {
        this.lock = lock;
        this.wire = wire;
        this.sender = sender;
        this.palette = palette;
        this.firstMapId = firstMapId;
        this.pointerSpeed = pointerSpeed;
        this.hoverLayers = hoverLayers;
        this.shadersNotice = shadersNotice;
        sender.onProgress(this::progressed);
    }

    /**
     * [player]'s own settings, made the first time they are asked for.
     */
    public PlayerSettings settings(Player player) {
        return this.settings.computeIfAbsent(player.getUuid(), id -> new PlayerSettings());
    }

    public @Nullable View viewOf(Player player) {
        return this.views.get(player.getUuid());
    }

    public boolean seated(Player player) {
        return this.views.containsKey(player.getUuid());
    }

    /**
     * Whether [player]'s open view hides placed wall [wall]: it is between their camera and the picture.
     */
    public boolean hides(Player player, MapWall wall) {
        OpenView view = this.views.get(player.getUuid());
        return view != null && view.privateView.hides(wall);
    }

    /**
     * Opens a view of [content] for [player], closing the one they had. Under the lock.
     *
     * @throws IllegalStateException if there is nowhere to hold them still; the message says so to the player.
     */
    public View open(Player player, ViewContent content, ViewOptions options) {
        this.close(player, CloseReason.CLOSED);

        Canvas canvas = content.canvas();
        if (canvas == null) throw new IllegalArgumentException("A view's content has no canvas to open with");

        double fov = viewFov(this.settings(player).fov());
        int half = VIEW_ID_SPAN / 2;
        boolean upperHalf = options.overlay() && canvas.tiles() + 1 + Math.max(0, this.hoverLayers) <= half;
        int base = this.firstMapId + (upperHalf ? half : 0);
        int span = VIEW_ID_SPAN - (base - this.firstMapId);

        boolean keeps = options.overlay() && canvas.tiles() < span && runsOverlayChain(player);
        Pos eye = keeps ? Seats.overlayEye(player) : null;
        if (options.overlay() && eye == null) throw new IllegalStateException("There isn't enough room around you for this menu.");

        BlockFace toward = BlockFace.fromYaw(player.getPosition().yaw());
        MapWall wall = keeps
                ? new MapWall(player.getInstance(), eye.blockX(), eye.blockY(), eye.blockZ(), toward.getOppositeFace(), canvas.cols(), canvas.rows(), base)
                : Seats.inFront(player, canvas.cols(), canvas.rows(), fov, base);
        if (wall == null) throw new IllegalStateException("There isn't enough room around you for this menu.");

        Pos camera = wall.cameraLocation(fov);
        if (!keeps) eye = Seats.clientEye(player, wall.getFacing());
        if (eye == null) throw new IllegalStateException("There isn't enough room around you for this menu.");

        camera = eye.withView(camera.yaw(), 0);
        Pos seat = camera.sub(0, Seats.standingEyeHeight(player), 0);
        FrameStack stack = FrameStack.at(camera);
        ViewFrames frames = new ViewFrames(wall, player, stack, this.wire);
        double speed = this.speedFor(player, canvas);

        LayerSet layers = null;
        ViewFrames layerFrames = null;
        int layerMaps = Math.min(this.hoverLayers, span - canvas.tiles() - 1);
        if (layerMaps > 0) {
            speed = Shaders.layerSpeed(speed);
            Direction normal = wall.getFacing().toDirection();
            MapWall row = new MapWall(player.getInstance(), wall.anchorX, wall.anchorY, wall.anchorZ, wall.getFacing(), layerMaps, 1, base + canvas.tiles() + 1);
            layerFrames = new ViewFrames(row, player, stack, this.wire);
            int side = (normal.normalZ() != 0 ? Palette.LAYER_ALONG_Z : 0) | (normal.normalX() + normal.normalZ() > 0 ? Palette.LAYER_LOOKS_NEGATIVE : 0);
            layers = new LayerSet(this.palette, new Canvas(this.palette, layerMaps, 1, this.sender::wake), row, canvas.cols(), canvas.rows(), speed, side);
        }

        Direction normal = wall.getFacing().toDirection();
        float pointerYaw = MapWall.yawFacing(normal.normalX(), normal.normalZ());
        Pos pointerAt = camera.add(camera.direction().mul(Shaders.clientPointerDistance(speed))).withView(pointerYaw, 0);
        ViewEntities entities = new ViewEntities(player, camera, pointerAt, this.shadersNotice, keeps);

        OpenView view = new OpenView(this, player, content, canvas, wall, frames, options, keeps, speed, camera.yaw(), seat, camera, entities, layers, layerFrames, this.now);
        this.views.put(player.getUuid(), view);
        this.waiting.add(view);
        if (keeps) this.take(view);
        return view;
    }

    /**
     * Whether [player]'s client is a version the pack's overlay chain was seen to run in. Any other may load the pack but
     * not the chain, and then a kept overlay's world would turn with the pointer.
     */
    private static boolean runsOverlayChain(Player player) {
        return Shaders.Dialect.of(player.getPlayerConnection().getProtocolVersion()) != null;
    }

    /**
     * The field of view a picture is fitted to so it fills {@link #STRETCHED_FIT} of the window's height: the shader
     * stretches it to the window, and placed to fill only part of it every frame stays on screen even for a narrower FOV
     * than the player gave.
     */
    private static double viewFov(int fov) {
        return Math.toDegrees(2 * Math.atan(STRETCHED_FIT * Math.tan(Math.toRadians(fov / 2.0))));
    }

    /**
     * Canvas pixels per degree of turn for [player]'s view of [canvas]: the server's pointer speed times their own, per
     * mouse count, over the degrees a count turns them by (their {@link MouseSteps}, or the game's default
     * sensitivity's until those are known). A desktop pointer at Windows' default speed moves one screen pixel a count,
     * so 1920 counts across a 1920-pixel-wide screen; the view fills the window, so a speed of 1 crosses it in as many.
     * Then fast enough that the picture's edges are inside 150° of turn and 75° of pitch from its center (the pointer is
     * where the camera looks, so an edge further round could never be reached), and no faster than the shader can be
     * told.
     */
    private double speedFor(Player player, Canvas canvas) {
        PlayerSettings own = this.settings(player);
        double perCount = this.pointerSpeed * own.pointerSpeed() * canvas.width() / DESKTOP_WIDTH;
        double step = own.mouseStep();
        double speed = perCount / (Double.isNaN(step) ? MouseSteps.DEFAULT : step);
        speed = Math.max(speed, canvas.width() / 2.0 / CLIENT_MAX_YAW);
        speed = Math.max(speed, canvas.height() / 2.0 / CLIENT_MAX_PITCH);
        return Math.min(speed, Shaders.CLIENT_POINTER_MAX_SPEED);
    }

    /**
     * At the end of every tick, under the lock: learn each player's mouse, show views whose pictures are out, keep seated players
     * still, place clicks still waiting and tell contents where the pointer is.
     */
    public void tick(Collection<Player> online) {
        this.now++;
        this.learnMice(online);

        for (OpenView view : List.copyOf(this.views.values())) {
            if (view.closed || !view.player.isOnline()) continue;
            if (!view.revealed && !this.show(view)) continue;

            if (view.keeps) {
                this.signature(view);
                if (!view.frames.allShown() && this.sender.delivered(view.player.getUuid(), view.wall)) view.frames.show(List.of());
            }
            if (view.layers != null) this.frameLayers(view);
            if (view.awaitingTeleport && this.now >= view.settleBy) view.awaitingTeleport = false;
            if (view.aligning && this.now >= view.keepBy) view.aligning = false;

            this.keepStill(view);
            if (view.closed) continue;

            this.settleClicks(view);
            this.report(view);
            this.drawPointer(view);
            if (this.now % 40 == 0) view.privateView.refresh(view.player);
        }

        this.rules.apply();
    }

    SightRules rules() {
        return this.rules;
    }

    /**
     * Every online player's pitch, from which their {@link MouseSteps} learns how far a count of their mouse turns them.
     * Not across a turn the server made: a teleport or respawn ({@link #serverTurned}), or one a view makes.
     */
    private void learnMice(Collection<Player> online) {
        for (Player player : online) {
            MouseSteps mouse = this.mice.computeIfAbsent(player.getUuid(), id -> new MouseSteps(this.settings(player).mouseStep()));
            OpenView view = this.views.get(player.getUuid());
            if (view != null && turnedByServer(view)) mouse.hold();
            if (mouse.sample(player.getPosition().pitch())) this.settings(player).mouseStep(mouse.step());
        }
    }

    private static boolean turnedByServer(OpenView view) {
        boolean turned = view.serverTurns != view.serverTurnsSeen;
        view.serverTurnsSeen = view.serverTurns;
        return turned || view.awaitingTeleport || view.correcting;
    }

    /**
     * The server turned [player] outright (a teleport, a respawn): not whole counts of their mouse.
     */
    public void serverTurned(Player player) {
        MouseSteps mouse = this.mice.get(player.getUuid());
        if (mouse != null) mouse.hold();
    }

    /**
     * Shows a view still opening once its picture is out, and says whether it is shown. Once every tile is written to the
     * connection: what is sent after it (the frames, the teleport) reaches the client behind the tiles and is handled
     * after them, so the first frame it draws with the view has the whole picture. No ping is needed for that, only for
     * what the client must have drawn meanwhile (see keep). A picture that never arrives is shown anyway after three
     * seconds.
     */
    private boolean show(OpenView view) {
        if (this.now < view.deadline && !this.sender.delivered(view.player.getUuid(), view.wall)) return false;

        if (view.keeps) {
            if (!this.taken(view) && this.now < view.keepBy) return false;
            this.keep(view);
        } else {
            this.reveal(view);
        }
        return true;
    }

    /**
     * The sender wrote something or finished a pass, on its own thread: each view still opening is looked at again now,
     * between ticks, not at the next tick up to 50 ms later. The player is taken first and Lumen's lock only tried, so this
     * never waits for a tick in progress and never holds the lock while it waits for a player.
     */
    private void progressed() {
        if (this.waiting.isEmpty()) return;

        for (OpenView view : List.copyOf(this.waiting)) {
            view.player.acquirable().trySync(player -> {
                if (!this.lock.tryLock()) return;
                try {
                    if (!view.revealed && !view.closed && this.views.get(player.getUuid()) == view) this.show(view);
                } finally {
                    this.lock.unlock();
                }
            });
        }
    }

    /**
     * Hover layers' frames: one for each layer map a layer holds and none for the rest, once the maps as they are now have
     * been written: a new frame then shows its layer's map, and one taken away was already marked to show nothing.
     */
    private void frameLayers(OpenView view) {
        int changes = view.layers.changes();
        if (changes == view.layersFramed) return;

        boolean[] held = view.layers.framed();
        if (!this.sender.delivered(view.player.getUuid(), view.layers.wall)) return;

        view.layerFrames.only(held);
        view.layersFramed = changes;
    }

    /**
     * A kept overlay, first step, as it opens: the player is held where they are, their eye on the flag (at most 1/32 of a
     * block off, their rotation untouched), and their client is sent the signature (map and frame) and the glowing switch,
     * but not yet the panel, which is drawn and sent meanwhile. From the next frame it draws, the post effect takes the
     * world as it is every frame and shows it as it is: nothing changes on screen but the HUD going, until the panel and
     * the tint come together ({@link #keep}). Its ping says when the client has the signature; a client whose pongs never
     * come back counts it as back a round trip (its latency) after it went.
     */
    private void take(OpenView view) {
        Player player = view.player;
        view.stage = 1;
        view.keepBy = this.now + KEEP_TIMEOUT;
        view.settleBy = this.now + SETTLE_TIMEOUT;
        view.awaitingTeleport = true;
        this.wire.bundled(player, () -> {
            view.hold.seat(player);
            view.hold.hold(player);
            player.teleport(view.seat.withView(0, 0), Vec.ZERO, null, RelativeFlags.VIEW);
            this.signature(view);
            view.frames.showSignature();
            view.entities.showGlow();
        });
        view.takeSentAt = System.nanoTime();
        if (this.wire.pongsLost(player)) {
            long rtt = player.getLatency() * 1_000_000L;
            view.takeRtt = rtt;
            view.takenAt = view.takeSentAt + rtt;
        }

        this.wire.afterCaughtUp(player, () -> this.locked(() -> {
            if (view.takenAt != Long.MIN_VALUE) return;

            long answered = System.nanoTime();
            view.takeRtt = answered - view.takeSentAt;
            view.takenAt = answered;
            if (!view.revealed && !view.closed) this.show(view);
        }));
    }

    /**
     * The client's tick ended while its overlay takes the world. A client handles every packet it has, then ticks, then
     * draws, so a tick that ended after a pong says those packets were done with, and whatever is sent now comes in
     * after a frame of theirs was drawn. A pong alone doesn't say that: a client busy with a burst of packets may answer
     * two pings before it draws again. So the first tick after the take's answer sends a second ping, and the first
     * after that one's answer proves the frames were drawn: the panel, sent then, comes in no earlier than two frames
     * after the signature, however fast the client draws and however short the way to it is.
     */
    private void drewFrame(OpenView view) {
        if (view.revealed || view.closed || view.takenAt == Long.MIN_VALUE || view.awaitingFrame) return;

        view.awaitingFrame = true;
        if (view.framesDrawn++ == 0) {
            this.wire.afterCaughtUp(view.player, () -> this.locked(() -> view.awaitingFrame = false));
            return;
        }

        view.drewTaken = true;
        this.show(view);
    }

    /**
     * Whether a kept overlay's client has been taking the world long enough for the panel to be sent: it has answered the
     * ping sent with the signature, and the panel will reach it at least 100 ms after it had the signature (a new entity is
     * first drawn a frame after it arrives, and the panel must not come before the world has been taken without it). It
     * had the signature before it answered, and the keep takes half a round trip to arrive as the answer took the other
     * half, so the wait after the answer is that less the round trip. A client that proves sooner that it drew the frames
     * in between ({@link #drewFrame}) isn't made to wait out the rest.
     */
    private boolean taken(OpenView view) {
        if (view.takenAt == Long.MIN_VALUE) return false;
        if (view.drewTaken) return true;

        long rtt = Math.min(view.player.getLatency() * 1_000_000L, view.takeRtt);
        return System.nanoTime() - view.takenAt >= KEEP_AFTER_NANOS - rtt;
    }

    /**
     * A kept overlay, second step: the signature says the world is kept, the player is turned to face the picture's axis,
     * level, which the pointer starts from (the camera turning is not seen: the world round the panel is the kept one), and
     * the panel's frames appear, in one bundle, so the first frame after it shows all of them or none. Then the pointer,
     * which shows once the turn has been taken.
     */
    private void keep(OpenView view) {
        Player player = view.player;
        view.stage = 2;
        view.keepBy = this.now + (this.wire.pongsLost(player) ? 2 + player.getLatency() / 50 : SETTLE_TIMEOUT);
        view.aligning = true;
        view.serverTurns++;
        view.revealed = true;
        this.waiting.remove(view);

        view.signatureTint = view.shown.tint();
        view.signatureFlags = signatureFlags(view);
        ServerPacket signature = this.signaturePatch(view);
        view.frames.show(List.of(signature, new PlayerRotationPacket(view.refYaw, false, 0, false)));
        view.privateView.open(player);
        this.drawPointer(view);
        view.entities.showPointer();
        view.entities.keepOutOfTurbo();
        this.resendTurnHint(view);

        this.wire.afterCaughtUp(player, () -> this.locked(() -> {
            view.aligning = false;
            view.serverTurns++;
        }));
    }

    private static int signatureFlags(OpenView view) {
        return (view.options.blur() ? Shaders.SIGNATURE_BLUR : 0) | (view.stage >= 2 ? Shaders.SIGNATURE_KEPT : 0);
    }

    /**
     * Sends a kept overlay's signature map whenever its tint or flags change: the tint follows the canvas's.
     */
    private void signature(OpenView view) {
        int tint = view.shown.tint();
        int flags = signatureFlags(view);
        if (tint == view.signatureTint && flags == view.signatureFlags) return;

        view.signatureTint = tint;
        view.signatureFlags = flags;
        this.wire.send(view.player, List.of(this.signaturePatch(view)), false);
    }

    private ServerPacket signaturePatch(OpenView view) {
        byte[] colors = this.palette.markSignature(view.wall.cols, view.wall.rows, view.signatureTint, view.signatureFlags);
        return FramePackets.patch(view.frames.signatureMapId(), 0, 0, 128, 128, colors);
    }

    /**
     * A fullscreen view's picture is out: its frames appear, the pointer with them, and the player is seated, held and put
     * on the seat, their eye on the flagged spot from the first frame after the teleport, looking at the picture's center.
     * All in one bundle, so the client switches to the view in one frame. The teleport stops them dead: Minestom's keeps
     * the client's velocity unless it is given one, and a player standing on the ground always has some (gravity's pull,
     * or a step), which carried their eye off the flagged spot for a few ticks and the view went on and off until the
     * server had put them back each time. Seated only now, not as the view opens: the
     * picture takes a while to send, and meanwhile their client would show the change of game mode (hearts and hunger
     * coming), an empty hotbar and the world, before the view.
     */
    private void reveal(OpenView view) {
        Player player = view.player;
        view.settleBy = this.now + SETTLE_TIMEOUT;
        view.awaitingTeleport = true;
        view.revealed = true;
        this.waiting.remove(view);

        this.wire.bundled(player, () -> {
            view.frames.show(List.of());
            view.privateView.open(player);
            this.drawPointer(view);
            view.entities.showPointer();
            this.resendTurnHint(view);
            view.hold.seat(player);
            view.hold.hold(player);
            player.teleport(view.seat.withView(view.refYaw, 0), Vec.ZERO);
        });
        view.entities.keepOutOfTurbo();
    }

    /**
     * A held player's client still moves them when something pushes them: an entity overlapping them (their client
     * pushes itself away) or a piston. So everything living that comes near is hidden from them, and if their client
     * reports them anywhere but the seat all the same, they are put back and stopped, their rotation left alone. Far from the
     * seat, something sent them away that Lumen never heard of: they get up where they were sent.
     */
    private void keepStill(OpenView view) {
        Player player = view.player;
        if (player.getInstance() != null) {
            for (Entity entity : player.getInstance().getNearbyEntities(player.getPosition(), PUSH_MARGIN + 1)) {
                if (entity != player && entity instanceof LivingEntity) view.privateView.hide(player, entity);
            }
        }
        if (view.awaitingTeleport || !view.hold.held()) return;

        Pos at = player.getPosition();
        if (farFrom(at, view.seat) || player.getInstance() != view.wall.getInstance()) {
            view.sentAway = true;
            this.close(player, CloseReason.INTERRUPTED);
            return;
        }

        if (at.x() != view.seat.x() || at.y() != view.seat.y() || at.z() != view.seat.z()) player.teleport(view.seat.withView(0, 0), Vec.ZERO, null, RelativeFlags.VIEW);
    }

    /**
     * Whether a teleport of [player] to [to] sends them away from their view: more than 2 blocks from where they are held.
     */
    public boolean sendsAway(Player player, Pos to) {
        OpenView view = this.views.get(player.getUuid());
        if (view == null) return false;

        Pos held = view.revealed || view.stage > 0 ? view.seat : player.getPosition();
        return farFrom(to, held);
    }

    private static boolean farFrom(Pos at, Pos from) {
        return at.distanceSquared(from) > 4;
    }

    /**
     * [player] turned their head to (yaw, pitch): where they look is the cursor, worked out exactly as their shader does
     * (the picture's center plus the speed times the turn from straight at it, held inside the picture), from the same
     * rotation, so the two agree for every rotation the client sends. Past an edge the pointer stays on it, and the player
     * is turned back to the edge, so that turning back moves it at once; one such turn at a time, until the client has
     * answered the ping sent after it (the rotations before then may still be from before it). The shader sees the turn
     * only within ±180°; the turn back goes by the whole turn, so a flick right round the back is undone the way it went.
     * Until the client has taken the teleport to the seat (or a kept overlay's turn to its axis), its rotation is from
     * before it, and starting from that would throw the pointer by the difference the moment it appears.
     */
    public void turned(Player player, float yaw, float pitch) {
        OpenView view = this.views.get(player.getUuid());
        if (view == null || !view.revealed || view.closed || view.awaitingTeleport || view.aligning) return;

        double w = view.canvas.width();
        double h = view.canvas.height();
        double turn = wrap(yaw - view.refYaw);
        view.entities.turnHint(turn);
        if (view.layers != null) view.layers.hint(Shaders.turnQuarter(turn));

        view.turnYaw = view.primed ? turn + 360 * Math.round((view.turnYaw + wrap(yaw - view.lastYaw) - turn) / 360) : turn;
        view.lastYaw = yaw;
        view.primed = true;

        double x = w / 2 + view.speed * turn;
        double y = h / 2 + view.speed * pitch;
        double cx = Math.max(0, Math.min(w - 1.0, x));
        double cy = Math.max(0, Math.min(h - 1.0, y));
        double whole = w / 2 + view.speed * view.turnYaw;
        view.cursorX = cx;
        view.cursorY = cy;

        if (view.clicksPlaced != view.clicksSeen) this.placeClicks(view);
        this.report(view);

        double backX = Math.max(0, Math.min(w - 1.0, whole)) - whole;
        double backY = cy - y;
        if (view.correcting || (Math.abs(backX) <= 0.5 && Math.abs(backY) <= 0.5)) return;

        view.correcting = true;
        view.serverTurns++;
        player.sendPacket(new PlayerRotationPacket((float) (backX / view.speed), true, (float) (backY / view.speed), true));
        this.wire.afterCaughtUp(player, () -> this.locked(() -> {
            view.correcting = false;
            view.serverTurns++;
        }));
    }

    /**
     * Just after the pointer is shown, whose client then has it at full opacity: no hint yet.
     */
    private void resendTurnHint(OpenView view) {
        double turn = view.primed ? wrap(view.lastYaw - view.refYaw) : 0;
        view.entities.turnHint(turn);
        if (view.layers != null) view.layers.hint(Shaders.turnQuarter(turn));
    }

    /**
     * [player]'s client took a teleport the server sent: every rotation after this is from after it.
     */
    public void teleported(Player player) {
        OpenView view = this.views.get(player.getUuid());
        if (view != null) view.awaitingTeleport = false;
    }

    /**
     * A click or wheel step went by, before its tick's rotation.
     */
    public void clicked(Player player) {
        OpenView view = this.views.get(player.getUuid());
        if (view != null) view.clicksSeen++;
    }

    /**
     * One of [player]'s client's ticks ended. A client sends its rotation only when it changed, after that tick's clicks
     * and before this: a click no rotation has followed by now was made with the mouse still, where the pointer is. While
     * an overlay opens, it says instead that the client is done with the packets it had ({@link #drewFrame}).
     */
    public void tickEnded(Player player) {
        OpenView view = this.views.get(player.getUuid());
        if (view == null || view.closed) return;

        if (!view.revealed) {
            if (view.stage == 1) this.locked(() -> this.drewFrame(view));
            return;
        }

        if (!view.awaitingTeleport && view.clicksPlaced != view.clicksSeen) this.placeClicks(view);
    }

    /**
     * Clicks still waiting from an earlier tick go where the pointer is now: a client that never says its tick ended, or a
     * rotation lost on the way. Never before their next tick.
     */
    private void settleClicks(OpenView view) {
        if (!view.waitingClicks.isEmpty() && this.now > view.waitingSince) this.placeClicks(view);
    }

    /**
     * Every click seen so far was made with the pointer at the cursor as it is now: remembered for the clicks still to be
     * handled, and the ones already waiting run.
     */
    private void placeClicks(OpenView view) {
        view.clicksPlaced = view.clicksSeen;
        view.clickX = view.cursorX;
        view.clickY = view.cursorY;
        if (view.waitingClicks.isEmpty()) return;

        List<BiConsumer<Integer, Integer>> run = new ArrayList<>(view.waitingClicks);
        view.waitingClicks.clear();
        int x = (int) view.clickX;
        int y = (int) view.clickY;
        for (BiConsumer<Integer, Integer> click : run) this.guarded("on a click", () -> click.accept(x, y));
    }

    /**
     * Runs [click] with where the pointer was when it was made: the cursor from the rotation after the click, which the
     * client sent the same tick, or, with the mouse still, the cursor as it was. If neither is known yet, [click] waits.
     */
    private void atClick(OpenView view, BiConsumer<Integer, Integer> click) {
        if (view.clicksPlaced == view.clicksSeen) {
            int x = (int) view.clickX;
            int y = (int) view.clickY;
            this.guarded("on a click", () -> click.accept(x, y));
            return;
        }

        if (view.waitingClicks.isEmpty()) view.waitingSince = this.now;
        view.waitingClicks.add(click);
    }

    /**
     * [player] swung their arm: a left click. An attack and its swing arrive together, and are one click.
     */
    public void swung(Player player) {
        OpenView view = this.revealedOf(player);
        if (view == null || this.now - view.lastClickTick < 2) return;

        view.lastClickTick = this.now;
        this.atClick(view, (x, y) -> view.content.click(view, x, y, Click.LEFT));
    }

    /**
     * [player] used their main hand on entity [entityId]: a right click when it is their view's click target. Holding the
     * button repeats it every 4 ticks; only a fresh press counts.
     */
    public void used(Player player, int entityId) {
        OpenView view = this.revealedOf(player);
        if (view == null || entityId != view.entities.targetId()) return;

        boolean fresh = this.now - view.lastRightClickTick > 5;
        view.lastRightClickTick = this.now;
        if (fresh) this.atClick(view, (x, y) -> view.content.click(view, x, y, Click.RIGHT));
    }

    /**
     * [player] moved their hotbar by [delta] from [slot]: the wheel (one slot) scrolls, a bigger jump is a number key.
     */
    public void hotbar(Player player, int delta, int slot) {
        OpenView view = this.revealedOf(player);
        if (view == null) return;

        if (Math.abs(delta) == 1) this.atClick(view, (x, y) -> view.content.scroll(view, x, y, delta));
        else if (delta != 0) this.press(view, Key.hotbar(slot));
    }

    /**
     * [player]'s movement keys, as down or up.
     */
    public void keys(Player player, Map<Key, Boolean> state) {
        OpenView view = this.revealedOf(player);
        if (view == null) return;

        state.forEach((key, down) -> {
            Boolean was = view.held.put(key, down);
            if (was == null ? down : was != down) this.guarded("on a key", () -> view.content.key(view, key, down));
        });
    }

    /**
     * [player] pressed a key with no hold to it: down and up at once.
     */
    public void pressed(Player player, Key key) {
        OpenView view = this.revealedOf(player);
        if (view != null) this.press(view, key);
    }

    private void press(OpenView view, Key key) {
        this.guarded("on a key", () -> {
            view.content.key(view, key, true);
            view.content.key(view, key, false);
        });
    }

    /**
     * [player] typed [text] into chat while seated.
     */
    public void chatted(Player player, String text) {
        OpenView view = this.views.get(player.getUuid());
        if (view != null) this.guarded("on chat", () -> view.content.chat(view, text));
    }

    void restSlot(OpenView view, int slot) {
        this.locked(() -> {
            if (view.closed || slot < 0 || slot > 8 || view.player.getHeldSlot() == slot) return;
            view.hold.restSlot(view.player, slot);
        });
    }

    private @Nullable OpenView revealedOf(Player player) {
        OpenView view = this.views.get(player.getUuid());
        return view != null && view.revealed && !view.closed ? view : null;
    }

    /**
     * Tells the content where the pointer is whenever it is over a new pixel. A view opens with the pointer in the middle,
     * wherever the player's mouse is: whatever happens to be there should not light up until they move it, so the first
     * report waits for a deliberate move.
     */
    private void report(OpenView view) {
        int x = (int) view.cursorX;
        int y = (int) view.cursorY;
        if (!view.pointerMoved) {
            double off = Math.hypot(view.cursorX - view.canvas.width() / 2.0, view.cursorY - view.canvas.height() / 2.0);
            if (off < Math.max(4, view.canvas.width() / 64.0)) return;
            view.pointerMoved = true;
        }
        if (x == view.lastPointerX && y == view.lastPointerY) return;

        view.lastPointerX = x;
        view.lastPointerY = y;
        this.guarded("on a pointer move", () -> view.content.pointer(view, x, y));
    }

    /**
     * Draws the pointer's shape. A kept overlay's shows once the turn to its axis has been taken: before that it would be
     * drawn from wherever the player was looking.
     */
    private void drawPointer(OpenView view) {
        Pointer shape = view.aligning ? Pointer.HIDDEN : view.shape;
        int size = view.options.pointerSize() > 0 ? view.options.pointerSize() : Math.max(16, view.canvas.height() / 40);
        view.entities.shape(shape, size, view.wall.cols, view.wall.rows);
    }

    /**
     * What every open view needs sent, added to [out]: its picture, and after it its hover layers, so a layer taken off as
     * the picture under it changes goes out in the same pass. A view's own maps go in HI_TILED, which the client places in
     * the window by what each map carries. Views come before walls: the sender spends each player's budget in this order,
     * and a seated player sees nothing but their view.
     */
    public void assignments(List<MapSender.Assignment> out) {
        for (OpenView view : this.views.values()) {
            if (view.closed) continue;

            Canvas canvas = this.canvasOf(view);
            if (canvas == null) continue;

            view.shown = canvas;
            if (view.keeps) this.panel(view, canvas.snapshot());
            out.add(new MapSender.Assignment(view.player.getUuid(), view.wall, canvas, Canvas.Encoding.HI_TILED));
            if (view.layers != null) out.add(new MapSender.Assignment(view.player.getUuid(), view.layers.wall, view.layers.canvas, Canvas.Encoding.HI));
        }
    }

    private @Nullable Canvas canvasOf(OpenView view) {
        try {
            Canvas canvas = view.content.canvas();
            return canvas == null || canvas.cols() == view.wall.cols && canvas.rows() == view.wall.rows ? canvas : view.canvas;
        } catch (RuntimeException | LinkageError e) {
            log.warn("A view's content failed giving its canvas", e);
            return view.canvas;
        }
    }

    /**
     * A kept overlay sends and frames only the tiles with something opaque in them, its panel: the world shows where the
     * rest would be because nothing covers it. Only ever more of them: a tile the panel leaves keeps its frame and shows
     * nothing.
     */
    private void panel(OpenView view, Canvas.Snapshot snapshot) {
        if (snapshot.sameAs(view.panelOf)) return;
        view.panelOf = snapshot;

        boolean[] tiles = new boolean[view.wall.tiles()];
        for (int t = 0; t < tiles.length; t++) tiles[t] = snapshot.opaque(t);
        int before = view.wall.sendsVersion();
        view.wall.sendOnly(tiles);
        if (view.wall.sendsVersion() != before) this.sender.wake();
    }

    /**
     * Closes [player]'s view, if they have one. The player first, the content after: a content that throws must never leave
     * them seated, invisible and hidden. Back where they were, facing where they faced, before the frames and an overlay's
     * signature go: a kept overlay's client shows the world as it was until then, so the first live frame is from the same
     * spot. Not when they were sent away or joined another instance: that is where they were sent.
     */
    public void close(Player player, CloseReason reason) {
        OpenView view = this.views.remove(player.getUuid());
        if (view == null) return;

        view.closed = true;
        this.waiting.remove(view);

        Runnable getUp = () -> {
            if (player.isOnline() && !view.sentAway && player.getInstance() == view.wall.getInstance()) player.teleport(view.returnTo);
            view.entities.remove();
            view.hold.release(player);
            view.privateView.close(player);
            view.frames.remove();
            if (view.layerFrames != null) view.layerFrames.remove();
        };
        if (player.isOnline()) this.wire.bundled(player, getUp);
        else getUp.run();

        view.held.forEach((key, down) -> {
            if (down) this.guarded("on a key release", () -> view.content.key(view, key, false));
        });
        this.guarded("on close", () -> view.content.closed(view, reason));
    }

    public void closeAll(CloseReason reason) {
        for (OpenView view : List.copyOf(this.views.values())) {
            try {
                this.close(view.player, reason);
            } catch (RuntimeException | LinkageError e) {
                log.error("Could not close {}'s view", view.player.getUsername(), e);
            }
        }

        this.rules.apply();
    }

    /**
     * [player] left: their view closes, and what was learned of their mouse stays with their settings.
     */
    public void quit(Player player) {
        this.close(player, CloseReason.INTERRUPTED);
        this.mice.remove(player.getUuid());
    }

    private void locked(Runnable work) {
        this.lock.lock();
        try {
            work.run();
        } finally {
            this.lock.unlock();
        }
    }

    private void guarded(String when, Runnable callback) {
        try {
            callback.run();
        } catch (RuntimeException | LinkageError e) {
            log.warn("A view's content failed {}", when, e);
        }
    }

    private static float wrap(float degrees) {
        float d = degrees % 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
