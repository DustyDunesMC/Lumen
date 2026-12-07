package net.dustydunes.lumen.delivery;

/**
 * How Lumen serves its own pack over HTTP, at {@code /pack.zip}.
 *
 * @param enabled   whether Lumen serves it at all. Off, a host serves the pack elsewhere and gives its link as
 *                  [publicUrl], or merges it into a pack of its own and sends that.
 * @param bind      the address to listen on; blank for every address.
 * @param port      the port to listen on.
 * @param publicUrl the link players are sent. Blank sends them {@code http://127.0.0.1:<port>/pack.zip}, which only
 *                  works for a player on the server's own machine.
 */
public record PackServerOptions(boolean enabled, String bind, int port, String publicUrl) {

    /**
     * On, on every address, port 25602, with no public link.
     */
    public static PackServerOptions defaults() {
        return new PackServerOptions(true, "", 25602, "");
    }

    /**
     * Not served by Lumen: players are sent [publicUrl], or no pack at all when it is blank.
     */
    public static PackServerOptions elsewhere(String publicUrl) {
        return new PackServerOptions(false, "", 25602, publicUrl);
    }

    public PackServerOptions withPort(int port) {
        return new PackServerOptions(this.enabled, this.bind, port, this.publicUrl);
    }

    public PackServerOptions withPublicUrl(String publicUrl) {
        return new PackServerOptions(this.enabled, this.bind, this.port, publicUrl);
    }
}
