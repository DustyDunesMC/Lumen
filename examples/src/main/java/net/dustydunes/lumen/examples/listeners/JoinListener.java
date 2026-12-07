package net.dustydunes.lumen.examples.listeners;

import lombok.RequiredArgsConstructor;
import net.dustydunes.lumen.Lumen;
import net.dustydunes.lumen.examples.DemoWorld;
import net.minestom.server.entity.GameMode;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;

/**
 * Puts each player into the demo world in creative, and sends them Lumen's pack once they are in it.
 */
@RequiredArgsConstructor
public final class JoinListener {

    private final DemoWorld world;

    private final Lumen lumen;

    public void register(EventNode<Event> node) {
        node.addListener(AsyncPlayerConfigurationEvent.class, this::onConfiguration);
        node.addListener(PlayerSpawnEvent.class, this::onSpawn);
    }

    private void onConfiguration(AsyncPlayerConfigurationEvent event) {
        event.setSpawningInstance(this.world.getInstance());
        event.getPlayer().setRespawnPoint(DemoWorld.SPAWN);
    }

    private void onSpawn(PlayerSpawnEvent event) {
        if (!event.isFirstSpawn()) return;

        event.getPlayer().setGameMode(GameMode.CREATIVE);
        this.lumen.sendPack(event.getPlayer());
    }
}
