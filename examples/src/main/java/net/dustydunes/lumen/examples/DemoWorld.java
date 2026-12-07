package net.dustydunes.lumen.examples;

import lombok.Getter;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.LightingChunk;
import net.minestom.server.instance.block.Block;

/**
 * The demo's world: a flat stone floor at y 40, with nothing on it but the walls the demo places. Its chunks are
 * {@link LightingChunk}s, so the server works out sky and block light; Minestom's plain chunks send none, and the world
 * is dark.
 */
public final class DemoWorld {

    public static final Pos SPAWN = new Pos(0.5, 41, 0.5, 180, 0);

    @Getter
    private final InstanceContainer instance;

    public DemoWorld() {
        this.instance = MinecraftServer.getInstanceManager().createInstanceContainer();
        this.instance.setChunkSupplier(LightingChunk::new);
        this.instance.setGenerator(unit -> unit.modifier().fillHeight(0, 41, Block.STONE));
    }
}
