package net.dustydunes.lumen.pack;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * A built pack, as {@link PackBuilder#build} made it: the zip and its SHA-1, which a client checks the download against.
 * A host can send it as it is, serve it elsewhere or merge its files into a pack of its own.
 *
 * @param bytes the zip. Never written to; {@link #bytes()} hands out a copy.
 * @param sha1  the zip's SHA-1, in lower case hex.
 */
public record ResourcePack(byte[] bytes, String sha1) {

    /** The id players are sent the pack under, so it goes beside any other pack and a resend replaces it. */
    public static final UUID ID = UUID.nameUUIDFromBytes("uiengine:pack".getBytes(StandardCharsets.UTF_8));

    /**
     * A pack of these bytes, with their SHA-1 worked out.
     */
    public static ResourcePack of(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(bytes);
            return new ResourcePack(bytes.clone(), HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public byte[] bytes() {
        return this.bytes.clone();
    }

    /**
     * The zip's size in bytes, without copying it.
     */
    public int size() {
        return this.bytes.length;
    }
}
