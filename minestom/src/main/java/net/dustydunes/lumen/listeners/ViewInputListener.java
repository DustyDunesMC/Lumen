package net.dustydunes.lumen.listeners;

import lombok.RequiredArgsConstructor;
import net.dustydunes.lumen.input.Key;
import net.dustydunes.lumen.view.CloseReason;
import net.dustydunes.lumen.views.Views;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.entity.EntityDamageEvent;
import net.minestom.server.event.entity.EntityTeleportEvent;
import net.minestom.server.event.entity.EntityVelocityEvent;
import net.minestom.server.event.inventory.InventoryPreClickEvent;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.player.PlayerChangeHeldSlotEvent;
import net.minestom.server.event.player.PlayerChatEvent;
import net.minestom.server.event.player.PlayerDeathEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerEntityInteractEvent;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.event.player.PlayerInputEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.event.player.PlayerSwapItemEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.network.packet.client.play.ClientAttackPacket;
import net.minestom.server.network.packet.client.play.ClientHeldItemChangePacket;
import net.minestom.server.network.packet.client.play.ClientInteractEntityPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerBlockPlacementPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionAndRotationPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerRotationPacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.client.play.ClientSpectatorActionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.server.network.packet.client.play.ClientTickEndPacket;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * What a seated player does, and what happens to them, read for their view. Runs on the player's tick thread, under
 * Lumen's lock.
 *
 * <p>Packets come first: each rotation, the teleport to the seat taken, every click and wheel step (which the client
 * sends before the same tick's rotation, so the rotation after it says where the pointer was), the end of each client
 * tick, and the drop key, which the client sends whatever their hand holds. Then events: sneaking gets them up; the
 * movement keys, jump and sprint are keys; the wheel scrolls and the number keys press, and the hotbar snaps back;
 * the swap-hands key presses; a spectator's attack, which is what their client takes itself for (see {@code PlayerHold}), or
 * their arm's swing is a left click, and a use of the view's click target a right one.
 * Nothing they do while seated breaks or uses a block, drops an item, moves an item in their inventory or reaches chat.
 * Suffocating, cramming and falling do not hurt them; any other harm gets them up to deal with it. A push moves them by
 * nothing, and a teleport, a death or joining another instance closes the view.
 */
@RequiredArgsConstructor
public final class ViewInputListener {

    private final ReentrantLock lock;

    private final Views views;

    public void register(EventNode<Event> node) {
        node.addListener(PlayerPacketEvent.class, event -> this.locked(() -> this.onPacket(event.getPlayer(), event.getPacket())));
        node.addListener(PlayerInputEvent.class, event -> this.locked(() -> this.onInput(event)));
        node.addListener(PlayerChangeHeldSlotEvent.class, event -> this.locked(() -> this.onHotbar(event)));
        node.addListener(PlayerSwapItemEvent.class, event -> this.locked(() -> this.onSwap(event)));
        node.addListener(PlayerHandAnimationEvent.class, event -> this.locked(() -> this.onSwing(event)));
        node.addListener(PlayerEntityInteractEvent.class, event -> this.locked(() -> this.onUse(event)));
        node.addListener(PlayerBlockInteractEvent.class, event -> this.ifSeated(event.getPlayer(), () -> event.setCancelled(true)));
        node.addListener(PlayerUseItemEvent.class, event -> this.ifSeated(event.getPlayer(), () -> event.setCancelled(true)));
        node.addListener(ItemDropEvent.class, event -> this.ifSeated(event.getPlayer(), () -> event.setCancelled(true)));
        node.addListener(InventoryPreClickEvent.class, event -> this.ifSeated(event.getPlayer(), () -> event.setCancelled(true)));
        node.addListener(PlayerChatEvent.class, event -> this.locked(() -> this.onChat(event)));
        node.addListener(EntityDamageEvent.class, event -> this.locked(() -> this.onDamage(event)));
        node.addListener(EntityVelocityEvent.class, event -> this.onPush(event));
        node.addListener(EntityTeleportEvent.class, event -> this.locked(() -> this.onTeleport(event)));
        node.addListener(PlayerSpawnEvent.class, event -> this.locked(() -> this.onSpawn(event)));
        node.addListener(PlayerDeathEvent.class, event -> this.locked(() -> this.views.close(event.getPlayer(), CloseReason.INTERRUPTED)));
        node.addListener(PlayerDisconnectEvent.class, event -> this.locked(() -> this.views.quit(event.getPlayer())));
    }

    private void onPacket(Player player, ClientPacket packet) {
        switch (packet) {
            case ClientPlayerRotationPacket rotation -> this.views.turned(player, rotation.yaw(), rotation.pitch());
            case ClientPlayerPositionAndRotationPacket move -> this.views.turned(player, move.position().yaw(), move.position().pitch());
            case ClientTeleportConfirmPacket confirm -> this.views.teleported(player);
            case ClientTickEndPacket end -> this.views.tickEnded(player);
            case ClientPlayerActionPacket action -> this.onAction(player, action);
            case ClientPunchPacket punch -> this.views.clicked(player);
            case ClientAttackPacket attack -> this.views.clicked(player);
            case ClientSpectatorActionPacket attack -> this.onSpectatorAttack(player);
            case ClientInteractEntityPacket interact -> this.views.clicked(player);
            case ClientUseItemPacket use -> this.views.clicked(player);
            case ClientPlayerBlockPlacementPacket place -> this.views.clicked(player);
            case ClientHeldItemChangePacket slot -> this.views.clicked(player);
            default -> {
            }
        }
    }

    private void onSpectatorAttack(Player player) {
        this.views.clicked(player);
        this.views.swung(player);
    }

    private void onAction(Player player, ClientPlayerActionPacket action) {
        ClientPlayerActionPacket.Status status = action.status();
        if (status == ClientPlayerActionPacket.Status.DROP_ITEM || status == ClientPlayerActionPacket.Status.DROP_ITEM_STACK) this.views.pressed(player, Key.DROP);
    }

    private void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        if (!this.views.seated(player)) return;

        if (event.isHoldingShiftKey()) {
            this.views.close(player, CloseReason.PLAYER);
            return;
        }

        Map<Key, Boolean> keys = new EnumMap<>(Key.class);
        keys.put(Key.UP, event.isHoldingForwardKey());
        keys.put(Key.DOWN, event.isHoldingBackwardKey());
        keys.put(Key.LEFT, event.isHoldingLeftKey());
        keys.put(Key.RIGHT, event.isHoldingRightKey());
        keys.put(Key.JUMP, event.isHoldingJumpKey());
        keys.put(Key.SPRINT, event.isHoldingSprintKey());
        this.views.keys(player, keys);
    }

    private void onHotbar(PlayerChangeHeldSlotEvent event) {
        if (!this.views.seated(event.getPlayer())) return;

        event.setCancelled(true);
        int delta = Math.floorMod(event.getNewSlot() - event.getOldSlot() + 4, 9) - 4;
        this.views.hotbar(event.getPlayer(), delta, event.getNewSlot());
    }

    private void onSwap(PlayerSwapItemEvent event) {
        if (!this.views.seated(event.getPlayer())) return;

        event.setCancelled(true);
        this.views.pressed(event.getPlayer(), Key.SWAP_HANDS);
    }

    private void onSwing(PlayerHandAnimationEvent event) {
        if (event.getHand() == PlayerHand.MAIN) this.views.swung(event.getPlayer());
    }

    private void onUse(PlayerEntityInteractEvent event) {
        if (event.getHand() == PlayerHand.MAIN) this.views.used(event.getPlayer(), event.getTarget().getEntityId());
    }

    private void onChat(PlayerChatEvent event) {
        if (!this.views.seated(event.getPlayer())) return;

        event.setCancelled(true);
        this.views.chatted(event.getPlayer(), event.getRawMessage());
    }

    private void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !this.views.seated(player)) return;

        var type = event.getDamage().getType();
        if (type.equals(DamageType.IN_WALL) || type.equals(DamageType.CRAMMING) || type.equals(DamageType.FALL)) event.setCancelled(true);
        else this.views.close(player, CloseReason.INTERRUPTED);
    }

    private void onPush(EntityVelocityEvent event) {
        if (event.getEntity() instanceof Player player && this.views.seated(player)) event.setVelocity(Vec.ZERO);
    }

    private void onTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        this.views.serverTurned(player);
        if (this.views.sendsAway(player, event.getNewPosition())) this.views.close(player, CloseReason.INTERRUPTED);
    }

    private void onSpawn(PlayerSpawnEvent event) {
        this.views.serverTurned(event.getPlayer());
        if (!event.isFirstSpawn()) this.views.close(event.getPlayer(), CloseReason.INTERRUPTED);
    }

    private void ifSeated(Player player, Runnable then) {
        if (this.views.seated(player)) then.run();
    }

    private void locked(Runnable work) {
        this.lock.lock();
        try {
            work.run();
        } finally {
            this.lock.unlock();
        }
    }
}
