package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Enigma2-Receiver über OpenWebif (api/getservices, api/epgnow …). Wiedergabe über den Stream-Port (Vorgabe 8001):
 * http://host:8001/&lt;Service-Referenz&gt;.
 */
public final class E2 {
    private E2() {}

    private static final String RADIO = "1:7:2:0:0:0:0:0:0:0:(type == 2) FROM BOUQUET \"bouquets.radio\" ORDER BY bouquet";
    private static final int TIMEOUT = 8000;

    /** Werden von der Oberfläche aus den Einstellungen gesetzt. */
    public static volatile String host = "", user = "", pass = "";
    public static volatile int streamPort = 8001;

    public static boolean configured() { return !host.trim().isEmpty(); }

    public static void configure(String h, String u, String p, int port) {
        host = h == null ? "" : h.trim().replaceFirst("^https?://", "").replaceAll("/+$", "");
        user = u == null ? "" : u.trim();
        pass = p == null ? "" : p;
        streamPort = port > 0 ? port : 8001;
        synchronized (E2.class) { allCache = null; }
    }

    /** Host ohne Port (für den Stream-Port). */
    private static String hostOnly() {
        String h = host;
        if (h.startsWith("[")) return h.substring(0, h.indexOf(']') + 1);
        int c = h.indexOf(':');
        return c > 0 ? h.substring(0, c) : h;
    }

    public static String streamUrl(String sref) {
        return "http://" + hostOnly() + ":" + streamPort + "/" + sref.replace(" ", "%20").replace("\"", "%22");
    }

    // ------------------------------------------------------------------ OpenWebif

    static JSONObject api(String pathAndQuery) throws Exception {
        if (!configured()) throw new IOException("Kein Enigma2-Receiver eingerichtet (Einstellungen → Enigma2-Receiver)");
        HttpURLConnection c = (HttpURLConnection) new URL("http://" + host + "/" + pathAndQuery).openConnection();
        c.setConnectTimeout(TIMEOUT);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "MediathekRekorder (Linux)");
        if (!user.isEmpty()) {
            String t = java.util.Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
            c.setRequestProperty("Authorization", "Basic " + t);
        }
        try {
            int code = c.getResponseCode();
            if (code == 401) throw new IOException("Receiver: Benutzer oder Passwort falsch (HTTP 401)");
            if (code != 200) throw new IOException("Receiver antwortet mit HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                return new JSONObject(new String(Http.readAll(in, 16 * 1024 * 1024), StandardCharsets.UTF_8));
            }
        } finally {
            c.disconnect();
        }
    }

    /** Verbindungstest für die Einstellungen: Gerät, Image, Bouquets, Stream-Port. */
    public static String test() throws Exception {
        StringBuilder r = new StringBuilder();
        JSONObject info = Net.o(api("api/about"), "info");
        r.append("✓ Receiver erreichbar und angemeldet\n");
        r.append("   ").append(Net.dots(Net.s(info, "brand") + " " + Net.s(info, "model"),
                Net.s(info, "friendlyimagedistro") + " " + Net.s(info, "imagever"), Net.s(info, "webifver"))).append('\n');
        JSONObject st = api("api/statusinfo");
        boolean standby = "true".equals(Net.s(st, "inStandby"));
        r.append("   ").append(standby ? "Im Standby" : "Läuft: " + Net.s(st, "currservice_name")).append('\n');
        JSONArray b = Net.a(api("api/getservices"), "services");
        r.append("✓ ").append(b.length()).append(" TV-Bouquets");
        if (b.length() > 0) {
            JSONArray s = Net.a(api("api/getservices?sRef=" + Net.enc(Net.s(b.getJSONObject(0), "servicereference"))), "services");
            r.append(", im ersten (").append(Net.clean(Net.s(b.getJSONObject(0), "servicename"))).append(") ").append(s.length()).append(" Sender");
        }
        r.append('\n');
        try (Socket so = new Socket()) {
            so.connect(new InetSocketAddress(hostOnly(), streamPort), TIMEOUT);
            r.append("✓ Stream-Port ").append(streamPort).append(" erreichbar\n");
        } catch (IOException e) {
            r.append("✗ Stream-Port ").append(streamPort).append(" nicht erreichbar – Wiedergabe wird nicht gehen\n");
        }
        return r.toString();
    }

    // ------------------------------------------------------------------ Menü

    public static Node root() {
        return Node.folder("E2", "Sender vom Enigma2-Receiver", () -> {
            List<Node> r = bouquets(false);
            r.add(Node.folder("Radio", "Radio-Bouquets des Receivers", () -> bouquets(true)));
            return r;
        });
    }

    private static List<Node> bouquets(boolean radio) throws Exception {
        JSONArray bs = Net.a(api("api/getservices" + (radio ? "?sRef=" + Net.enc(RADIO) : "")), "services");
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < bs.length(); i++) {
            JSONObject b = bs.getJSONObject(i);
            String ref = Net.s(b, "servicereference"), name = Net.clean(Net.s(b, "servicename"));
            r.add(Node.folder(name, radio ? "Radio-Bouquet" : "TV-Bouquet", () -> services(ref, radio)));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Bouquets)", "Der Receiver liefert keine Senderlisten."));
        return r;
    }

    /** Sender eines Bouquets; Infos: laufende Sendung vom Receiver, sonst von tvtoday.de. */
    private static List<Node> services(String bref, boolean radio) throws Exception {
        JSONArray ss = Net.a(api("api/getservices?sRef=" + Net.enc(bref)), "services");
        Map<String, String> now = new HashMap<>();
        try {
            JSONArray ev = Net.a(api("api/epgnow?bRef=" + Net.enc(bref)), "events");
            for (int i = 0; i < ev.length(); i++) {
                JSONObject e = ev.getJSONObject(i);
                String t = Net.s(e, "title");
                if (t.isEmpty() || t.equals("N/A")) continue;
                long b = e.optLong("begin_timestamp", 0), d = e.optLong("duration_sec", 0);
                now.put(Net.s(e, "sref"), Net.lines("Jetzt: " + t + (b > 0 ? "  (" + Net.hhmm(b) + "–" + Net.hhmm(b + d) + ")" : ""),
                        Net.clean(Net.s(e, "shortdesc")), Net.clean(Net.s(e, "longdesc"))));
            }
        } catch (Exception ignored) { }
        Map<String, String> tv = new HashMap<>();
        if (!radio) { // Lücken im Receiver-EPG mit tvtoday.de füllen
            List<String> names = new ArrayList<>();
            for (int i = 0; i < ss.length(); i++) {
                JSONObject o = ss.getJSONObject(i);
                if (!now.containsKey(Net.s(o, "servicereference"))) names.add(Net.clean(Net.s(o, "servicename")));
            }
            try {
                tv = Epg.nowByName(names);
            } catch (Exception ignored) { }
        }
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < ss.length(); i++) {
            JSONObject s = ss.getJSONObject(i);
            String ref = Net.s(s, "servicereference"), name = Net.clean(Net.s(s, "servicename"));
            if (ref.startsWith("1:64:")) { // Trenner im Bouquet
                r.add(Node.note("── " + name + " ──", ""));
                continue;
            }
            if (ref.isEmpty() || name.isEmpty()) continue;
            String info = now.get(ref);
            if (info == null) info = tv.get(name);
            int prog = s.optInt("program", 0);
            String foot = prog > 0 ? "Programm-Nr. " + prog : "";
            if (radio) r.add(Node.radio(name, Net.lines(info, foot), streamUrl(ref)));
            else r.add(Node.live(name, Net.lines(info == null ? "(kein EPG)" : info, foot), streamUrl(ref)));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Sender)", ""));
        return r;
    }

    // ------------------------------------------------------------------ Zuordnung für das EPG

    private static Map<String, String> allCache;

    /** Alle TV-Sender des Receivers: Name → Service-Referenz (erste Fundstelle). */
    static synchronized Map<String, String> allServices() throws Exception {
        if (allCache != null) return allCache;
        Map<String, String> m = new LinkedHashMap<>();
        JSONArray bs = Net.a(api("api/getallservices"), "services");
        for (int i = 0; i < bs.length(); i++) {
            JSONArray sub = Net.a(bs.getJSONObject(i), "subservices");
            for (int k = 0; k < sub.length(); k++) {
                JSONObject s = sub.getJSONObject(k);
                String ref = Net.s(s, "servicereference");
                if (ref.startsWith("1:64:") || ref.isEmpty()) continue;
                m.putIfAbsent(Net.clean(Net.s(s, "servicename")), ref);
            }
        }
        allCache = m;
        return m;
    }
}
