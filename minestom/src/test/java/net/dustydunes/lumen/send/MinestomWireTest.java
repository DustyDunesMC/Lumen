package net.dustydunes.lumen.send;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.play.BundlePacket;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
class MinestomWireTest {

    @Test
    void aClientThatHasNotAnsweredForAWindowOfBytesIsFullUntilItDoes(Env env) {
        MinestomWire wire = new MinestomWire(128 * 128);
        AtomicInteger room = new AtomicInteger();
        wire.onRoom(room::incrementAndGet);
        var connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 42, 0));
        Collector<PingPacket> pings = connection.trackIncoming(PingPacket.class);

        Object patch = wire.patch(1, 0, 0, 128, 128, new byte[128 * 128]);
        assertTrue(wire.write(player.getUuid(), List.of(patch), false, ok -> {}));

        assertTrue(wire.full(player.getUuid()));
        int id = pings.collect().getFirst().id();
        assertTrue(wire.answered(player, id));
        assertFalse(wire.full(player.getUuid()));
        assertEquals(1, room.get());
    }

    @Test
    void anotherPluginsPongIsNotLumens(Env env) {
        MinestomWire wire = new MinestomWire(128 * 128);
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 42, 0));

        wire.write(player.getUuid(), List.of(wire.patch(1, 0, 0, 128, 128, new byte[128 * 128])), false, ok -> {});

        assertFalse(wire.answered(player, 7));
        assertTrue(wire.full(player.getUuid()));
    }

    @Test
    void aPatchSeveralPlayersAreSentIsMadeOnce(Env env) {
        MinestomWire wire = new MinestomWire(1 << 20);
        Player first = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 42, 0));
        Player second = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 42, 0));
        byte[] tile = new byte[128 * 128];

        Object forFirst = wire.patch(first.getUuid(), 5, 0, 0, 128, 128, tile, true);
        Object forSecond = wire.patch(second.getUuid(), 5, 0, 0, 128, 128, tile, true);

        assertSame(forFirst, forSecond);
    }

    @Test
    void aBundleArrivesBetweenItsDelimiters(Env env) {
        MinestomWire wire = new MinestomWire(1 << 20);
        var connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 42, 0));
        Collector<ServerPacket> packets = connection.trackIncoming(ServerPacket.class);

        wire.write(player.getUuid(), List.of(wire.patch(1, 0, 0, 1, 1, new byte[1]), wire.patch(2, 0, 0, 1, 1, new byte[1])), true, ok -> {});

        List<Class<?>> kinds = packets.collect().stream().<Class<?>>map(Object::getClass).toList();
        assertEquals(List.of(BundlePacket.class, MapDataPacket.class, MapDataPacket.class, BundlePacket.class, PingPacket.class), kinds);
    }
}
