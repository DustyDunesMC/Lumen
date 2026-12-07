package net.dustydunes.lumen.examples;

import net.dustydunes.lumen.Lumen;
import net.dustydunes.lumen.examples.listeners.JoinListener;
import net.dustydunes.lumen.examples.walls.TestPicture;
import net.minestom.server.Auth;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.instance.block.BlockFace;

/**
 * A Minestom server that shows Lumen working: join {@code localhost:25575} with a 26.3 client, accept the pack, and a
 * wall with a test picture is in front of you. Its buttons count clicks and open a test view fullscreen or as a blurred
 * overlay; sneak to get up.
 */
public final class DemoServer {

    private DemoServer() {
    }

    public static void main(String[] args) {
        MinecraftServer server = MinecraftServer.init(new Auth.Online());
        DemoWorld world = new DemoWorld();
        Lumen lumen = Lumen.builder().build();

        new JoinListener(world, lumen).register(MinecraftServer.getGlobalEventHandler());
        lumen.placeWall(world.getInstance(), new BlockVec(-1, 44, -6), BlockFace.SOUTH, 4, 3, new TestPicture(lumen, lumen.canvas(4, 3)));

        server.start("0.0.0.0", 25575);
    }
}
