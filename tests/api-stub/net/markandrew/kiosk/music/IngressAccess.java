package net.markandrew.kiosk.music;
import java.net.URI;
final class IngressAccess {
    static final class Session {
        final URI base;
        final String authHeader, authValue;
        Session(URI base) { this(base, "Cookie", "test-only"); }
        Session(URI base, String authHeader, String authValue) { this.base = base; this.authHeader = authHeader; this.authValue = authValue; }
    }
}
