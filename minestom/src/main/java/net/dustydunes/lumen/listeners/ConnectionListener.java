package net.dustydunes.lumen.listeners;

import lombok.RequiredArgsConstructor;
import net.dustydunes.lumen.delivery.PackDelivery;
import net.dustydunes.lumen.send.MapSender;
import net.dustydunes.lumen.send.MinestomWire;
import net.dustydunes.lumen.walls.Walls;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerResourcePackStatusEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.network.packet.client.common.ClientPongPacket;

/**
 * A player's connection as Lumen follows it: pongs answering Lumen's pings, the pack's status, a client that drops its
 * entities, and leaving.
 *
 * <p>A client keeps every map's colours for as long as its connection lasts, whatever instance it goes to, so only
 * leaving (and the pack changing what the maps mean) makes the sender start over. Joining another instance or respawning
 * drops the client's entities, frames included, so those come again once the player is in range.
 */
@RequiredArgsConstructor
public final class ConnectionListener {

    private final MinestomWire wire;

    private final MapSender sender;

    private final Walls walls;

    private final PackDelivery pack;

    public void register(EventNode<Event> node) {
        node.addListener(PlayerPacketEvent.class, this::onPacket);
        node.addListener(PlayerResourcePackStatusEvent.class, this::onPack);
        node.addListener(PlayerSpawnEvent.class, event -> this.walls.dropped(event.getPlayer()));
        node.addListener(PlayerDisconnectEvent.class, this::onLeave);
    }

    private void onPacket(PlayerPacketEvent event) {
        if (event.getPacket() instanceof ClientPongPacket pong) this.wire.answered(event.getPlayer(), pong.id());
    }

    private void onPack(PlayerResourcePackStatusEvent event) {
        if (this.pack.status(event.getPlayer(), event.getPackUuid(), event.getStatus())) this.sender.reset(event.getPlayer().getUuid());
    }

    private void onLeave(PlayerDisconnectEvent event) {
        this.walls.quit(event.getPlayer());
        this.wire.left(event.getPlayer());
        this.pack.left(event.getPlayer());
        this.sender.reset(event.getPlayer().getUuid());
    }
}
