package net.dustydunes.lumen.views;

import net.kyori.adventure.key.Key;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.attribute.AttributeInstance;
import net.minestom.server.entity.attribute.AttributeModifier;
import net.minestom.server.entity.attribute.AttributeOperation;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.Weather;
import net.minestom.server.inventory.PlayerInventory;
import net.minestom.server.item.ItemStack;
import net.minestom.server.network.packet.server.play.ChangeGameStatePacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.TimedPotion;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * What a view changes about its player while they sit, kept as it was so closing puts it back exactly: game mode, the
 * abilities and attributes that hold them still, their own invisibility, the weather they see, their hotbar slot, what
 * their client shows of their inventory and who can see them.
 *
 * <p>Invisibility is two things to a client: the effect, and the entity's invisible flag, which is what it reads to leave
 * out the first-person arm ({@code ItemInHandRenderer}: an empty hand is drawn only for a player who is not invisible).
 * Vanilla servers set the flag from the effect; Minestom does not, so both are set here. A held item is drawn whatever
 * the flag, so the client is sent an empty inventory while the player sits, and the real one when they get up: the
 * server keeps the items, and scrolling the hotbar pops up no item's name over the view.
 *
 * <p>The hotbar, hearts, experience bar and crosshair are hidden by the client itself: it draws none of them in spectator
 * mode. A client keeps its own mode twice. The one the game mode packet sets decides what it draws and that a left click
 * is a spectator's; the one in the player list decides what the wheel, the number keys and the drop key do, and whether
 * it passes through blocks. So the packet says spectator while the server and the player list keep adventure mode, and
 * everything but the left click arrives as usual. No shader is needed, so no mod's drawing can break it.
 *
 * <p>Held for a client-placed pointer, nothing they press moves their eye. Their client is told they fly, at a flying
 * speed of nothing, and cannot stop: with their feet in the air a player otherwise moves 0.02 a tick for each movement
 * key whatever their movement speed ({@code Player.getFlyingSpeed}), and flying also turns off crouching (which lowers
 * the eye), swimming, climbing, gliding, water currents, bubble columns, levitation and cobwebs. Then attribute
 * modifiers under one key: jump strength, gravity, step height and camera distance times zero (camera distance is how
 * far F5 pulls the camera back, off the flagged spot), and knockback resistances plus one.
 *
 * <p>Upstream held the server's own state apart from what the client was told. Lumen is the server, so the held state
 * is real, and the player's own is put back on release. Flying widens the client's view by a tenth, and the movement
 * speed against the walking speed narrows or widens it ({@code AbstractClientPlayer.getFieldOfViewModifier}: 1.1 times
 * {@code (movement speed / walking speed + 1) / 2}). So the movement speed is held at {@code 2 / 1.1 - 1} of the walking
 * speed, and the view is the same width held and free: upstream measured a held overlay's kept world taken 9 to 12%
 * zoomed out before that, and a 1.8× zoom pop on release.
 */
final class PlayerHold {

    private static final Key SEATED = Key.key("lumen", "seated");

    private static final double HELD_SPEED_SHARE = 2 / 1.1 - 1;

    private static final List<Attribute> ZEROED = List.of(Attribute.JUMP_STRENGTH, Attribute.GRAVITY, Attribute.STEP_HEIGHT, Attribute.CAMERA_DISTANCE);

    private static final List<Attribute> RESISTED = List.of(Attribute.KNOCKBACK_RESISTANCE, Attribute.EXPLOSION_KNOCKBACK_RESISTANCE);

    private final GameMode gameMode;

    private final boolean flying;

    private final boolean allowFlying;

    private final float flyingSpeed;

    private final @Nullable TimedPotion invisibility;

    private final boolean invisible;

    private final long seatedAt;

    private final SightRules rules;

    private int heldSlot = -1;

    private boolean held;

    PlayerHold(Player player, SightRules rules) {
        this.rules = rules;
        this.gameMode = player.getGameMode();
        this.flying = player.isFlying();
        this.allowFlying = player.isAllowFlying();
        this.flyingSpeed = player.getFlyingSpeed();
        this.invisibility = player.getEffect(PotionEffect.INVISIBILITY);
        this.invisible = player.isInvisible();
        this.seatedAt = player.getAliveTicks();
    }

    /**
     * Seats [player]: adventure mode, no HUD, invisible (which also hides their first-person arm), clear weather for them alone
     * (rain and snow are drawn between the camera and the picture), and hidden from every other player.
     */
    void seat(Player player) {
        player.setGameMode(GameMode.ADVENTURE);
        showMode(player, GameMode.SPECTATOR);
        player.addEffect(new Potion(PotionEffect.INVISIBILITY, 0, Potion.INFINITE_DURATION, 0));
        player.setInvisible(true);
        player.sendPacket(new WindowItemsPacket(0, 0, Collections.nCopies(PlayerInventory.INVENTORY_SIZE, ItemStack.AIR), ItemStack.AIR));
        player.sendPackets(Weather.CLEAR.createIsRainingPacket(), Weather.CLEAR.createRainLevelPacket(), Weather.CLEAR.createThunderLevelPacket());
        this.rules.change(() -> player.updateViewableRule(other -> false));
    }

    /**
     * Holds [player] still where they are (see the class's description).
     */
    void hold(Player player) {
        this.held = true;
        removeModifiers(player);
        for (Attribute zeroed : ZEROED) player.getAttribute(zeroed).addModifier(new AttributeModifier(SEATED, -1, AttributeOperation.ADD_MULTIPLIED_TOTAL));
        for (Attribute resisted : RESISTED) player.getAttribute(resisted).addModifier(new AttributeModifier(SEATED, 1, AttributeOperation.ADD_VALUE));

        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        double free = speed.getValue();
        double heldSpeed = player.getFieldViewModifier() * HELD_SPEED_SHARE;
        if (free > 0) speed.addModifier(new AttributeModifier(SEATED, heldSpeed / free - 1, AttributeOperation.ADD_MULTIPLIED_TOTAL));

        player.setFlyingWithElytra(false);
        player.setAllowFlying(false);
        player.setFlying(true);
        player.setFlyingSpeed(0);
    }

    /**
     * Rests [player]'s hotbar on [slot], remembering the slot they held.
     */
    void restSlot(Player player, int slot) {
        if (this.heldSlot < 0) this.heldSlot = player.getHeldSlot();
        player.setHeldItemSlot((byte) slot);
    }

    /**
     * Puts back everything {@link #seat} and {@link #hold} changed, whether or not they ran: safe on every way out. Their
     * own invisibility comes back with what is left of its time, as sitting does not stop its clock. Their client is told its
     * mode apart from the change, which a host's listener can cancel, so nobody is left without a HUD.
     */
    void release(Player player) {
        removeModifiers(player);
        player.setGameMode(this.gameMode);
        showMode(player, player.getGameMode());
        player.setAllowFlying(this.allowFlying);
        player.setFlying(this.flying);
        player.setFlyingSpeed(this.flyingSpeed);

        player.removeEffect(PotionEffect.INVISIBILITY);
        TimedPotion own = this.invisibility;
        if (own != null) {
            Potion potion = own.potion();
            int left = potion.duration() == Potion.INFINITE_DURATION ? Potion.INFINITE_DURATION : (int) (potion.duration() - (player.getAliveTicks() - this.seatedAt));
            if (potion.duration() == Potion.INFINITE_DURATION || left > 0) player.addEffect(new Potion(potion.effect(), potion.amplifier(), left, potion.flags()));
        }

        player.setInvisible(this.invisible);
        player.getInventory().update(player);

        Instance instance = player.getInstance();
        Weather weather = instance == null ? Weather.CLEAR : instance.getWeather();
        player.sendPackets(weather.createIsRainingPacket(), weather.createRainLevelPacket(), weather.createThunderLevelPacket());

        if (this.heldSlot >= 0) player.setHeldItemSlot((byte) this.heldSlot);
        this.rules.change(() -> player.updateViewableRule(null));
        this.held = false;
    }

    boolean held() {
        return this.held;
    }

    private static void showMode(Player player, GameMode mode) {
        player.sendPacket(new ChangeGameStatePacket(ChangeGameStatePacket.Reason.CHANGE_GAMEMODE, mode.ordinal()));
    }

    private static void removeModifiers(Player player) {
        player.getAttribute(Attribute.MOVEMENT_SPEED).removeModifier(SEATED);
        for (Attribute zeroed : ZEROED) player.getAttribute(zeroed).removeModifier(SEATED);
        for (Attribute resisted : RESISTED) player.getAttribute(resisted).removeModifier(SEATED);
    }
}
