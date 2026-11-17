package net.markandrew.kiosk.music;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

/** Standalone sessions through the real IngressAccess and DiscoveryAccess: no HA Supervisor, no network. */
public final class StandaloneAccessTest {
    static int checks;
    static void check(boolean value) { checks++; if (!value) throw new AssertionError("Standalone access check " + checks); }
    static Map<String, Object> map(Object... pairs) { Map<String, Object> r = new HashMap<>(); for (int i = 0; i < pairs.length; i += 2) r.put((String) pairs[i], pairs[i + 1]); return r; }
    static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ0ZXN0In0.c2lnbmF0dXJl";

    static final class Host implements PluginHost {
        final List<String> calls = new ArrayList<>();
        boolean panelsDenied;
        public void executeCommand(String cmd, Map<String, Object> args, CommandCallback cb) {
            calls.add("sdk:" + cmd); cb.onResult(true, map("homeAssistantUrl", "https://ha.example/"), null);
        }
        public void haCall(Map<String, Object> msg, CommandCallback cb) {
            String type = String.valueOf(msg.get("type")); calls.add(type);
            if (type.equals("auth/current_user")) { cb.onResult(true, map("id", "user"), null); return; }
            if (type.equals("get_panels")) {
                if (panelsDenied) { cb.onResult(false, map("code", "unauthorized"), "denied"); return; }
                cb.onResult(true, map("ma", map("component_name", "app", "title", "Music Assistant", "config", map("addon", "d5369777_music_assistant"))), null);
                return;
            }
            String path = String.valueOf(msg.get("endpoint"));
            if (path.endsWith("/info")) cb.onResult(true, map("ingress", true, "ingress_url", "/api/hassio_ingress/fixture-path"), null);
            else cb.onResult(true, map("session", "fixture-session"), null);
        }
    }

    public static void main(String[] args) {
        Host host = new Host(); IngressAccess access = new IngressAccess(host);
        IngressAccess.Session[] result = {null}; String[] error = {""};

        // Selected but not configured: a clear message and no HA traffic.
        StandaloneServer.configure(null, null);
        access.ensure(StandaloneServer.SLUG, () -> true, s -> result[0] = s, e -> error[0] = e);
        check(result[0] == null && error[0].contains("not configured") && host.calls.isEmpty());

        // Configured: a bearer session on the MA base, built without any HA or Supervisor call.
        StandaloneServer.configure("http://192.168.6.4:8095", TOKEN); error[0] = "";
        access.ensure(StandaloneServer.SLUG, () -> true, s -> result[0] = s, e -> error[0] = e);
        check(result[0] != null && error[0].isEmpty() && host.calls.isEmpty());
        check(result[0].standalone() && result[0].base.toString().equals("http://192.168.6.4:8095/"));
        check(result[0].base.resolve("api").toString().equals("http://192.168.6.4:8095/api"));
        check(result[0].base.resolve("imageproxy?path=x").toString().startsWith(result[0].base + "imageproxy"));
        check(result[0].authHeader.equals("Authorization") && result[0].authValue.equals("Bearer " + TOKEN));
        check(!result[0].userId.contains(TOKEN) && result[0].addon.equals(StandaloneServer.SLUG));

        // Same settings reuse the same session instance (receiver verification compares instances), past the Ingress expiry.
        IngressAccess.Session first = result[0];
        access.ensure(StandaloneServer.SLUG, () -> true, s -> result[0] = s, e -> error[0] = e);
        check(result[0] == first);
        // A new token or URL always yields a new session.
        StandaloneServer.configure("http://192.168.6.4:8095", TOKEN + "x");
        access.ensure(StandaloneServer.SLUG, () -> true, s -> result[0] = s, e -> error[0] = e);
        check(result[0] != first && result[0].authValue.equals("Bearer " + TOKEN + "x"));
        // A stale caller is ignored without callbacks.
        error[0] = ""; access.ensure(StandaloneServer.SLUG, () -> false, s -> { throw new AssertionError(); }, e -> error[0] = e); check(error[0].isEmpty());

        // Switching to an HA app replaces the standalone session without a spurious "identity changed" failure.
        error[0] = ""; result[0] = null;
        access.ensure("d5369777_music_assistant", () -> true, s -> result[0] = s, e -> error[0] = e);
        check(result[0] != null && error[0].isEmpty() && !result[0].standalone() && result[0].authHeader.equals("Cookie"));
        check(result[0].authValue.equals("ingress_session=fixture-session"));

        // Discovery: a configured standalone server is offered first and wins when no server is chosen.
        DiscoveryAccess discovery = new DiscoveryAccess(host);
        List<List<DiscoveryPolicy.Choice>> choices = new ArrayList<>(); String[] picked = {""};
        discovery.addons(() -> true, choices::add, e -> error[0] = e);
        check(choices.size() == 1 && choices.get(0).size() == 2 && choices.get(0).get(0).id.equals(StandaloneServer.SLUG));
        host.panelsDenied = true; choices.clear(); error[0] = "";
        discovery.addons(() -> true, choices::add, e -> error[0] = e);
        check(error[0].isEmpty() && choices.size() == 1 && choices.get(0).size() == 1 && choices.get(0).get(0).id.equals(StandaloneServer.SLUG));
        int before = host.calls.size();
        discovery.resolveAddon("", () -> true, id -> picked[0] = id, e -> error[0] = e);
        check(picked[0].equals(StandaloneServer.SLUG) && host.calls.size() == before);
        discovery.resolveAddon("d5369777_music_assistant", () -> true, id -> picked[0] = id, e -> error[0] = e);
        check(picked[0].equals("d5369777_music_assistant"));

        // Without a standalone server, discovery is unchanged and a saved standalone choice explains itself.
        StandaloneServer.configure("", ""); host.panelsDenied = false; choices.clear(); picked[0] = ""; error[0] = "";
        discovery.addons(() -> true, choices::add, e -> error[0] = e);
        check(choices.size() == 1 && choices.get(0).size() == 1 && choices.get(0).get(0).id.equals("d5369777_music_assistant"));
        discovery.resolveAddon(StandaloneServer.SLUG, () -> true, id -> picked[0] = id, e -> error[0] = e);
        check(picked[0].isEmpty() && error[0].contains("not configured"));
        System.out.println("PASS: " + checks + " standalone session, discovery and switching checks");
    }
}
