package ai.resourcepack.ui.framework.pack;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * ResourcePack AI's plugins tell each other which resource packs are theirs the way their shared library's
 * {@code SiblingPacks} does: each registers a {@code Predicate<UUID>} service (a JDK type, so it survives every
 * plugin relocating that library) answering whether a pack id is its own, and only providers whose class is one of
 * theirs ({@code ai.resourcepack.}) count. Dialog Engine sends its drawn-dialog pack again, on top, after any other
 * pack reaches a player, except a sibling's: so registering keeps it from burying ours again each time ours is sent
 * again (see {@link ResourcePack#raise}).
 * <p>
 * Since 0.9.0 they also share their core shaders the way that library does. MC GUI's pages, Dialog Engine's drawn dialogs
 * and RP Engine's HUDs, text effects and transitions draw through the same few shaders, and a client keeps one copy of
 * each: the top pack's. So Dialog Engine and RP Engine ({@link #above}) take ours into their own pack and keep that pack
 * above ours, and a page draws through their copy. For that MC GUI offers its shaders as it built them (a
 * {@code Supplier} service: path to text), says when they change (their {@code Runnable} services, {@link #changed}),
 * and registers a {@code Runnable} of its own, which is how they tell a release that does all this from one that does
 * not. JDK types throughout, for the reason above.
 */
public final class Siblings implements Predicate<UUID> {
    private Siblings() {}

    @Override
    public boolean test(UUID pack) {
        return ResourcePack.PACK_ID.equals(pack);
    }

    /** Registers [plugin]'s pack as a sibling's. The server drops the registration when the plugin is disabled. */
    public static void register(Plugin plugin) {
        Bukkit.getServicesManager().register(Predicate.class, new Siblings(), plugin, ServicePriority.Normal);
    }

    /** ResourcePack AI's plugins whose packs take MC GUI's shaders in and sit above MC GUI's. */
    private static final Set<String> ABOVE = Set.of("DialogEngine", "RPEngine");

    /**
     * Whether the plugin named [name] is one of ours that carries MC GUI's shaders in its own pack. Its pack is never
     * another plugin's to merge into ours ({@link ForeignShaders}): the merge goes the other way, done by that plugin.
     */
    public static boolean above(String name) {
        return ABOVE.contains(name);
    }

    /**
     * Offers MC GUI's shaders to the plugins {@link #above}: [shaders] answers with the pack's {@code pack.mcmeta}, core
     * shaders and includes as built now, path to text, or nothing while MC GUI sends no pack of its own.
     */
    public static void offer(Plugin plugin, Supplier<Map<String, String>> shaders) {
        Bukkit.getServicesManager().register(Supplier.class, new Offer(shaders), plugin, ServicePriority.Normal);
        // Heard and not acted on: nothing in MC GUI's pack depends on theirs. Registered so they know this release.
        Bukkit.getServicesManager().register(Runnable.class, new Listening(), plugin, ServicePriority.Normal);
    }

    /** A class of ours, so the others take it for one of ours' (a lambda's class name is the JVM's to choose). */
    private record Offer(Supplier<Map<String, String>> shaders) implements Supplier<Map<String, String>> {
        @Override
        public Map<String, String> get() {
            return shaders.get();
        }
    }

    private static final class Listening implements Runnable {
        @Override
        public void run() {
        }
    }

    /** Tells the plugins {@link #above} that MC GUI's shaders are not what they last read. */
    @SuppressWarnings("rawtypes")
    public static void changed(Plugin self) {
        for (RegisteredServiceProvider<Runnable> r : Bukkit.getServicesManager().getRegistrations(Runnable.class)) {
            Object provider = r.getProvider();
            if (r.getPlugin() == self || !r.getPlugin().isEnabled() || !provider.getClass().getName().startsWith("ai.resourcepack.")) continue;
            try {
                ((Runnable) provider).run();
            } catch (RuntimeException | LinkageError e) {
                // Theirs to get right.
            }
        }
    }

    /** The files of the pack [zip] a shader merge reads: its {@code pack.mcmeta}, core shaders and includes, as text. */
    public static Map<String, String> shaderFiles(byte[] zip) {
        Map<String, String> out = new java.util.TreeMap<>();
        if (zip == null) return out;
        try {
            for (Map.Entry<String, byte[]> f : MergeCheck.unzip(new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))).entrySet()) {
                String path = f.getKey();
                if (path.equals("pack.mcmeta") || path.contains("assets/minecraft/shaders/core/") || path.contains("assets/minecraft/shaders/include/")) {
                    out.put(path, new String(f.getValue(), java.nio.charset.StandardCharsets.UTF_8));
                }
            }
        } catch (java.io.IOException e) {
            return new java.util.TreeMap<>();
        }
        return out;
    }

    /** Whether [pack] is another of ResourcePack AI's plugins' (not [self]'s own). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean fromSibling(Plugin self, UUID pack) {
        if (pack == null) return false;
        for (RegisteredServiceProvider<Predicate> r : Bukkit.getServicesManager().getRegistrations(Predicate.class)) {
            Object provider = r.getProvider();
            if (r.getPlugin() == self || !provider.getClass().getName().startsWith("ai.resourcepack.")) continue;
            try {
                if (((Predicate<UUID>) provider).test(pack)) return true;
            } catch (RuntimeException e) {
                // Their answer, not ours to fail on.
            }
        }
        return false;
    }
}
