package net.dustydunes.lumen;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.delivery.PackServerOptions;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.pack.ResourcePack;
import net.dustydunes.lumen.pack.Shaders;
import net.dustydunes.lumen.view.CloseReason;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;
import net.dustydunes.lumen.view.ViewOptions;
import net.kyori.adventure.resource.ResourcePackStatus;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.RelativeFlags;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerGameModeChangeEvent;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerResourcePackStatusEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.common.ClientPongPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerRotationPacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.client.play.ClientSpectatorActionPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.server.network.packet.client.play.ClientTickEndPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.play.ChangeGameStatePacket;
import net.minestom.server.network.packet.server.play.EntityPositionSyncPacket;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import net.minestom.server.potion.PotionEffect;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
class LumenViewsTest {

    private static final Pos STANDING = new Pos(0.5, 42, 0.5, 180, 0);

    @Test
    void aPlayerWithoutThePackIsRefusedAndKeepsStanding(Env env) {
        try (Lumen lumen = lumen()) {
            Player player = env.createConnection().connect(env.createFlatInstance(), STANDING);

            assertThrows(IllegalStateException.class, () -> lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT));
            assertEquals(GameMode.SURVIVAL, player.getGameMode());
            assertNull(lumen.viewOf(player));
        }
    }

    @Test
    void aViewSeatsThePlayerOnAFlaggedSpotOnceItsPictureIsOut(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            Collector<SpawnEntityPacket> spawned = connection.trackIncoming(SpawnEntityPacket.class);
            Collector<PlayerPositionAndLookPacket> teleports = connection.trackIncoming(PlayerPositionAndLookPacket.class);

            View view = lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            awaitShown(env, view);

            PlayerPositionAndLookPacket seat = teleports.collect().getLast();
            assertEquals(0, seat.flags() & RelativeFlags.DELTA_COORD, "the seat stops the client dead, or its velocity carries the eye off the flag");
            assertEquals(Vec.ZERO, seat.delta());
            Pos eye = player.getPosition().add(0, 1.62, 0);
            assertTrue(flagged(eye.x()) || flagged(eye.z()), "the eye is on the flag along the picture's axis: " + eye);
            assertEquals(GameMode.ADVENTURE, player.getGameMode());
            assertTrue(player.isFlying());
            assertFalse(player.isAllowFlying());
            assertEquals(0, player.getFlyingSpeed());
            assertEquals(0, player.getAttribute(Attribute.CAMERA_DISTANCE).getValue(), 1e-9, "F5 cannot pull the camera off the flag");
            assertTrue(player.getEffect(PotionEffect.INVISIBILITY) != null);
            assertTrue(player.isInvisible(), "the invisible flag is what makes the client leave out the first-person arm");
            long frames = spawned.collect().stream().filter(packet -> packet.type() == net.minestom.server.entity.EntityType.GLOW_ITEM_FRAME).count();
            assertEquals(12, frames, "a frame a tile, in the camera's block");
        }
    }

    @Test
    void aViewsStillEntitiesAreNotResyncedWhileItIsOpen(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            loadPack(player);

            View view = lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            awaitShown(env, view);
            env.tick();
            Collector<EntityPositionSyncPacket> synced = connection.trackIncoming(EntityPositionSyncPacket.class);
            for (int tick = 0; tick < 60; tick++) env.tick();

            assertTrue(synced.collect().isEmpty(), "Minestom's once-a-second resync never reaches the pointer, target or switch");
        }
    }

    @Test
    void aSeatedPlayersClientSeesAnEmptyInventoryAndGetsItBackOnClose(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            player.getInventory().setItemStack(0, ItemStack.of(Material.DIAMOND_SWORD));
            loadPack(player);
            Collector<WindowItemsPacket> inventories = connection.trackIncoming(WindowItemsPacket.class);

            View view = lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            awaitShown(env, view);
            lumen.closeView(player);

            List<WindowItemsPacket> sent = inventories.collect();
            assertTrue(sent.getFirst().items().stream().allMatch(ItemStack::isAir), "seated, the hand holds nothing the client can draw");
            assertEquals(Material.DIAMOND_SWORD, sent.getLast().items().get(36).material(), "the real hotbar comes back");
            assertEquals(Material.DIAMOND_SWORD, player.getInventory().getItemStack(0).material(), "the server never lost it");
            assertFalse(player.isInvisible());
        }
    }

    @Test
    void aSeatedPlayersClientDrawsNoHudUntilTheyGetUp(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            loadPack(player);

            Collector<ChangeGameStatePacket> seated = connection.trackIncoming(ChangeGameStatePacket.class);
            View view = lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            awaitShown(env, view);
            env.tickWhile(() -> !player.isFlying(), Duration.ofSeconds(10));

            assertEquals(GameMode.SPECTATOR, lastMode(seated), "a spectator's client leaves out the hotbar, hearts and crosshair");
            assertEquals(GameMode.ADVENTURE, player.getGameMode(), "the player list keeps their wheel and number keys working");

            Collector<ChangeGameStatePacket> up = connection.trackIncoming(ChangeGameStatePacket.class);
            lumen.closeView(player);
            assertEquals(GameMode.SURVIVAL, lastMode(up));
        }
    }

    @Test
    void closingGivesTheHudBackWhenAListenerKeepsTheirMode(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            View view = lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            awaitShown(env, view);
            env.tickWhile(() -> !player.isFlying(), Duration.ofSeconds(10));

            env.process().eventHandler().addListener(PlayerGameModeChangeEvent.class, event -> event.setCancelled(true));

            Collector<ChangeGameStatePacket> up = connection.trackIncoming(ChangeGameStatePacket.class);
            lumen.closeView(player);
            assertEquals(GameMode.ADVENTURE, lastMode(up));
        }
    }

    @Test
    void closingPutsThePlayerBackExactly(Env env) {
        try (Lumen lumen = lumen()) {
            Player player = env.createConnection().connect(env.createFlatInstance(), STANDING);
            player.setGameMode(GameMode.CREATIVE);
            player.setFlying(true);
            loadPack(player);
            Pos before = player.getPosition();
            double walking = player.getAttribute(Attribute.MOVEMENT_SPEED).getValue();
            Recording content = new Recording(lumen.canvas(4, 3));

            View view = lumen.openView(player, content, ViewOptions.DEFAULT);
            awaitShown(env, view);
            lumen.closeView(player);

            assertEquals(before, player.getPosition());
            assertEquals(GameMode.CREATIVE, player.getGameMode());
            assertTrue(player.isFlying(), "they were flying before, and are again");
            assertTrue(player.isAllowFlying());
            assertEquals(walking, player.getAttribute(Attribute.MOVEMENT_SPEED).getValue(), 1e-9);
            assertEquals(4, player.getAttribute(Attribute.CAMERA_DISTANCE).getValue(), 1e-9);
            assertNull(player.getEffect(PotionEffect.INVISIBILITY));
            assertFalse(view.open());
            assertEquals(List.of("closed CLOSED"), content.calls);
        }
    }

    @Test
    void thePointerIsWhereThePlayerLooks(Env env) {
        try (Lumen lumen = lumen()) {
            Player player = env.createConnection().connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            Recording content = new Recording(lumen.canvas(4, 3));
            View view = lumen.openView(player, content, ViewOptions.DEFAULT);
            awaitShown(env, view);
            float straight = player.getPosition().yaw();
            packet(player, new ClientTeleportConfirmPacket(0, player.getPosition()));

            packet(player, new ClientPlayerRotationPacket(straight + 10, 5, (byte) 0));

            assertTrue(view.pointerX() > 256, "turned right of the center: " + view.pointerX());
            assertTrue(view.pointerY() > 192, "looked down from the center: " + view.pointerY());
            assertEquals("pointer " + view.pointerX() + " " + view.pointerY(), content.calls.getLast());
        }
    }

    @Test
    void aClickLandsWhereTheRotationAfterItPutThePointer(Env env) {
        try (Lumen lumen = lumen()) {
            Player player = env.createConnection().connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            Recording content = new Recording(lumen.canvas(4, 3));
            View view = lumen.openView(player, content, ViewOptions.DEFAULT);
            awaitShown(env, view);
            float straight = player.getPosition().yaw();
            packet(player, new ClientTeleportConfirmPacket(0, player.getPosition()));

            packet(player, new ClientPunchPacket());
            EventDispatcher.call(new PlayerHandAnimationEvent(player, PlayerHand.MAIN));
            packet(player, new ClientPlayerRotationPacket(straight - 10, -5, (byte) 0));
            packet(player, new ClientTickEndPacket());

            String click = content.calls.stream().filter(call -> call.startsWith("click")).findFirst().orElseThrow();
            assertEquals("click " + view.pointerX() + " " + view.pointerY() + " LEFT", click);
            assertTrue(view.pointerX() < 256);
        }
    }

    @Test
    void aSpectatorsAttackIsALeftClick(Env env) {
        try (Lumen lumen = lumen()) {
            Player player = env.createConnection().connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            Recording content = new Recording(lumen.canvas(4, 3));
            View view = lumen.openView(player, content, ViewOptions.DEFAULT);
            awaitShown(env, view);
            float straight = player.getPosition().yaw();
            packet(player, new ClientTeleportConfirmPacket(0, player.getPosition()));

            packet(player, new ClientSpectatorActionPacket(null));
            packet(player, new ClientPlayerRotationPacket(straight - 10, -5, (byte) 0));
            packet(player, new ClientTickEndPacket());

            List<String> clicks = content.calls.stream().filter(call -> call.startsWith("click")).toList();
            assertEquals(List.of("click " + view.pointerX() + " " + view.pointerY() + " LEFT"), clicks);
        }
    }

    @Test
    void aPlayerWithNoRoomToBeHeldGetsNoView(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Player player = env.createConnection().connect(instance, STANDING);
            for (int x = -1; x <= 1; x++) {
                for (int y = 41; y <= 46; y++) {
                    for (int z = -1; z <= 1; z++) instance.setBlock(x, y, z, Block.STONE);
                }
            }
            loadPack(player);

            IllegalStateException refused = assertThrows(IllegalStateException.class, () -> lumen.openView(player, new Recording(lumen.canvas(4, 3)), ViewOptions.DEFAULT));

            assertTrue(refused.getMessage().contains("room"));
            assertEquals(GameMode.SURVIVAL, player.getGameMode());
        }
    }

    @Test
    void anOverlayTakesTheWorldBeforeItsPanelComes(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            Collector<PingPacket> pings = connection.trackIncoming(PingPacket.class);
            Collector<MapDataPacket> maps = connection.trackIncoming(MapDataPacket.class);
            Canvas canvas = lumen.canvas(4, 3);
            canvas.transparency(true);

            View view = lumen.openView(player, new Recording(canvas), new ViewOptions(0, true, true));
            env.tick();

            assertFalse(view.shown(), "no panel before the client has answered for the signature");
            int signature = 2_000_000_000 + 512 + 12;
            assertTrue(maps.collect().stream().anyMatch(map -> map.mapId() == signature), "the signature went out with the take");

            for (PingPacket ping : pings.collect()) packet(player, new ClientPongPacket(ping.id()));
            env.tickWhile(() -> !view.shown(), Duration.ofSeconds(5));

            assertTrue(view.shown());
            assertTrue(flagged(player.getPosition().x()) && flagged(player.getPosition().z()), "held where they stood, on the flag on every axis");
        }
    }

    @Test
    void anOverlaysClientIsAskedAgainWhetherItDrewTheWorldItTook(Env env) {
        try (Lumen lumen = lumen()) {
            var connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), STANDING);
            loadPack(player);
            Collector<PingPacket> first = connection.trackIncoming(PingPacket.class);
            Canvas canvas = lumen.canvas(4, 3);
            canvas.transparency(true);

            View view = lumen.openView(player, new Recording(canvas), new ViewOptions(0, true, true));
            List<PingPacket> taken = first.collect();
            Collector<PingPacket> second = connection.trackIncoming(PingPacket.class);
            packet(player, new ClientTickEndPacket());
            for (PingPacket ping : taken) packet(player, new ClientPongPacket(ping.id()));
            assertEquals(List.of(), second.collect(), "a tick from before its answer proves nothing");

            second = connection.trackIncoming(PingPacket.class);
            packet(player, new ClientTickEndPacket());
            packet(player, new ClientTickEndPacket());
            List<PingPacket> drawn = second.collect();
            assertEquals(1, drawn.size(), "asked again, once");

            packet(player, new ClientPongPacket(drawn.getFirst().id()));
            assertFalse(view.shown(), "both pings may have been answered in one burst, before a frame was drawn");

            packet(player, new ClientTickEndPacket());
            awaitShown(env, view);
        }
    }

    private static Lumen lumen() {
        return Lumen.builder().packServer(new PackServerOptions(false, "", 0, "")).build();
    }

    private static boolean flagged(double v) {
        double fraction = v - Math.floor(v);
        double steps = (fraction - Shaders.FLAG_PHASE) / Shaders.FLAG_STEP;
        return Math.abs(steps - Math.round(steps)) < 1e-6;
    }

    private static void loadPack(Player player) {
        EventDispatcher.call(new PlayerResourcePackStatusEvent(player, ResourcePack.ID, ResourcePackStatus.SUCCESSFULLY_LOADED));
    }

    private static void packet(Player player, net.minestom.server.network.packet.client.ClientPacket packet) {
        EventDispatcher.call(new PlayerPacketEvent(player, packet));
    }

    private static GameMode lastMode(Collector<ChangeGameStatePacket> packets) {
        List<ChangeGameStatePacket> modes = packets.collect().stream().filter(packet -> packet.reason() == ChangeGameStatePacket.Reason.CHANGE_GAMEMODE).toList();

        return GameMode.values()[(int) modes.getLast().value()];
    }

    private static void awaitShown(Env env, View view) {
        env.tickWhile(() -> !view.shown(), Duration.ofSeconds(10));
        assertTrue(view.shown(), "the view was shown");
    }

    private static final class Recording implements ViewContent {

        final List<String> calls = new ArrayList<>();

        private final Canvas canvas;

        Recording(Canvas canvas) {
            this.canvas = canvas;
            BufferedImage image = new BufferedImage(canvas.width(), canvas.height(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, x > 100 && x < 400 && y > 100 && y < 300 ? 0xFF3366AA : 0);
            }
            this.canvas.draw(image, 0, 0);
        }

        @Override
        public Canvas canvas() {
            return this.canvas;
        }

        @Override
        public void pointer(View view, int x, int y) {
            this.calls.add("pointer " + x + " " + y);
        }

        @Override
        public void click(View view, int x, int y, Click click) {
            this.calls.add("click " + x + " " + y + " " + click);
        }

        @Override
        public void closed(View view, CloseReason reason) {
            this.calls.add("closed " + reason);
        }
    }
}
