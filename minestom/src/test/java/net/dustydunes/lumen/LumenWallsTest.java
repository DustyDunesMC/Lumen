package net.dustydunes.lumen;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.delivery.PackServerOptions;
import net.dustydunes.lumen.input.Click;
import net.dustydunes.lumen.pack.ResourcePack;
import net.dustydunes.lumen.wall.Wall;
import net.dustydunes.lumen.wall.WallContent;
import net.kyori.adventure.resource.ResourcePackStatus;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerChangeHeldSlotEvent;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerResourcePackStatusEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.packet.client.play.ClientInteractEntityPacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.play.DestroyEntitiesPacket;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
class LumenWallsTest {

    private static final BlockVec TOP_LEFT = new BlockVec(10, 45, 10);

    private static final int COLS = 4;

    private static final int ROWS = 3;

    @Test
    void aPlayerWithThePackGetsTheMapsAndThenTheFrames(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Recording content = new Recording(lumen.canvas(COLS, ROWS));
            lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, content);

            var connection = env.createConnection();
            Player player = connection.connect(instance, facingTheWall(0));
            Collector<ServerPacket> packets = connection.trackIncoming(ServerPacket.class);
            loadPack(player);
            awaitPictures(env, lumen);

            List<ServerPacket> seen = packets.collect();
            List<MapDataPacket> maps = only(seen, MapDataPacket.class);
            List<SpawnEntityPacket> frames = only(seen, SpawnEntityPacket.class);
            assertEquals(COLS * ROWS, maps.size(), "one whole map a tile");
            assertEquals(COLS * ROWS, frames.size(), "one frame a tile");
            assertTrue(frames.stream().allMatch(frame -> frame.type() == EntityType.GLOW_ITEM_FRAME));
            assertTrue(seen.indexOf(maps.getLast()) < seen.indexOf(frames.getFirst()), "the frames come after their maps");
        }
    }

    @Test
    void aPlayerWithoutThePackGetsNothing(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, new Recording(lumen.canvas(COLS, ROWS)));

            var connection = env.createConnection();
            connection.connect(instance, facingTheWall(0));
            Collector<MapDataPacket> maps = connection.trackIncoming(MapDataPacket.class);
            for (int i = 0; i < 10; i++) env.tick();

            maps.assertEmpty();
            assertEquals(0, lumen.bytesSent());
        }
    }

    @Test
    void aLeftClickLandsWhereTheCrosshairIs(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Recording content = new Recording(lumen.canvas(COLS, ROWS));
            lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, content);
            Player player = env.createConnection().connect(instance, facingTheWall(0));
            env.tick();

            EventDispatcher.call(new PlayerHandAnimationEvent(player, PlayerHand.MAIN));

            assertEquals(List.of("look 256 192", "click 256 192 LEFT"), content.calls);
        }
    }

    @Test
    void aRightClickOnAFrameOnlyTheClientHasLandsToo(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Recording content = new Recording(lumen.canvas(COLS, ROWS));
            lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, content);
            var connection = env.createConnection();
            Player player = connection.connect(instance, facingTheWall(0));
            Collector<SpawnEntityPacket> spawned = connection.trackIncoming(SpawnEntityPacket.class);
            loadPack(player);
            awaitPictures(env, lumen);
            int frame = spawned.collect().getFirst().entityId();

            ClientInteractEntityPacket use = new ClientInteractEntityPacket(frame, PlayerHand.MAIN, Vec.ZERO, false);
            EventDispatcher.call(new PlayerPacketEvent(player, use));
            EventDispatcher.call(new PlayerPacketEvent(player, use));

            assertEquals(1, content.calls.stream().filter(call -> call.endsWith("RIGHT")).count(), "one press, however many packets");
        }
    }

    @Test
    void theWheelScrollsTheWallAndKeepsTheHotbar(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Recording content = new Recording(lumen.canvas(COLS, ROWS));
            lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, content);
            Player player = env.createConnection().connect(instance, facingTheWall(0));
            env.tick();

            PlayerChangeHeldSlotEvent wheel = new PlayerChangeHeldSlotEvent(player, (byte) 0, (byte) 1);
            EventDispatcher.call(wheel);
            PlayerChangeHeldSlotEvent numberKey = new PlayerChangeHeldSlotEvent(player, (byte) 0, (byte) 4);
            EventDispatcher.call(numberKey);

            assertTrue(wheel.isCancelled());
            assertFalse(numberKey.isCancelled(), "a number key is not the wheel");
            assertTrue(content.calls.contains("scroll 256 192 1"));
        }
    }

    @Test
    void lookingAwayIsTold(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Recording content = new Recording(lumen.canvas(COLS, ROWS));
            lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, content);
            Player player = env.createConnection().connect(instance, facingTheWall(0));
            env.tick();

            player.teleport(facingTheWall(180)).join();
            env.tick();

            assertEquals(List.of("look 256 192", "look away"), content.calls);
        }
    }

    @Test
    void aRemovedWallTakesItsFramesAndTellsWhoWasNear(Env env) {
        try (Lumen lumen = lumen()) {
            Instance instance = env.createFlatInstance();
            Recording content = new Recording(lumen.canvas(COLS, ROWS));
            Wall wall = lumen.placeWall(instance, TOP_LEFT, BlockFace.NORTH, COLS, ROWS, content);
            var connection = env.createConnection();
            Player player = connection.connect(instance, facingTheWall(0));
            loadPack(player);
            awaitPictures(env, lumen);
            Collector<DestroyEntitiesPacket> destroyed = connection.trackIncoming(DestroyEntitiesPacket.class);

            wall.remove();

            destroyed.assertSingle(packet -> assertEquals(COLS * ROWS, packet.entityIds().size()));
            assertTrue(wall.removed());
            assertTrue(content.calls.contains("left"));
        }
    }

    private static Lumen lumen() {
        return Lumen.builder().packServer(new PackServerOptions(false, "", 0, "")).build();
    }

    /**
     * A player whose eye is level with the wall's center, three blocks in front of it, turned [yaw] away from it.
     */
    private static Pos facingTheWall(float yaw) {
        return new Pos(TOP_LEFT.x() - 1, TOP_LEFT.y() - 0.5 - 1.62, TOP_LEFT.z() - 3, yaw, 0);
    }

    private static void loadPack(Player player) {
        EventDispatcher.call(new PlayerResourcePackStatusEvent(player, ResourcePack.ID, ResourcePackStatus.SUCCESSFULLY_LOADED));
    }

    private static void awaitPictures(Env env, Lumen lumen) {
        env.tickWhile(() -> lumen.bytesSent() < COLS * ROWS * 128 * 128, Duration.ofSeconds(10));
        env.tick();
        env.tick();
    }

    private static <T> List<T> only(List<? super T> packets, Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Object packet : packets) if (type.isInstance(packet)) out.add(type.cast(packet));
        return out;
    }

    private static final class Recording implements WallContent {

        final List<String> calls = new ArrayList<>();

        private final Canvas canvas;

        Recording(Canvas canvas) {
            this.canvas = canvas;
            BufferedImage image = new BufferedImage(COLS * 128, ROWS * 128, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, (x / 128 * 60) << 16 | (y / 128 * 80) << 8 | 40);
            }
            this.canvas.draw(image, 0, 0);
        }

        @Override
        public Canvas canvas(Player viewer) {
            return this.canvas;
        }

        @Override
        public void look(Player viewer, int x, int y) {
            this.calls.add("look " + x + " " + y);
        }

        @Override
        public void lookAway(Player viewer) {
            this.calls.add("look away");
        }

        @Override
        public void click(Player viewer, int x, int y, Click click) {
            this.calls.add("click " + x + " " + y + " " + click);
        }

        @Override
        public boolean scroll(Player viewer, int x, int y, int notches) {
            this.calls.add("scroll " + x + " " + y + " " + notches);
            return true;
        }

        @Override
        public void left(Player viewer) {
            this.calls.add("left");
        }
    }
}
