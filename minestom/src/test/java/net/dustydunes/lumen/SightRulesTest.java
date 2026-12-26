package net.dustydunes.lumen;

import net.dustydunes.lumen.canvas.Canvas;
import net.dustydunes.lumen.delivery.PackServerOptions;
import net.dustydunes.lumen.pack.ResourcePack;
import net.dustydunes.lumen.view.View;
import net.dustydunes.lumen.view.ViewContent;
import net.dustydunes.lumen.view.ViewOptions;
import net.kyori.adventure.resource.ResourcePackStatus;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerResourcePackStatusEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.network.player.PlayerConnection;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
class SightRulesTest {

    private static final Pos STANDING = new Pos(0.5, 42, 0.5, 180, 0);

    private static volatile @Nullable Thread ticking;

    @Test
    void theSenderShowsAViewWithoutChangingWhoSeesWhomItself(Env env) throws InterruptedException {
        MinecraftServer.getConnectionManager().setPlayerProvider(Watched::new);
        try (Lumen lumen = Lumen.builder().packServer(new PackServerOptions(false, "", 0, "")).build()) {
            Watched player = (Watched) env.createConnection().connect(env.createFlatInstance(), STANDING);
            EventDispatcher.call(new PlayerResourcePackStatusEvent(player, ResourcePack.ID, ResourcePackStatus.SUCCESSFULLY_LOADED));

            assertTrue(shownBetweenTicks(env, lumen, player), "the sender shows it between ticks");
            assertEquals(List.of(), player.outsideATick);
            assertEquals(0, player.changes);

            tick(env);
            assertTrue(player.changes > 0, "the end of the next tick changes the rules");
            assertEquals(List.of(), player.outsideATick);
        }
    }

    @Test
    void othersStopSeeingASeatedPlayerAndSeeThemAgainAfter(Env env) {
        try (Lumen lumen = Lumen.builder().packServer(new PackServerOptions(false, "", 0, "")).build()) {
            Instance instance = env.createFlatInstance();
            Player player = env.createConnection().connect(instance, STANDING);
            Player other = env.createConnection().connect(instance, STANDING.add(0, 0, 5));
            EventDispatcher.call(new PlayerResourcePackStatusEvent(player, ResourcePack.ID, ResourcePackStatus.SUCCESSFULLY_LOADED));
            assertTrue(player.isViewer(other));

            View view = lumen.openView(player, new Picture(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            env.tickWhile(() -> !view.shown(), Duration.ofSeconds(10));
            env.tick();
            assertFalse(player.isViewer(other));

            lumen.closeView(player);
            env.tick();
            assertTrue(player.isViewer(other));
            assertTrue(other.isViewer(player));
        }
    }

    /**
     * Opens a view until the sender shows one between ticks. A picture that is out during a tick is shown by that tick or the
     * next one instead, as the sender never waits for a tick.
     */
    private static boolean shownBetweenTicks(Env env, Lumen lumen, Watched player) throws InterruptedException {
        for (int attempt = 0; attempt < 20; attempt++) {
            player.changes = 0;
            View view = lumen.openView(player, new Picture(lumen.canvas(4, 3)), ViewOptions.DEFAULT);
            tick(env);
            boolean during = view.shown();
            for (int wait = 0; wait < 100 && !view.shown(); wait++) Thread.sleep(10);

            if (!during && view.shown()) return true;

            lumen.closeView(player);
            tick(env);
        }

        return false;
    }

    private static void tick(Env env) {
        ticking = Thread.currentThread();
        try {
            env.tick();
        } finally {
            ticking = null;
        }
    }

    private static final class Watched extends Player {

        final List<String> outsideATick = new CopyOnWriteArrayList<>();

        volatile int changes;

        Watched(PlayerConnection connection, GameProfile profile) {
            super(connection, profile);
        }

        @Override
        public void updateViewerRule(@Nullable Predicate<? super Entity> rule) {
            this.changed();
            super.updateViewerRule(rule);
        }

        @Override
        public void updateViewerRule() {
            this.changed();
            super.updateViewerRule();
        }

        @Override
        public void updateViewableRule(@Nullable Predicate<? super Player> rule) {
            this.changed();
            super.updateViewableRule(rule);
        }

        private void changed() {
            this.changes++;
            if (ticking != Thread.currentThread()) this.outsideATick.add(Thread.currentThread().getName());
        }
    }

    private record Picture(Canvas canvas) implements ViewContent {

        private Picture {
            BufferedImage image = new BufferedImage(canvas.width(), canvas.height(), BufferedImage.TYPE_INT_ARGB);
            for (int x = 100; x < 400; x++) image.setRGB(x, 200, 0xFF3366AA);
            canvas.draw(image, 0, 0);
        }
    }
}
