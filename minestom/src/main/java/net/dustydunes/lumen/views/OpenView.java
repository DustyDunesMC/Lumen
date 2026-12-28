package net.dustydunes.lumen.views;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.canvas.HoverLayers;
import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.maps.MapWall;
import net.dustydunes.lumen.maps.ViewFrames;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;
import net.dustydunes.lumen.view.ViewOptions;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * One open view and everything {@link Views} keeps about it. Changed only under Lumen's lock; the pointer's place is also
 * read through {@link View} from any thread.
 */
final class OpenView implements View {

    final Views views;

    final Player player;

    final ViewContent content;

    final Canvas canvas;

    final MapWall wall;

    final ViewFrames frames;

    final ViewOptions options;

    /**
     * An overlay whose client keeps the world round its panel as it was when it opened: the camera is the player's own
     * eye, where it was.
     */
    final boolean keeps;

    final double speed;

    /**
     * The yaw that looks straight at the picture's center.
     */
    final float refYaw;

    /**
     * Where the player is held: their feet, so their eye is on the flagged spot.
     */
    final Pos seat;

    final Pos returnTo;

    final ViewEntities entities;

    final PlayerHold hold;

    final PrivateView privateView;

    final @Nullable LayerSet layers;

    final @Nullable ViewFrames layerFrames;

    final long deadline;

    /**
     * A kept overlay: 1 while the client takes the world (the signature sent, no panel yet), 2 once it keeps it.
     */
    int stage;

    long takenAt = Long.MIN_VALUE;

    long takeSentAt;

    long takeRtt;

    int framesDrawn;

    boolean awaitingFrame;

    boolean drewTaken;

    long keepBy;

    boolean aligning;

    int signatureTint;

    int signatureFlags = -1;

    @Nullable Canvas.Snapshot panelOf;

    Canvas shown;

    volatile double cursorX;

    volatile double cursorY;

    float lastYaw;

    boolean primed;

    boolean awaitingTeleport;

    long settleBy;

    /**
     * The player's whole turn from the picture's center, not wrapped (degrees).
     */
    double turnYaw;

    boolean correcting;

    /**
     * Bumped when the server turns the player and again once their client has taken the turn; [serverTurnsSeen] is what
     * the mouse steps last saw.
     */
    int serverTurns;

    int serverTurnsSeen;

    /**
     * Clicks seen, and how many of them a rotation has followed: a client sends a click before the same tick's rotation,
     * so the rotation after it is where the pointer was drawn when it was made. [clickX], [clickY]: the cursor that
     * rotation gave.
     */
    int clicksSeen;

    int clicksPlaced;

    double clickX;

    double clickY;

    final List<BiConsumer<Integer, Integer>> waitingClicks = new ArrayList<>();

    long waitingSince;

    final Map<Key, Boolean> held = new EnumMap<>(Key.class);

    long lastClickTick = -10;

    long lastRightClickTick = -10;

    volatile Pointer shape = Pointer.ARROW;

    int lastPointerX = -1;

    int lastPointerY = -1;

    boolean pointerMoved;

    int layersFramed;

    volatile boolean revealed;

    volatile boolean closed;

    /**
     * Something sent the player away while seated: closing leaves them there.
     */
    boolean sentAway;

    OpenView(Views views, Player player, ViewContent content, Canvas canvas, MapWall wall, ViewFrames frames, ViewOptions options, boolean keeps,
             double speed, float refYaw, Pos seat, Pos camera, ViewEntities entities, @Nullable LayerSet layers, @Nullable ViewFrames layerFrames, long now) {
        this.views = views;
        this.player = player;
        this.content = content;
        this.canvas = canvas;
        this.wall = wall;
        this.frames = frames;
        this.options = options;
        this.keeps = keeps;
        this.speed = speed;
        this.refYaw = refYaw;
        this.seat = seat;
        this.returnTo = player.getPosition();
        this.entities = entities;
        this.hold = new PlayerHold(player, views.rules());
        this.privateView = new PrivateView(wall, camera, !keeps, views.rules());
        this.layers = layers;
        this.layerFrames = layerFrames;
        this.deadline = now + 60;
        this.shown = canvas;
        this.cursorX = canvas.width() / 2.0;
        this.cursorY = canvas.height() / 2.0;
        this.clickX = this.cursorX;
        this.clickY = this.cursorY;
    }

    @Override
    public Player player() {
        return this.player;
    }

    @Override
    public ViewContent content() {
        return this.content;
    }

    @Override
    public int pointerX() {
        return (int) this.cursorX;
    }

    @Override
    public int pointerY() {
        return (int) this.cursorY;
    }

    @Override
    public void pointer(Pointer shape) {
        this.shape = shape == null ? Pointer.ARROW : shape;
    }

    @Override
    public Pointer pointer() {
        return this.shape;
    }

    @Override
    public void restSlot(int slot) {
        this.views.restSlot(this, slot);
    }

    @Override
    public boolean shown() {
        return this.revealed;
    }

    @Override
    public @Nullable HoverLayers layers() {
        return this.layers;
    }

    @Override
    public boolean open() {
        return !this.closed;
    }

    @Override
    public void close() {
        this.views.close(this.player, net.dustydunes.lumen.view.CloseReason.CLOSED);
    }
}
