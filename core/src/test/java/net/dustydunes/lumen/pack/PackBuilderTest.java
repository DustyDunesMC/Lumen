package net.dustydunes.lumen.pack;

import net.dustydunes.lumen.encoding.Palette;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackBuilderTest {

    private static final Pattern SHADER_REFERENCE = Pattern.compile("\"(vertex_shader|fragment_shader)\":\\s*\"lumen:([^\"]+)\"");

    private static final Pattern FILE_REFERENCE = Pattern.compile("\"file\":\\s*\"lumen:([^\"]+)\"");

    private static final Pattern SOUND_REFERENCE = Pattern.compile("\"sounds\":\\s*\\[\"lumen:([^\"]+)\"]");

    private static Map<String, byte[]> files;

    @BeforeAll
    static void build() throws IOException {
        Palette palette = new Palette(c -> 0xFF000000 | (c * 0x9E3779B1));
        BufferedImage cursor = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        ResourcePack pack = new PackBuilder(palette)
                .sound("menu/open", new byte[]{1, 2, 3})
                .cursor("sword", cursor)
                .build();
        files = unzip(pack.bytes());
    }

    @Test
    void nothingIsNamedAfterTheOldNamespace() {
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            assertFalse(file.getKey().contains("uiengine"), file.getKey());
            assertFalse(text(file.getValue()).contains("uiengine"), file.getKey() + " mentions uiengine");
        }
    }

    @Test
    void everyPostShaderAPassNamesIsInThePackForEveryDialect() {
        for (Shaders.Dialect dialect : Shaders.Dialect.values()) {
            Map<String, byte[]> seen = seenBy(dialect);
            int references = 0;
            for (Map.Entry<String, byte[]> file : seen.entrySet()) {
                if (!file.getKey().endsWith(".json")) continue;

                Matcher reference = SHADER_REFERENCE.matcher(text(file.getValue()));
                while (reference.find()) {
                    String extension = reference.group(1).equals("vertex_shader") ? ".vsh" : ".fsh";
                    String path = "assets/lumen/shaders/" + reference.group(2) + extension;
                    assertTrue(seen.containsKey(path), dialect + ": " + file.getKey() + " names " + path + ", which is not in the pack");
                    references++;
                }
            }

            assertTrue(references > 20, dialect + " has only " + references + " post shader references");
        }
    }

    @Test
    void everyFontPictureAndSoundIsInThePack() {
        String font = text(files.get("assets/lumen/font/pointer.json"));
        Matcher picture = FILE_REFERENCE.matcher(font);
        int pictures = 0;
        while (picture.find()) {
            assertTrue(files.containsKey("assets/lumen/textures/" + picture.group(1)), picture.group(1));
            pictures++;
        }
        assertEquals(2, pictures);

        Matcher sound = SOUND_REFERENCE.matcher(text(files.get("assets/lumen/sounds.json")));
        assertTrue(sound.find());
        assertEquals("menu/open", sound.group(1));
        assertArrayEquals(new byte[]{1, 2, 3}, files.get("assets/lumen/sounds/menu/open.ogg"));
    }

    @Test
    void theSamePackIsTheSameBytes() {
        Palette palette = new Palette(c -> 0xFF000000 | (c * 0x9E3779B1));
        ResourcePack first = new PackBuilder(palette).sound("a", new byte[]{1}).build();
        ResourcePack second = new PackBuilder(palette).sound("a", new byte[]{1}).build();

        assertEquals(first.sha1(), second.sha1());
    }

    @Test
    void namesTheGameCannotTakeAreRefused() {
        Palette palette = new Palette(c -> 0xFF000000 | (c * 0x9E3779B1));
        PackBuilder builder = new PackBuilder(palette);

        assertThrows(IllegalArgumentException.class, () -> builder.sound("Menu/Open", new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> builder.cursor("big", new BufferedImage(129, 16, BufferedImage.TYPE_INT_ARGB)));
        assertThrows(IllegalArgumentException.class, () -> builder.cursor("short", new BufferedImage(16, 4, BufferedImage.TYPE_INT_ARGB)));
    }

    private static Map<String, byte[]> seenBy(Shaders.Dialect dialect) {
        Map<String, byte[]> seen = new LinkedHashMap<>();
        String overlay = PackBuilder.overlayOf(dialect) + "/";
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            if (!file.getKey().startsWith("lumen_")) seen.put(file.getKey(), file.getValue());
        }
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            if (file.getKey().startsWith(overlay)) seen.put(file.getKey().substring(overlay.length()), file.getValue());
        }
        return seen;
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) out.put(entry.getName(), in.readAllBytes());
        }
        return out;
    }
}
