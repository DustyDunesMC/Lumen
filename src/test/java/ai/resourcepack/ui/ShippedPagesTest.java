package ai.resourcepack.ui;

import ai.resourcepack.ui.framework.api.Key;
import ai.resourcepack.ui.html.HtmlRenderer;
import ai.resourcepack.ui.html.Page;
import ai.resourcepack.ui.html.css.Selector;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The starter pages a new server gets ({@link MCGUIPlugin#EXAMPLES}): every file in the folder is one the plugin copies
 * out and the other way round, every page loads with nothing missing, draws at the size a fullscreen view is, and links
 * only to pages that are copied out with it. The game among them is run for a few seconds through a real session.
 * <p>
 * With {@code MCGUI_DUMP} set to a folder, the game's frames are written there as PNGs, to look at.
 */
class ShippedPagesTest {
    private static final Path PAGES = Path.of("src/main/resources/pages");
    private static final Page.Loader OFFLINE = new Page.Loader(false, null);

    @Test
    void theFolderIsWhatThePluginCopiesOut() throws IOException {
        Set<String> listed = new TreeSet<>(Arrays.asList(MCGUIPlugin.EXAMPLES));
        try (Stream<Path> files = Files.list(PAGES)) {
            Set<String> there = files.map(p -> p.getFileName().toString()).collect(Collectors.toCollection(TreeSet::new));
            assertEquals(listed, there);
        }
    }

    @Test
    void everyPageLoadsDrawsAndLinksToPagesThatExist() throws IOException {
        Set<String> listed = Set.of(MCGUIPlugin.EXAMPLES);
        for (String name : MCGUIPlugin.EXAMPLES) {
            if (!name.endsWith(".html")) continue;
            Page page = Page.load(PAGES.resolve(name), OFFLINE);
            // A head: picture is the server's to draw, so offline it is the one thing a page may be missing.
            assertTrue(page.problems.stream().allMatch(p -> p.contains("head:")), name + ": " + page.problems);
            for (Element a : page.document.select("a[href]")) {
                String href = a.attr("href");
                assertTrue(listed.contains(href), name + " links to " + href + ", which is not a starter page");
            }
            HtmlRenderer.Frame frame = HtmlRenderer.render(page, page.document.clone(), 2048, 1152, 2, 0, Selector.State.NONE);
            assertEquals(2048, frame.image().getWidth(), name);
            // Nothing a page lays out may be taller than the view: a starter page that needs a scroll looks broken.
            assertTrue(frame.image().getHeight() <= 1152, name + " is " + frame.image().getHeight() / 2 + " CSS pixels tall");
        }
    }

    @Test
    void theGameDrawsAndPlays() throws Exception {
        int cols = 16, rows = 9, w = 1024, h = 576;
        SessionRig.TICK.set(1000);
        SessionRig rig = new SessionRig(PAGES, 4);
        try {
            MCGUIPlugin plugin = rig.plugin(0);
            assertNotNull(rig.pages.load("lantern").get(30, TimeUnit.SECONDS));
            Session s = rig.open(plugin, "lantern", cols, rows, h);
            // The grass along the bottom of the canvas: green once the script has drawn a frame.
            assertTrue(waitFor(() -> grass(s.canvas.thumbnail(w, h)[451 * w + 300])), "the game is drawn");
            dump(s, w, h, "lantern-ready");

            // Space lights it, and a few more puffs keep it up; then it is left to sink, and the round ends.
            for (int i = 0; i < 6; i++) {
                rig.onServer(() -> s.scriptKey(Key.JUMP, true));
                rig.onServer(() -> s.scriptKey(Key.JUMP, false));
                Thread.sleep(330);
                if (i == 4) dump(s, w, h, "lantern-flying");
            }
            Thread.sleep(2500);
            dump(s, w, h, "lantern-over");
            assertTrue(grass(s.canvas.thumbnail(w, h)[451 * w + 300]), "the game is still drawn after a round");
            rig.onServer(s::dispose);
        } finally {
            rig.close();
        }
    }

    /**
     * What the pages do with no script: a click on a label ticks its hidden radio or checkbox, and the CSS shows another
     * shelf, another quest, or the Accept button. Each is clicked through a real session, at the size a player sees.
     */
    @Test
    void tabsAndTickBoxesAnswerAClick() throws Exception {
        int cols = 16, rows = 9, w = 1024, h = 576;
        SessionRig.TICK.set(1000);
        SessionRig rig = new SessionRig(PAGES, 4);
        try {
            MCGUIPlugin plugin = rig.plugin(0);
            // The page, where to click (CSS pixels), and a spot that changes when the click took.
            Object[][] cases = {
                    {"shop", 102, 155, 330, 110},      // the Supplies shelf: the first card is another item
                    {"quests", 168, 204, 700, 86},     // the second quest: the right page has another title
                    {"rules", 645, 482, 870, 530},     // the tick box: the grey bar becomes the Accept button
            };
            for (Object[] c : cases) {
                String name = (String) c[0];
                assertNotNull(rig.pages.load(name).get(30, TimeUnit.SECONDS));
                Session s = rig.open(plugin, name, cols, rows, h);
                rig.quiet();
                int[] before = s.canvas.thumbnail(w, h);
                dump(s, w, h, name + "-before");
                int x = (int) c[1] * 2, y = (int) c[2] * 2;
                rig.onServer(() -> s.pointer(x, y));
                rig.onServer(() -> s.click(x, y));
                rig.quiet();
                int[] after = s.canvas.thumbnail(w, h);
                dump(s, w, h, name + "-after");
                assertTrue(differs(before, after, w, (int) c[3], (int) c[4]), name + ": the click changed nothing round " + c[3] + "," + c[4]);
                rig.onServer(s::dispose);
            }
        } finally {
            rig.close();
        }
    }

    /** Whether the two pictures differ anywhere in the 120 x 40 box that starts at ([x], [y]). */
    private static boolean differs(int[] a, int[] b, int w, int x, int y) {
        for (int dy = 0; dy < 40; dy++) {
            for (int dx = 0; dx < 120; dx++) {
                int i = (y + dy) * w + x + dx;
                if (a[i] != b[i]) return true;
            }
        }
        return false;
    }

    private static boolean grass(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return g > 100 && g > r + 40 && g > b + 20;
    }

    private static boolean waitFor(java.util.function.BooleanSupplier ok) throws InterruptedException {
        long end = System.nanoTime() + 20_000_000_000L;
        while (System.nanoTime() < end) {
            if (ok.getAsBoolean()) return true;
            Thread.sleep(20);
        }
        return ok.getAsBoolean();
    }

    private static void dump(Session s, int w, int h, String name) throws IOException {
        String to = System.getenv("MCGUI_DUMP");
        if (to == null || to.isBlank()) return;
        BufferedImage img = new BufferedImage(w * 2, h * 2, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, w * 2, h * 2, s.canvas.thumbnail(w * 2, h * 2), 0, w * 2);
        Files.createDirectories(Path.of(to));
        ImageIO.write(img, "png", Path.of(to, name + ".png").toFile());
    }
}
