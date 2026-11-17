package net.markandrew.kiosk.music;

import java.util.*;

/** Pure standalone-server policy: URL and token validation, change detection and server choices. */
public final class StandaloneServerTest {
    static int checks;
    static void check(boolean value) { checks++; if (!value) throw new AssertionError("Standalone server check " + checks); }
    static boolean rejected(Runnable work) { try { work.run(); return false; } catch (IllegalArgumentException expected) { return true; } }
    static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ0ZXN0In0.c2lnbmF0dXJl";

    public static void main(String[] args) {
        // Private and Tailscale addresses may use plain HTTP; the base is normalised to end in "/".
        check(StandaloneServer.base("http://192.168.6.4:8095").toString().equals("http://192.168.6.4:8095/"));
        check(StandaloneServer.base("http://10.0.0.5:8095/").toString().equals("http://10.0.0.5:8095/"));
        check(StandaloneServer.base("http://172.20.1.2:8095").toString().equals("http://172.20.1.2:8095/"));
        check(StandaloneServer.base("http://100.80.4.60:8095").toString().equals("http://100.80.4.60:8095/"));
        check(StandaloneServer.base("HTTP://CabinMA:8095").toString().equals("http://cabinma:8095/"));
        check(StandaloneServer.base("http://music.local:8095").toString().equals("http://music.local:8095/"));
        check(StandaloneServer.base("http://cabinma.tail1234.ts.net:8095").getHost().equals("cabinma.tail1234.ts.net"));
        check(StandaloneServer.base("http://ma.home.arpa").toString().equals("http://ma.home.arpa/"));
        check(StandaloneServer.base("http://[fd7a:115c:a1e0::1]:8095").toString().equals("http://[fd7a:115c:a1e0::1]:8095/"));
        check(StandaloneServer.base("https://music.example.com:443/").toString().equals("https://music.example.com/"));
        check(StandaloneServer.base("https://203.0.113.9:8095").toString().equals("https://203.0.113.9:8095/"));
        // Public addresses need HTTPS; malformed, credential-bearing or path/query URLs are refused.
        check(rejected(() -> StandaloneServer.base("http://music.example.com:8095")));
        check(rejected(() -> StandaloneServer.base("http://203.0.113.9:8095")));
        check(rejected(() -> StandaloneServer.base("http://172.32.0.1:8095")));
        check(rejected(() -> StandaloneServer.base("http://100.128.0.1:8095")));
        check(rejected(() -> StandaloneServer.base("http://[2001:db8::1]:8095")));
        check(rejected(() -> StandaloneServer.base("http://999.168.1.1:8095")));
        check(rejected(() -> StandaloneServer.base("ws://192.168.6.4:8095")));
        check(rejected(() -> StandaloneServer.base("http://user:pass@192.168.6.4:8095")));
        check(rejected(() -> StandaloneServer.base("http://192.168.6.4:8095/api")));
        check(rejected(() -> StandaloneServer.base("http://192.168.6.4:8095/?x=1")));
        check(rejected(() -> StandaloneServer.base("http://192.168.6.4:8095/#x")));
        check(rejected(() -> StandaloneServer.base("192.168.6.4:8095")));
        check(rejected(() -> StandaloneServer.base("http://")));
        // Tokens: bounded, no whitespace or control characters; never part of error text.
        check(StandaloneServer.token(TOKEN).equals(TOKEN));
        check(rejected(() -> StandaloneServer.token("")));
        check(rejected(() -> StandaloneServer.token("short")));
        check(rejected(() -> StandaloneServer.token(TOKEN + " x")));
        check(rejected(() -> StandaloneServer.token(TOKEN + "\n")));
        char[] long_ = new char[513]; Arrays.fill(long_, 'a');
        check(rejected(() -> StandaloneServer.token(new String(long_))));
        try { StandaloneServer.parse("http://192.168.6.4:8095", "bad token value"); check(false); }
        catch (IllegalArgumentException expected) { check(!expected.getMessage().contains("bad token value")); }
        // Blank URL means "not configured", even with a saved token.
        check(StandaloneServer.parse("", TOKEN) == null && StandaloneServer.parse(null, null) == null && StandaloneServer.parse("  ", "") == null);
        check(rejected(() -> StandaloneServer.parse("http://192.168.6.4:8095", "")));
        // Change detection and identity: the identity never contains the token.
        check(StandaloneServer.configure(null, null) == false && StandaloneServer.current() == null);
        check(StandaloneServer.configure("http://192.168.6.4:8095", TOKEN));
        StandaloneServer.Config first = StandaloneServer.current();
        check(first != null && first.base.toString().equals("http://192.168.6.4:8095/") && first.token.equals(TOKEN));
        check(first.identity.startsWith("standalone:") && !first.identity.contains(TOKEN) && first.label.contains("192.168.6.4:8095") && !first.label.contains(TOKEN));
        check(!StandaloneServer.configure(" http://192.168.6.4:8095/ ", TOKEN + " "));
        check(StandaloneServer.configure("http://192.168.6.4:8095", TOKEN + "x"));
        check(!StandaloneServer.current().identity.equals(first.identity));
        check(StandaloneServer.configure("http://192.168.6.5:8095", TOKEN + "x"));
        check(StandaloneServer.selected(StandaloneServer.SLUG) && !StandaloneServer.selected("music_assistant") && !StandaloneServer.selected(""));
        check(IngressPolicy.addon(StandaloneServer.SLUG).equals(StandaloneServer.SLUG));
        // The reserved slug is not an HA panel slug, so a real panel cannot impersonate it.
        Map<String, Object> panels = new HashMap<>();
        Map<String, Object> panel = new HashMap<>(); panel.put("component_name", "app"); panel.put("title", "Music Assistant");
        Map<String, Object> config = new HashMap<>(); config.put("addon", StandaloneServer.SLUG); panel.put("config", config);
        panels.put("x", panel);
        check(DiscoveryPolicy.panels(panels).isEmpty());
        // Server choices: standalone first, then HA apps.
        List<DiscoveryPolicy.Choice> apps = Collections.singletonList(new DiscoveryPolicy.Choice("d5369777_music_assistant", "Music Assistant"));
        List<DiscoveryPolicy.Choice> both = DiscoveryPolicy.withStandalone(StandaloneServer.current(), apps);
        check(both.size() == 2 && both.get(0).id.equals(StandaloneServer.SLUG) && both.get(1).id.equals("d5369777_music_assistant"));
        check(both.get(0).label.startsWith("Standalone Music Assistant · 192.168.6.5:8095"));
        check(DiscoveryPolicy.withStandalone(null, apps).size() == 1);
        check(StandaloneServer.configure("", ""));
        check(StandaloneServer.current() == null);
        System.out.println("PASS: " + checks + " standalone server URL, token, identity and choice checks");
    }
}
