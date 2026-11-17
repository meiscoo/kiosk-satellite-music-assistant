package net.markandrew.kiosk.music;

import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Optional direct connection to a standalone Music Assistant server (one that is not a
 * Home Assistant app). Pure policy plus the current validated configuration: no HTTP or Android.
 *
 * <p>The server is exposed to the rest of the plugin as one extra server choice with the
 * reserved {@link #SLUG}, so selection, caching and identity checks work unchanged. Ingress
 * sessions never apply to it; requests carry the Music Assistant token as a bearer header.</p>
 */
final class StandaloneServer {
    /** Reserved choice ID. It cannot collide with an HA app panel slug (see DiscoveryPolicy.panels). */
    static final String SLUG = "standalone_ma";

    static final class Config {
        final URI base;
        final String label;
        /** Stable, non-reversible identity for cache keys and change detection. Never the token itself. */
        final String identity;
        // Credential: memory only; never render, persist, or log this field.
        final String token;
        Config(URI base, String token) {
            this.base = base; this.token = token;
            this.label = "Standalone Music Assistant · " + base.getRawAuthority();
            this.identity = "standalone:" + fingerprint(base + "\n" + token);
        }
        boolean same(Config other) { return other != null && base.equals(other.base) && identity.equals(other.identity); }
    }

    private static volatile Config current;

    private StandaloneServer() {}

    /** The validated standalone server, or null when none is configured. */
    static Config current() { return current; }

    static boolean selected(String addon) { return SLUG.equals(addon); }

    /**
     * Validate and apply the standalone settings. A blank URL clears the configuration.
     * Returns true when the effective configuration changed.
     */
    static boolean configure(Object url, Object token) {
        Config next = parse(url, token);
        Config old = current;
        current = next;
        return next == null ? old != null : !next.same(old);
    }

    static Config parse(Object url, Object token) {
        String address = url == null ? "" : String.valueOf(url).trim();
        if (address.isEmpty()) return null;
        return new Config(base(address), token(token == null ? "" : String.valueOf(token).trim()));
    }

    /**
     * Normalise a server address to its base URI ending in "/".
     * HTTPS is accepted for any host. Plain HTTP is accepted only for addresses that stay on a
     * private network: RFC 1918 and Tailscale/CGNAT IPv4 literals, IPv6 unique-local literals,
     * single-label host names and the .local, .lan, .home.arpa, .internal and .ts.net suffixes.
     */
    static URI base(String value) {
        final URI input;
        try { input = new URI(value); } catch (Exception error) { throw invalidUrl(); }
        String scheme = input.getScheme() == null ? "" : input.getScheme().toLowerCase(Locale.ROOT);
        String host = input.getHost();
        if (!("http".equals(scheme) || "https".equals(scheme)) || host == null || host.isEmpty()
            || input.getUserInfo() != null || input.getRawQuery() != null || input.getRawFragment() != null
            || input.getPort() == 0 || input.getPort() > 65535
            || !(input.getRawPath() == null || input.getRawPath().isEmpty() || "/".equals(input.getRawPath())))
            throw invalidUrl();
        host = host.toLowerCase(Locale.ROOT);
        if ("http".equals(scheme) && !privateHost(host))
            throw new IllegalArgumentException("Standalone Music Assistant needs HTTPS unless its address is on a private or Tailscale network.");
        int port = input.getPort();
        if (("https".equals(scheme) && port == 443) || ("http".equals(scheme) && port == 80)) port = -1;
        try { return new URI(scheme, null, host, port, "/", null, null); }
        catch (Exception error) { throw invalidUrl(); }
    }

    static String token(String value) {
        if (value == null || !value.matches("[A-Za-z0-9._~+/=-]{16,512}"))
            throw new IllegalArgumentException("Enter a Music Assistant long-lived token for the standalone server.");
        return value;
    }

    static boolean privateHost(String host) {
        String name = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        if (name.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            int[] octet = new int[4]; String[] part = name.split("\\.");
            for (int i = 0; i < 4; i++) { octet[i] = Integer.parseInt(part[i]); if (octet[i] > 255) return false; }
            return octet[0] == 10 || (octet[0] == 172 && octet[1] >= 16 && octet[1] <= 31)
                || (octet[0] == 192 && octet[1] == 168) || (octet[0] == 100 && octet[1] >= 64 && octet[1] <= 127);
        }
        if (name.contains(":")) {
            if (!name.matches("[0-9a-f:]+")) return false;
            try { return (InetAddress.getByName(name).getAddress()[0] & 0xfe) == 0xfc; }
            catch (Exception error) { return false; }
        }
        if (!name.matches("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*")) return false;
        return !name.contains(".") || name.endsWith(".local") || name.endsWith(".lan") || name.endsWith(".home.arpa")
            || name.endsWith(".internal") || name.endsWith(".ts.net");
    }

    private static IllegalArgumentException invalidUrl() {
        return new IllegalArgumentException("Standalone Music Assistant URL must look like http://192.168.1.20:8095 (no credentials, path or query).");
    }

    private static String fingerprint(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 12; i++) hex.append(String.format(Locale.ROOT, "%02x", digest[i]));
            return hex.toString();
        } catch (Exception error) { throw new IllegalStateException("SHA-256 unavailable"); }
    }
}
