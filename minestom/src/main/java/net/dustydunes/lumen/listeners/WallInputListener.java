package net.dustydunes.lumen.listeners;

import lombok.RequiredArgsConstructor;
import net.dustydunes.lumen.walls.Walls;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.player.PlayerChangeHeldSlotEvent;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerStartDiggingEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.network.packet.client.play.ClientInteractEntityPacket;

/**
 * What players do to walls: clicks, the scroll wheel, and the blocks behind a wall, which a player aiming at it must not
 * break or use. Runs on the acting player's tick thread.
 *
 * <p>A left click is the arm's swing, which Minestom reports before every swing, from the 26.3 client's punch packet as
 * well as after an interaction. A right click on a frame reaches the server as a click on an entity it has never heard
 * of (the frames exist on clients only), so Minestom has no event for it and it is read from the packet, before
 * Minestom's own handler finds no such entity and drops it.
 */
@RequiredArgsConstructor
public final class WallInputListener {

    private final Walls walls;

    public void register(EventNode<Event> node) {
        node.addListener(PlayerHandAnimationEvent.class, this::onSwing);
        node.addListener(PlayerPacketEvent.class, this::onPacket);
        node.addListener(PlayerBlockInteractEvent.class, this::onBlockUse);
        node.addListener(PlayerUseItemEvent.class, this::onItemUse);
        node.addListener(PlayerStartDiggingEvent.class, this::onDig);
        node.addListener(PlayerBlockBreakEvent.class, this::onBreak);
        node.addListener(PlayerChangeHeldSlotEvent.class, this::onScroll);
    }

    private void onSwing(PlayerHandAnimationEvent event) {
        if (event.getHand() == PlayerHand.MAIN) this.walls.swung(event.getPlayer());
    }

    private void onPacket(PlayerPacketEvent event) {
        if (!(event.getPacket() instanceof ClientInteractEntityPacket interact) || interact.hand() != PlayerHand.MAIN) return;

        this.walls.usedFrame(event.getPlayer(), interact.targetId());
    }

    private void onBlockUse(PlayerBlockInteractEvent event) {
        if (event.getHand() != PlayerHand.MAIN || !this.walls.used(event.getPlayer())) return;

        event.setCancelled(true);
        event.setBlockingItemUse(true);
    }

    private void onItemUse(PlayerUseItemEvent event) {
        if (event.getHand() == PlayerHand.MAIN && this.walls.used(event.getPlayer())) event.setCancelled(true);
    }

    private void onDig(PlayerStartDiggingEvent event) {
        if (this.walls.aiming(event.getPlayer())) event.setCancelled(true);
    }

    private void onBreak(PlayerBlockBreakEvent event) {
        if (this.walls.aiming(event.getPlayer())) event.setCancelled(true);
    }

    private void onScroll(PlayerChangeHeldSlotEvent event) {
        int delta = Math.floorMod(event.getNewSlot() - event.getOldSlot() + 4, 9) - 4;
        if (this.walls.scrolled(event.getPlayer(), delta)) event.setCancelled(true);
    }
}
