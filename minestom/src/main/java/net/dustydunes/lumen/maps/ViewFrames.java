package net.dustydunes.lumen.maps;

import net.dustydunes.lumen.send.MinestomWire;
import net.dustydunes.lumen.send.Wire;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.ServerPacket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A view's frames, which only its one viewer's client ever holds, all in the camera's block ({@link FrameStack}): their
 * client places each map in the window by what it carries (Canvas.Encoding.HI_TILED), so where its frame hangs does not
 * matter, only that no turn of the camera culls it.
 *
 * <p>Real frames, even hidden from everybody else, cost the server every tick for every player near them: upstream
 * measured 50 players seated side by side taking the tick from 4 ms to 116 ms. These cost nothing per tick.
 *
 * <p>Only the tiles the wall sends ({@link MapWall#sends}) get frames, once their maps are on their way: an overlay's
 * panel that grows gets frames for its new tiles later. A frame on the client costs it a draw call every frame, even one
 * whose quad the shader throws away, so hover layers' frames come and go ({@link #only}).
 */
public final class ViewFrames {

    private final MapWall wall;

    private final Player owner;

    private final FrameStack stack;

    private final MinestomWire wire;

    private boolean[] framed;

    private int signatureFrame = -1;

    private boolean shown;

    public ViewFrames(MapWall wall, Player owner, FrameStack stack, MinestomWire wire) {
        this.wall = wall;
        this.owner = owner;
        this.stack = stack;
        this.wire = wire;
        this.wall.giveIds();
        this.framed = new boolean[wall.tiles()];
    }

    /**
     * Brings the owner the frames of every tile the wall sends that they have not been shown yet, after [first], all in
     * one bundle so the client handles them together.
     *
     * @return whether any frame was shown.
     */
    public boolean show(List<ServerPacket> first) {
        List<ServerPacket> out = new ArrayList<>(first);
        boolean any = false;
        for (int t = 0; t < this.framed.length; t++) {
            if (this.framed[t] || !this.wall.sends(t)) continue;

            this.framed[t] = true;
            any = true;
            out.addAll(this.appear(t));
        }

        this.send(out);
        return any;
    }

    /**
     * Whether every tile the wall sends has its frame on the owner's client.
     */
    public boolean allShown() {
        for (int t = 0; t < this.framed.length; t++) if (this.wall.sends(t) && !this.framed[t]) return false;
        return true;
    }

    /**
     * Brings the owner the frames of exactly the tiles [tiles] says, in one bundle: the missing ones appear, the rest go.
     * Each map must have reached the client before its frame does, or the frame shows the map item.
     */
    public void only(boolean[] tiles) {
        List<ServerPacket> out = new ArrayList<>();
        int[] gone = new int[this.framed.length];
        int count = 0;
        for (int t = 0; t < this.framed.length; t++) {
            boolean want = t < tiles.length && tiles[t];
            if (want == this.framed[t]) continue;

            this.framed[t] = want;
            if (want) out.addAll(this.appear(t));
            else gone[count++] = this.wall.entityId(t);
        }

        if (count > 0) out.addFirst(FramePackets.remove(Arrays.copyOf(gone, count)));
        this.send(out);
    }

    /**
     * Brings the owner an overlay's signature frame, which shows the map after the tiles' ({@link #signatureMapId}).
     */
    public void showSignature() {
        if (this.signatureFrame < 0) this.signatureFrame = Entity.generateId();

        List<ServerPacket> frame = FramePackets.appear(this.signatureFrame, this.stack.x(), this.stack.y(), this.stack.z(), this.stack.face(), this.signatureMapId());
        this.send(new ArrayList<>(frame));
    }

    /**
     * The map an overlay's signature frame shows: one past the tiles', in the views' own range of ids.
     */
    public int signatureMapId() {
        return this.wall.mapId(this.wall.tiles());
    }

    /**
     * Takes every frame off the owner's client.
     */
    public void remove() {
        if (!this.shown || !this.owner.isOnline()) return;

        int[] ids = new int[this.wall.tiles() + (this.signatureFrame >= 0 ? 1 : 0)];
        for (int t = 0; t < this.wall.tiles(); t++) ids[t] = this.wall.entityId(t);
        if (this.signatureFrame >= 0) ids[ids.length - 1] = this.signatureFrame;

        this.wire.send(this.owner, List.of(FramePackets.remove(ids)), false);
        this.shown = false;
    }

    /**
     * A frame for [tile], showing the map the sender has pointed that tile at on the owner's client, or its own.
     */
    private List<ServerPacket> appear(int tile) {
        Wire.Frames frames = this.wire.frames(this.owner.getUuid());
        int[] pointing = frames == null ? null : frames.pointing(this.wall);
        int map = pointing != null && pointing.length == this.framed.length ? pointing[tile] : this.wall.mapId(tile);
        return FramePackets.appear(this.wall.entityId(tile), this.stack.x(), this.stack.y(), this.stack.z(), this.stack.face(), map);
    }

    private void send(List<ServerPacket> packets) {
        if (packets.isEmpty()) return;

        this.wire.send(this.owner, packets, true);
        this.shown = true;
    }
}
