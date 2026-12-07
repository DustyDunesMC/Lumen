package net.dustydunes.lumen.views;

import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.pack.PackBuilder;
import net.dustydunes.lumen.pack.Shaders;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.MetadataHolder;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta;
import net.minestom.server.entity.metadata.display.BlockDisplayMeta;
import net.minestom.server.entity.metadata.display.TextDisplayMeta;
import net.minestom.server.entity.metadata.other.InteractionMeta;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The entities a view puts in the world for its one viewer, none of them seen by anybody else: the pointer, a click
 * target round the eye, a notice for shaders that are not the pack's, and an overlay's glowing switch.
 *
 * <p>The pointer is a text display of one glyph of the pack's pointer font, never moved: the shader places it from where
 * the camera looks. Its distance from the eye along the flagged axis tells the shader the pointer's speed
 * ({@link Shaders#clientPointerDistance}), and it is square to that axis, never turned to the camera: F5's view from the
 * front turns the camera half round, and a billboard would face it. Its text opacity carries the player's turn to within a
 * sector ({@link #turnHint}), so the shader can tell F5's half turn from the player really turning past 90°.
 *
 * <p>Lunar Client's Turbo Entity Mode, on by default, bakes a still display into its chunk section and stops drawing it as
 * an entity, so the text shader no longer sees the pointer's vertices where it expects them and drew it stuck at the
 * window's edge. A display whose transformation is interpolating is never baked: so it spawns with an interpolation
 * duration, and once the client has it one change to its render state (the glow colour, which a display that does not
 * glow never shows) makes the client build an interpolating one, for good ({@link #keepOutOfTurbo}).
 *
 * <p>The click target is a tiny Interaction round the eye, which a look in any direction hits first: the eye's own block is
 * air (see Seats.clientEye), so nothing nearer can be hit. The notice is drawn only by shaders that are not the pack's:
 * the pack's {@code text.vsh} never draws text of its colour and opacity. An overlay's switch is a glowing block display
 * at the eye: the game runs the outline post effect, which keeps the world round the panel, only while a glowing entity
 * is drawn, and a display of no size is never culled.
 *
 * <p>None of them moves, so none is resynced: Minestom otherwise sends each entity's position and velocity to its
 * viewers every second whether it moved or not, which Paper, upstream's server, never did for a still one. Each is
 * synced once, on its first tick, while the view is still opening, and then not for as long as the view lasts.
 */
final class ViewEntities {

    private static final float GLYPH_PX = 0.025f;

    private static final float TOP_Y = -10f;

    private static final float TARGET_SIZE = 0.02f;

    private static final Key POINTER_FONT = Key.key(PackBuilder.NAMESPACE, "pointer");

    private final Player viewer;

    private final Entity pointer;

    private final Entity target;

    private final @Nullable Entity notice;

    private final @Nullable Entity glow;

    private final List<Entity> all = new ArrayList<>();

    private @Nullable Pointer shownShape;

    private int hint = -1;

    /**
     * @param camera   where the camera is, looking straight at the picture.
     * @param pointerAt where the pointer goes, square to the picture's axis.
     * @param notice   the notice's text; blank for none.
     */
    ViewEntities(Player viewer, Pos camera, Pos pointerAt, String notice, boolean keeps) {
        this.viewer = viewer;
        Instance instance = viewer.getInstance();

        this.pointer = this.spawn(instance, EntityType.TEXT_DISPLAY, pointerAt, entity -> {
            TextDisplayMeta meta = (TextDisplayMeta) entity.getEntityMeta();
            meta.setBackgroundColor(0);
            meta.setShadow(false);
            meta.setBillboardRenderConstraints(AbstractDisplayMeta.BillboardConstraints.FIXED);
            meta.setBrightness(15, 15);
            meta.setPosRotInterpolationDuration(0);
            meta.setTransformationInterpolationDuration(1);
        });

        Pos targetAt = camera.sub(0, TARGET_SIZE / 2, 0);
        this.target = this.spawn(instance, EntityType.INTERACTION, targetAt, entity -> {
            InteractionMeta meta = (InteractionMeta) entity.getEntityMeta();
            meta.setWidth(TARGET_SIZE);
            meta.setHeight(TARGET_SIZE);
            meta.setResponse(false);
        });

        this.notice = notice.isBlank() ? null : this.spawn(instance, EntityType.TEXT_DISPLAY, camera.add(camera.direction().mul(0.3)), entity -> {
            TextDisplayMeta meta = (TextDisplayMeta) entity.getEntityMeta();
            meta.setText(Component.text(notice).color(TextColor.color(Shaders.NOTICE_RGB)));
            meta.setTextOpacity((byte) Shaders.NOTICE_ALPHA);
            meta.setBillboardRenderConstraints(AbstractDisplayMeta.BillboardConstraints.CENTER);
            meta.setBackgroundColor(0);
            meta.setShadow(false);
            meta.setBrightness(15, 15);
            meta.setTranslation(new Vec(0, -0.09 * 0.5, 0));
            meta.setScale(new Vec(0.09, 0.09, 0.09));
        });

        this.glow = !keeps ? null : this.spawn(instance, EntityType.BLOCK_DISPLAY, camera, entity -> {
            BlockDisplayMeta meta = (BlockDisplayMeta) entity.getEntityMeta();
            meta.setBlockState(Block.STONE);
            meta.setScale(new Vec(0.001, 0.001, 0.001));
            meta.setHasGlowingEffect(true);
        });
    }

    int pointerId() {
        return this.pointer.getEntityId();
    }

    int targetId() {
        return this.target.getEntityId();
    }

    /**
     * Shows the viewer the pointer, the click target and the notice.
     */
    void showPointer() {
        this.target.addViewer(this.viewer);
        this.pointer.addViewer(this.viewer);
        if (this.notice != null) this.notice.addViewer(this.viewer);
        this.hint = -1;
    }

    /**
     * Shows the viewer an overlay's glowing switch.
     */
    void showGlow() {
        if (this.glow != null) this.glow.addViewer(this.viewer);
    }

    /**
     * Two ticks after the pointer reached the client, changes its glow colour, which it never shows, so Lunar's Turbo
     * Entity Mode never bakes it (see the class's description).
     */
    void keepOutOfTurbo() {
        this.pointer.scheduler().buildTask(() -> ((AbstractDisplayMeta) this.pointer.getEntityMeta()).setGlowColorOverride(0xFFFFFE))
                .delay(net.minestom.server.timer.TaskSchedule.tick(2))
                .schedule();
    }

    /**
     * Draws the pointer as [shape], [size] canvas pixels tall, coloured to say the view's [cols] × [rows]. Its hot pixel
     * goes on the entity's origin: the line is centred on the glyph's advance, and its top is 10 glyph pixels above it.
     */
    void shape(Pointer shape, int size, int cols, int rows) {
        if (shape == this.shownShape) return;
        this.shownShape = shape;

        float scale = (float) (size / 128.0 / (16 * GLYPH_PX));
        TextDisplayMeta meta = (TextDisplayMeta) this.pointer.getEntityMeta();
        meta.setTranslation(new Vec((shape.advance() / 2f - shape.hotX) * GLYPH_PX * scale, (TOP_Y + shape.hotY) * GLYPH_PX * scale, 0));
        meta.setScale(new Vec(scale, scale, scale));

        TextColor color = TextColor.color(Shaders.clientPointerRgb(cols, rows));
        Component glyph = Component.text(String.valueOf(shape.glyph)).font(POINTER_FONT).color(color);
        meta.setText(shape == Pointer.HIDDEN ? Component.empty() : glyph);
    }

    /**
     * Tells the pointer's shader which way the player really faces, as [turn] (degrees from the picture's centre) to
     * within a sector, whenever that changes: one metadata packet to the viewer alone, not a change to the entity.
     */
    void turnHint(double turn) {
        int now = Shaders.turnHint(turn);
        if (now == this.hint) return;

        this.hint = now;
        MetadataHolder metadata = new MetadataHolder(changes -> {});
        new TextDisplayMeta(null, metadata).setTextOpacity((byte) now);
        this.viewer.sendPacket(new EntityMetaDataPacket(this.pointer.getEntityId(), metadata.getEntries()));
    }

    /**
     * Takes every entity away.
     */
    void remove() {
        for (Entity entity : this.all) entity.remove();
    }

    private Entity spawn(@Nullable Instance instance, EntityType type, Pos at, java.util.function.Consumer<Entity> setUp) {
        Entity entity = new Entity(type);
        entity.setNoGravity(true);
        entity.setAutoViewable(false);
        entity.setSynchronizationTicks(Integer.MAX_VALUE);
        entity.synchronizeNextTick();
        setUp.accept(entity);
        if (instance != null) entity.setInstance(instance, at).join();
        this.all.add(entity);
        return entity;
    }
}
