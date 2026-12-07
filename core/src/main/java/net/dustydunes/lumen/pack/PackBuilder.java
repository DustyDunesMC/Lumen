package net.dustydunes.lumen.pack;

import net.dustydunes.lumen.canvas.Pointer;
import net.dustydunes.lumen.encoding.Palette;

import javax.imageio.ImageIO;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds Lumen's resource pack: the map decoder and seated-only HUD hiding in the core shaders of every dialect the game
 * has spoken ({@link Shaders}), the overlay post effects, the pointer font with any registered cursors, and the
 * registered sounds.
 *
 * <p>The pack is the same bytes for the same palette, sounds and cursors, so its SHA-1 stays the same across restarts and
 * clients keep their copy: entries are written in a fixed order, all dated 0. Sounds and cursors are sorted by name for
 * the same reason, and each cursor keeps its glyph while the set of cursors is the same.
 *
 * <p>26.3's shaders are at the pack's root, and every older version's in an overlay for its formats, which replaces each
 * of them. 26.3's are in an overlay of their own as well: merged into another pack, the root is shared and the last copy
 * of a file there wins, while other packs put their shaders in overlays, which a root file never beats. Of two overlays,
 * the one listed last wins.
 *
 * <p>Each overlay entry gives its range twice, as {@code min_format}/{@code max_format} and as the old {@code formats}. A
 * merged pack.mcmeta holds other packs' entries too, and once any entry reaches a format below 65 the game refuses every
 * overlay without {@code formats}, and with it the whole pack ({@code PackFormat.validateHolderList}). Alone,
 * {@code formats} on a range above 64 is refused as deprecated unless some entry reaches below 65, which
 * {@code uiengine_none} does: a directory that does not exist, for a format no game that loads this pack has.
 *
 * <p>PNGs are encoded through a memory cache: {@code ImageIO.write} to a plain stream buffers through a file in the temp
 * folder, and a host's full {@code /tmp} then stopped the pack from building.
 */
public final class PackBuilder {

    /** The namespace of the pack's own assets: the pointer font, cursors and sounds ({@code uiengine:door}). */
    public static final String NAMESPACE = "uiengine";

    private static final Pattern CURSOR_NAME = Pattern.compile("[a-z0-9_-]+");

    private static final Pattern SOUND_NAME = Pattern.compile("[a-z0-9_./-]+");

    private final Palette palette;

    private final Map<String, byte[]> sounds = new TreeMap<>();

    private final Map<String, BufferedImage> cursors = new TreeMap<>();

    /**
     * @param palette the palette the server encodes maps with; the text shader decodes the same symbols.
     */
    public PackBuilder(Palette palette) {
        this.palette = palette;
    }

    /**
     * Adds a sound, played as {@code uiengine:<name>}: {@code menu/open} is {@code uiengine:menu/open}.
     *
     * @param name lower case letters, digits and {@code _ - . /}, as the game takes in a resource location.
     * @param ogg  the Ogg Vorbis file.
     * @throws IllegalArgumentException if the name is not one the game takes.
     */
    public PackBuilder sound(String name, byte[] ogg) {
        if (!SOUND_NAME.matcher(name).matches()) throw new IllegalArgumentException("A sound's name may only have lower case letters, digits and _ - . /: " + name);

        this.sounds.put(name, ogg.clone());
        return this;
    }

    /**
     * Adds a cursor, which a page asks for with {@code cursor: url(<name>.png)} and Java with {@link Pointer#custom}. A
     * picture 16 pixels tall is the arrow's size, one up to 32 is drawn bigger, and a taller one is scaled to 32.
     *
     * @param name  lower case letters, digits, {@code _} and {@code -}: a texture path and a CSS name alike.
     * @param image at most 128 pixels a side, and taller than {@link Pointer#ASCENT}.
     * @throws IllegalArgumentException if the name or the picture cannot be a cursor, or the pack has
     *                                  {@link Pointer#MAX_CUSTOM} cursors already.
     */
    public PackBuilder cursor(String name, BufferedImage image) {
        if (!CURSOR_NAME.matcher(name).matches()) throw new IllegalArgumentException("A cursor's name may only have lower case letters, digits, _ and -: " + name);
        if (image.getWidth() > 128 || image.getHeight() > 128) throw new IllegalArgumentException("Cursor " + name + " is " + image.getWidth() + "x" + image.getHeight() + ", more than 128 a side");
        if (image.getHeight() <= Pointer.ASCENT) throw new IllegalArgumentException("Cursor " + name + " must be at least " + (Pointer.ASCENT + 1) + " pixels tall");
        if (!this.cursors.containsKey(name) && this.cursors.size() >= Pointer.MAX_CUSTOM) throw new IllegalArgumentException("The pack holds " + Pointer.MAX_CUSTOM + " cursors at most");

        BufferedImage argb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        argb.getGraphics().drawImage(image, 0, 0, null);
        this.cursors.put(name, argb);
        return this;
    }

    /**
     * Builds the pack. Registers every added cursor with {@link Pointer#load}, so pages can ask for them.
     */
    public ResourcePack build() {
        this.cursors.forEach(Pointer::load);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            Entries entries = new Entries(zip);
            entries.put("pack.mcmeta", mcmeta());
            this.shaders(entries);
            this.pointerFont(entries);
            this.soundFiles(entries);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return ResourcePack.of(out.toByteArray());
    }

    /**
     * The overlay directory a dialect's files are in: its own, and for 26.3, whose files are also the root's,
     * {@code uiengine_26_3}.
     */
    static String overlayOf(Shaders.Dialect dialect) {
        return dialect.overlay() != null ? dialect.overlay() : "uiengine_26_3";
    }

    private static String mcmeta() {
        List<String> overlays = new ArrayList<>();
        overlays.add("""
                {"directory": "uiengine_none", "min_format": 64, "max_format": 64, "formats": [64, 64]}""");
        for (Shaders.Dialect d : Shaders.Dialect.values()) {
            String entry = """
                    {"directory": "%s", "min_format": %d, "max_format": %d, "formats": [%d, %d]}""";
            overlays.add(entry.formatted(overlayOf(d), d.minFormat, d.maxFormat, d.minFormat, d.maxFormat));
        }

        int oldest = Shaders.Dialect.V1_21_11.minFormat;
        int newest = Shaders.Dialect.V26_3.maxFormat;
        return """
                {
                  "pack": {"description": "Lumen", "min_format": %d, "max_format": %d},
                  "overlays": {"entries": [%s]}
                }
                """.formatted(oldest, newest, String.join(", ", overlays));
    }

    /**
     * Every dialect's core shaders and post effects. The overlay passes keep the world round an overlay's panel still
     * (the outline post effect, which a glowing display switches on), and again in the improved transparency effect
     * before 26.3, which gets the signature handed on. The pointer passes take the pointer out of the menu blur, so the
     * pause menu shows only the system's cursor. The two post effects go at the root for a merger that drops overlays,
     * and in each overlay so that no other root copy beats them in a merged pack; 1.21.11's outline effect also leaves
     * this frame's {@code Globals} to the particles drawn after it.
     */
    private void shaders(Entries entries) throws IOException {
        for (Shaders.Dialect d : Shaders.Dialect.values()) {
            List<String> bases = d.overlay() == null ? List.of("", overlayOf(d) + "/") : List.of(overlayOf(d) + "/");
            for (String base : bases) {
                String assets = base + "assets/";
                String core = assets + "minecraft/shaders/core/";
                entries.put(core + d.textShader() + ".vsh", Shaders.textVsh(d, this.palette));
                entries.put(core + d.textShader() + ".fsh", Shaders.textFsh(d, this.palette));
                entries.put(core + "position_tex_color.vsh", Shaders.positionTexColorVsh(d));
                entries.put(core + "position_tex_color.fsh", Shaders.positionTexColorFsh(d));

                String post = assets + NAMESPACE + "/shaders/post/";
                entries.put(post + "overlay_take.fsh", Shaders.overlayTakeFsh(d));
                entries.put(post + "overlay_blur.fsh", Shaders.overlayBlurFsh(d));
                entries.put(post + "overlay_mask.fsh", Shaders.overlayMaskFsh(d));
                entries.put(post + "overlay_compose.fsh", Shaders.overlayComposeFsh(d));
                entries.put(post + "overlay_outline.fsh", Shaders.overlayOutlineFsh(d));
                if (d != Shaders.Dialect.V26_3) {
                    entries.put(post + "overlay_relay.fsh", Shaders.overlayRelayFsh(d));
                    entries.put(post + "overlay_relay.vsh", Shaders.overlayRelayVsh(d));
                }
                entries.put(post + "overlay_take.vsh", Shaders.overlayTakeVsh(d));
                entries.put(post + "overlay_blur.vsh", Shaders.overlayBlurVsh(d));
                entries.put(post + "overlay_signed_main.vsh", Shaders.overlaySignedVsh(d, "MainSampler"));
                entries.put(post + "overlay_signed_in.vsh", Shaders.overlaySignedVsh(d, "InSampler"));
                entries.put(post + "pointer_find.fsh", Shaders.pointerFindFsh(d));
                entries.put(post + "pointer_grow.fsh", Shaders.pointerGrowFsh(d));
                entries.put(post + "pointer_fill.fsh", Shaders.pointerFillFsh(d));

                entries.put(assets + "minecraft/post_effect/entity_outline.json", Shaders.overlayChain(d == Shaders.Dialect.V1_21_11));
                entries.put(assets + "minecraft/post_effect/blur.json", Shaders.menuBlurChain());
            }
        }

        this.olderShaders(entries);
    }

    /**
     * What only versions before 26.3 need. They draw clouds and the world border after the outline effect, over the
     * still world, so neither draws for an overlay's camera, and improved transparency blends translucent blocks in after
     * it, in an effect 26.3 does not have. See-through text draws over a seated camera's view with no depth test, so none
     * draws there: 26.2 has it in {@code text.vsh} and its background in {@code text_background.vsh}, and before 26.2
     * each is a shader of its own. 1.21.11 also draws particles after the outline effect.
     */
    private void olderShaders(Entries entries) throws IOException {
        for (Shaders.Dialect d : List.of(Shaders.Dialect.V1_21_11, Shaders.Dialect.V26_1, Shaders.Dialect.V26_2)) {
            String core = d.overlay() + "/assets/minecraft/shaders/core/";
            entries.put(core + "rendertype_clouds.vsh", Shaders.cloudsVsh());
            entries.put(core + "rendertype_world_border.vsh", Shaders.worldBorderVsh());
            entries.put(d.overlay() + "/assets/minecraft/post_effect/transparency.json", Shaders.transparencyChain());
        }

        for (Shaders.Dialect d : List.of(Shaders.Dialect.V1_21_11, Shaders.Dialect.V26_1)) {
            String core = d.overlay() + "/assets/minecraft/shaders/core/";
            entries.put(core + "rendertype_text_see_through.vsh", Shaders.seeThroughVsh(true));
            entries.put(core + "rendertype_text_intensity_see_through.vsh", Shaders.seeThroughVsh(true));
            entries.put(core + "rendertype_text_background_see_through.vsh", Shaders.seeThroughVsh(false));
        }

        entries.put(Shaders.Dialect.V26_2.overlay() + "/assets/minecraft/shaders/core/text_background.vsh", Shaders.textBackgroundVsh());
        entries.put(Shaders.Dialect.V1_21_11.overlay() + "/assets/minecraft/shaders/core/particle.vsh", Shaders.particleVsh());
    }

    /**
     * The pointer a seated player sees: one glyph per shape on a text display in front of the view. Text, unlike an item,
     * gets no directional shading, so the arrow stays white. Each cursor is a provider of its own, as tall as it is drawn,
     * with the same ascent, so its top is where the arrow's is and a hot pixel counts from the same corner.
     */
    private void pointerFont(Entries entries) throws IOException {
        StringBuilder chars = new StringBuilder();
        for (Pointer p : Pointer.values()) chars.append("\\u").append(String.format("%04x", (int) p.glyph));

        List<String> providers = new ArrayList<>();
        String builtIn = """
                {"type": "bitmap", "file": "%s:font/pointer.png", "ascent": %d, "height": 16, "chars": ["%s"]}""";
        providers.add(builtIn.formatted(NAMESPACE, Pointer.ASCENT, chars));

        for (String name : this.cursors.keySet()) {
            Pointer p = Pointer.custom(name);
            String custom = """
                    {"type": "bitmap", "file": "%s:font/cursor/%s.png", "ascent": %d, "height": %d, "chars": ["\\u%04x"]}""";
            providers.add(custom.formatted(NAMESPACE, p.name, Pointer.ASCENT, p.height(), (int) p.glyph));
            entries.put("assets/" + NAMESPACE + "/textures/font/cursor/" + p.name + ".png", png(faint(p.image())));
        }

        entries.put("assets/" + NAMESPACE + "/font/pointer.json", "{\"providers\": [\n  " + String.join(",\n  ", providers) + "\n]}\n");
        entries.put("assets/" + NAMESPACE + "/textures/font/pointer.png", png(faint(pointerSheet())));
    }

    private void soundFiles(Entries entries) throws IOException {
        if (this.sounds.isEmpty()) return;

        List<String> events = new ArrayList<>();
        for (Map.Entry<String, byte[]> sound : this.sounds.entrySet()) {
            String name = sound.getKey();
            entries.put("assets/" + NAMESPACE + "/sounds/" + name + ".ogg", sound.getValue());
            events.add("  \"" + name + "\": {\"sounds\": [\"" + NAMESPACE + ":" + name + "\"]}");
        }

        entries.put("assets/" + NAMESPACE + "/sounds.json", "{\n" + String.join(",\n", events) + "\n}\n");
    }

    /**
     * Every built-in pointer glyph side by side, the font's one row.
     */
    static BufferedImage pointerSheet() {
        Pointer[] all = Pointer.values();
        BufferedImage sheet = new BufferedImage(16 * all.length, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < all.length; i++) {
            String[] art = all[i].art;
            for (int y = 0; y < art.length; y++) {
                for (int x = 0; x < art[y].length(); x++) {
                    char c = art[y].charAt(x);
                    if (c == 'X') sheet.setRGB(i * 16 + x, y, 0xFF000000);
                    else if (c == 'o') sheet.setRGB(i * 16 + x, y, 0xFFFFFFFF);
                }
            }
        }
        return sheet;
    }

    /**
     * A copy of a pointer glyph sheet with every alpha at {@link Shaders#POINTER_ALPHA} 255ths of itself, rounded up so
     * the client measures each glyph as wide as before. {@code text.fsh} scales it back for the pointer, and any other
     * text shader (a shader pack's) leaves it under its alpha cut-off.
     */
    static BufferedImage faint(BufferedImage image) {
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int alpha = argb >>> 24;
                out.setRGB(x, y, (alpha * Shaders.POINTER_ALPHA + 254) / 255 << 24 | argb & 0xFFFFFF);
            }
        }
        return out;
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            if (!ImageIO.write(image, "png", stream)) throw new IOException("This Java has no PNG writer");
        }
        return out.toByteArray();
    }

    private record Entries(ZipOutputStream zip) {

        void put(String name, byte[] data) throws IOException {
            ZipEntry entry = new ZipEntry(name);
            entry.setTime(0);
            this.zip.putNextEntry(entry);
            this.zip.write(data);
            this.zip.closeEntry();
        }

        void put(String name, String text) throws IOException {
            this.put(name, text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
