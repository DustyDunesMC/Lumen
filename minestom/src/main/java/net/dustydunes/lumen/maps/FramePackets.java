package net.dustydunes.lumen.maps;

import lombok.experimental.UtilityClass;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.MetadataHolder;
import net.minestom.server.entity.metadata.other.GlowItemFrameMeta;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.BundlePacket;
import net.minestom.server.network.packet.server.play.DestroyEntitiesPacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import net.minestom.server.utils.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The packets that bring map frames and map pictures to one client. The frames exist on clients only, never as server
 * entities, so these are all there is of them: an invisible, silent glow item frame holding a filled map, made as the
 * game's tracker would send a real one (its add packet, then its data). Map ids Lumen uses have no saved data, so the
 * game never sends anything for them and every pixel a client shows comes from {@link #patch}.
 */
@UtilityClass
public class FramePackets {

    /**
     * The add and data packets of a frame hanging in block (x, y, z) on its [direction] side, showing map [mapId].
     */
    public List<ServerPacket> appear(int entityId, int x, int y, int z, Direction direction, int mapId) {
        MetadataHolder metadata = new MetadataHolder(changes -> {});
        GlowItemFrameMeta meta = new GlowItemFrameMeta(null, metadata);
        meta.setInvisible(true);
        meta.setSilent(true);
        meta.setDirection(direction);
        meta.setItem(map(mapId));

        UUID uuid = new UUID(ThreadLocalRandom.current().nextLong(), ThreadLocalRandom.current().nextLong());
        SpawnEntityPacket add = new SpawnEntityPacket(entityId, uuid, EntityType.GLOW_ITEM_FRAME, new Pos(x, y, z), 0, direction.ordinal(), Vec.ZERO);
        return List.of(add, new EntityMetaDataPacket(entityId, metadata.getEntries()));
    }

    /**
     * The packet that makes frame [entityId] show map [mapId] instead.
     */
    public ServerPacket shows(int entityId, int mapId) {
        MetadataHolder metadata = new MetadataHolder(changes -> {});
        new GlowItemFrameMeta(null, metadata).setItem(map(mapId));
        return new EntityMetaDataPacket(entityId, metadata.getEntries());
    }

    /**
     * The packet that takes the frames [entityIds] off a client.
     */
    public ServerPacket remove(int[] entityIds) {
        List<Integer> ids = new ArrayList<>(entityIds.length);
        for (int id : entityIds) ids.add(id);
        return new DestroyEntitiesPacket(ids);
    }

    /**
     * The packet that brings the [w] × [h] rectangle at (x, y) of map [mapId] to [colors]: locked, at scale 0, with no
     * markers.
     */
    public ServerPacket patch(int mapId, int x, int y, int w, int h, byte[] colors) {
        MapDataPacket.ColorContent content = new MapDataPacket.ColorContent((byte) w, (byte) h, (byte) x, (byte) y, colors);
        return new MapDataPacket(mapId, (byte) 0, true, false, List.of(), content);
    }

    /**
     * [packets] between two bundle delimiters, which the client applies in one go between two frames. A client takes
     * at most 4096 packets in one bundle, so more are split into several.
     */
    public List<SendablePacket> bundled(List<? extends SendablePacket> packets) {
        List<SendablePacket> out = new ArrayList<>(packets.size() + 2);
        for (int from = 0; from < packets.size(); from += 4000) {
            int to = Math.min(packets.size(), from + 4000);
            out.add(new BundlePacket());
            out.addAll(packets.subList(from, to));
            out.add(new BundlePacket());
        }
        return out;
    }

    private static ItemStack map(int mapId) {
        return ItemStack.of(Material.FILLED_MAP).with(DataComponents.MAP_ID, mapId);
    }
}
