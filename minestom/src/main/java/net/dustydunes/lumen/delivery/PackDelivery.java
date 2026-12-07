package net.dustydunes.lumen.delivery;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.dustydunes.lumen.pack.PackServer;
import net.dustydunes.lumen.pack.ResourcePack;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.resource.ResourcePackStatus;
import net.kyori.adventure.text.Component;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lumen's pack on its way to players: served from Lumen's own HTTP server or a host's link, sent to a player beside any
 * other pack (never in place of one), and which players have it loaded, so walls and views know whom to draw for.
 *
 * <p>The link carries the pack's SHA-1 in its query, so no cache between the client and the server hands out an older
 * pack. Safe from any thread.
 */
@Slf4j
public final class PackDelivery implements AutoCloseable {

    @Getter
    private final ResourcePack pack;

    private final boolean required;

    private final Component prompt;

    private final @Nullable PackServer server;

    private final @Nullable String url;

    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();

    /**
     * Starts serving [pack] if [options] say so.
     *
     * @throws UncheckedIOException if Lumen should serve it and cannot listen on the port.
     */
    public PackDelivery(ResourcePack pack, PackServerOptions options, boolean required, Component prompt) {
        this.pack = pack;
        this.required = required;
        this.prompt = prompt;

        if (options.enabled()) {
            try {
                this.server = new PackServer(options.bind(), options.port(), pack::bytes);
            } catch (IOException e) {
                throw new UncheckedIOException("Could not serve the resource pack on port " + options.port(), e);
            }

            String local = "http://127.0.0.1:" + this.server.port() + PackServer.PATH;
            this.url = options.publicUrl().isBlank() ? local : options.publicUrl();
            if (options.publicUrl().isBlank()) log.warn("The resource pack has no public link, so players are sent {}, which only works for a player on this machine", local);
        } else {
            this.server = null;
            this.url = options.publicUrl().isBlank() ? null : options.publicUrl();
        }
    }

    /**
     * Sends [player] the pack, beside whatever packs they have. Nothing when there is no link to send.
     */
    public void send(Player player) {
        if (this.url == null) return;

        String separator = this.url.contains("?") ? "&" : "?";
        URI link = URI.create(this.url + separator + "v=" + this.pack.sha1());
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(ResourcePack.ID, link, this.pack.sha1());
        ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .replace(false)
                .required(this.required)
                .prompt(this.prompt)
                .build();
        player.sendResourcePacks(request);
    }

    /**
     * Whether [player]'s client has the pack loaded.
     */
    public boolean has(Player player) {
        return this.loaded.contains(player.getUuid());
    }

    /**
     * [player]'s client says [status] about pack [id].
     *
     * @return whether it was about Lumen's pack.
     */
    public boolean status(Player player, UUID id, ResourcePackStatus status) {
        if (!ResourcePack.ID.equals(id)) return false;

        switch (status) {
            case SUCCESSFULLY_LOADED -> this.loaded.add(player.getUuid());
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> this.loaded.remove(player.getUuid());
            default -> {
            }
        }
        return true;
    }

    /**
     * [player] left: their client's packs went with them.
     */
    public void left(Player player) {
        this.loaded.remove(player.getUuid());
    }

    @Override
    public void close() {
        if (this.server != null) this.server.close();
    }
}
