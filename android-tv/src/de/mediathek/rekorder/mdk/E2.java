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
        c.setRequestProperty("User-Agent", "MediathekRekorder (Android TV)");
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

    // ------------------------------------------------------------------ TV-Bereich (Kacheln, Programm, Timer, Aufnahmen)

    /** Senderlogo (Picon) vom Receiver: /picon/1_0_19_2B7A_3F3_1_C00000_0_0_0.png */
    public static String picon(String sref) {
        if (sref == null || sref.isEmpty() || !configured()) return null;
        String[] f = sref.split(":");
        if (f.length < 10) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 10; i++) b.append(i > 0 ? "_" : "").append(f[i]);
        String n = b.toString().replaceAll("_+$", "");
        // Picons gibt es nur als „TV“-Typ 1; Radio/Sondertypen (z. B. 1:0:19) bleiben wie sie sind
        return "http://" + host + "/picon/" + n + ".png";
    }

    /** Ein Sender mit laufender Sendung (für Kacheln). */
    public static final class Service {
        public String name, ref, now = "", info = "";
        public long begin, end;
        public boolean marker;
    }

    /** TV-Bouquets: {Name, Referenz}. */
    public static List<String[]> bouquetList() throws Exception {
        JSONArray bs = Net.a(api("api/getservices"), "services");
        List<String[]> r = new ArrayList<>();
        for (int i = 0; i < bs.length(); i++) {
            JSONObject b = bs.getJSONObject(i);
            r.add(new String[]{Net.clean(Net.s(b, "servicename")), Net.s(b, "servicereference")});
        }
        return r;
    }

    /** Sender eines Bouquets mit laufender Sendung (Receiver-EPG). */
    public static List<Service> serviceList(String bref) throws Exception {
        JSONArray ss = Net.a(api("api/getservices?sRef=" + Net.enc(bref)), "services");
        Map<String, JSONObject> now = new HashMap<>();
        try {
            JSONArray ev = Net.a(api("api/epgnow?bRef=" + Net.enc(bref)), "events");
            for (int i = 0; i < ev.length(); i++) now.put(Net.s(ev.getJSONObject(i), "sref"), ev.getJSONObject(i));
        } catch (Exception ignored) { }
        List<Service> r = new ArrayList<>();
        for (int i = 0; i < ss.length(); i++) {
            JSONObject o = ss.getJSONObject(i);
            Service s = new Service();
            s.name = Net.clean(Net.s(o, "servicename"));
            s.ref = Net.s(o, "servicereference");
            s.marker = s.ref.startsWith("1:64:");
            if (s.ref.isEmpty() || s.name.isEmpty()) continue;
            fillNow(s, now.get(s.ref));
            r.add(s);
        }
        return r;
    }

    private static void fillNow(Service s, JSONObject e) {
        if (e == null) return;
        String t = Net.s(e, "title");
        if (t.isEmpty() || t.equals("N/A")) return;
        s.now = t;
        s.begin = e.optLong("begin_timestamp", 0);
        s.end = s.begin + e.optLong("duration_sec", 0);
        s.info = Net.lines(Net.clean(Net.s(e, "shortdesc")), Net.clean(Net.s(e, "longdesc")));
    }

    /** Laufende Sendung eines einzelnen Senders (für „Zuletzt gesehene Sender“). */
    public static Service now(String name, String ref) {
        Service s = new Service();
        s.name = name;
        s.ref = ref;
        try {
            JSONArray ev = Net.a(api("api/epgservicenow?sRef=" + Net.enc(ref)), "events");
            if (ev.length() > 0) fillNow(s, ev.getJSONObject(0));
        } catch (Exception ignored) { }
        return s;
    }

    /** Programmübersicht: Bouquets → Sender → Sendungen (mit Aufnahme über Timer). */
    public static Node epgRoot() {
        return Node.folder("Programmübersicht", "EPG des Receivers", () -> {
            List<Node> r = new ArrayList<>();
            for (String[] b : bouquetList()) {
                r.add(Node.folder(b[0], "TV-Bouquet", () -> {
                    List<Node> l = new ArrayList<>();
                    for (Service s : serviceList(b[1])) {
                        if (s.marker) { l.add(Node.note("── " + s.name + " ──", "")); continue; }
                        String t = s.now.isEmpty() ? s.name : s.name + ":  " + s.now;
                        l.add(channelEpg(t, s.name, s.ref).img(picon(s.ref)));
                    }
                    if (l.isEmpty()) l.add(Node.note("(keine Sender)", ""));
                    return l;
                }));
            }
            if (r.isEmpty()) r.add(Node.note("(keine Bouquets)", ""));
            return r;
        });
    }

    /** Ordner mit dem Programm eines Senders. */
    public static Node channelEpg(String title, String name, String ref) {
        return Node.folder(title, "Programm von " + name + " (EPG des Receivers)\nOK: Sendungen · Aufnahme per Timer", () -> events(name, ref));
    }

    /** Sendungen eines Senders laut Receiver-EPG; OK = Auswahl (live ansehen, aufnehmen). */
    private static List<Node> events(String name, String ref) throws Exception {
        JSONArray ev = Net.a(api("api/epgservice?sRef=" + Net.enc(ref)), "events");
        java.util.Set<String> timers = new java.util.HashSet<>();
        try {
            JSONArray ts = Net.a(api("api/timerlist"), "timers");
            for (int i = 0; i < ts.length(); i++) {
                JSONObject t = ts.getJSONObject(i);
                timers.add(Net.s(t, "serviceref") + "|" + t.optLong("eit", -1));
                timers.add(Net.s(t, "serviceref") + "@" + t.optLong("begin", 0) / 60);
            }
        } catch (Exception ignored) { }
        long now = System.currentTimeMillis() / 1000;
        List<Node> r = new ArrayList<>();
        Node live = Node.live("▶ " + name + " live ansehen", "Über den Receiver", streamUrl(ref));
        live.label = name;
        r.add(live);
        String day = "";
        for (int i = 0; i < ev.length(); i++) {
            JSONObject e = ev.getJSONObject(i);
            long b = e.optLong("begin_timestamp", 0), d = e.optLong("duration_sec", 0), id = e.optLong("id", -1);
            String t = Net.clean(Net.s(e, "title"));
            if (b <= 0 || t.isEmpty() || b + d <= now) continue;
            String dd = Net.day(b);
            if (!dd.equals(day)) {
                day = dd;
                r.add(Node.note("── " + dd + " ──", ""));
            }
            boolean running = b <= now;
            boolean planned = timers.contains(ref + "|" + id);
            String title = Net.hhmm(b) + "  " + (planned ? "● " : "") + t + (running ? "   ◄ läuft" : "");
            String info = Net.lines(Net.date(b) + "–" + Net.hhmm(b + d) + " · " + Net.minutes(d),
                    planned ? "● Aufnahme ist geplant (Timer am Receiver)" : "",
                    Net.clean(Net.s(e, "shortdesc")), Net.clean(Net.s(e, "longdesc")));
            List<Node> opt = new ArrayList<>();
            if (running) {
                Node l = Node.live("Live ansehen", "", streamUrl(ref));
                l.label = name;
                opt.add(l);
            }
            if (!planned) {
                Node rec = Node.task("● Aufnehmen (Timer am Receiver setzen)", "", () -> addTimer(ref, id, t));
                rec.reload = true;
                opt.add(rec);
            } else {
                Node del = Node.task("Timer löschen", "", () -> deleteTimerFor(ref, id));
                del.confirm = "Timer für „" + t + "“ löschen?";
                del.reload = true;
                opt.add(del);
            }
            Node c = Node.choice(title, info, opt);
            c.current = running;
            r.add(c);
        }
        if (r.size() == 1) r.add(Node.note("(keine Sendungen im EPG des Receivers)", ""));
        return r;
    }

    /** OpenWebif-Antwort {result, message} prüfen. */
    private static String result(JSONObject o, String ok) throws Exception {
        if (!o.optBoolean("result", false)) throw new IOException(Net.s(o, "message").isEmpty() ? "Receiver lehnt ab" : Net.s(o, "message"));
        String m = Net.s(o, "message");
        return m.isEmpty() ? ok : m;
    }

    /** Aufnahme einer Sendung aus dem Receiver-EPG (Vor-/Nachlauf wie am Receiver eingestellt). */
    public static String addTimer(String ref, long eventId, String title) throws Exception {
        result(api("api/timeraddbyeventid?sRef=" + Net.enc(ref) + "&eventid=" + eventId + "&justplay=0"), "");
        return "Aufnahme geplant: " + title;
    }

    /** Aufnahme nach Uhrzeit (z. B. aus dem tvtoday-EPG): passende Sendung im Receiver-EPG, sonst Zeit mit Puffer. */
    public static String addTimerAt(String ref, long begin, long end, String title) throws Exception {
        try {
            JSONArray ev = Net.a(api("api/epgservice?sRef=" + Net.enc(ref)), "events");
            for (int i = 0; i < ev.length(); i++) {
                JSONObject e = ev.getJSONObject(i);
                long b = e.optLong("begin_timestamp", 0);
                if (Math.abs(b - begin) <= 10 * 60 && e.optLong("id", -1) >= 0) return addTimer(ref, e.optLong("id"), title);
            }
        } catch (IOException ignored) { }
        String q = "api/timeradd?sRef=" + Net.enc(ref) + "&begin=" + (begin - 300) + "&end=" + (end + 600)
                + "&name=" + Net.enc(title) + "&description=&justplay=0&afterevent=3";
        result(api(q), "");
        return "Aufnahme geplant (nach Uhrzeit, 5 Min. Vorlauf, 10 Min. Nachlauf): " + title;
    }

    private static String deleteTimerFor(String ref, long eventId) throws Exception {
        JSONArray ts = Net.a(api("api/timerlist"), "timers");
        for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.getJSONObject(i);
            if (Net.s(t, "serviceref").equals(ref) && t.optLong("eit", -2) == eventId) {
                return deleteTimer(ref, t.optLong("begin"), t.optLong("end"), Net.s(t, "name"));
            }
        }
        throw new IOException("Timer nicht gefunden");
    }

    private static String deleteTimer(String ref, long begin, long end, String name) throws Exception {
        result(api("api/timerdelete?sRef=" + Net.enc(ref) + "&begin=" + begin + "&end=" + end), "");
        return "Timer gelöscht: " + name;
    }

    /** Geplante Aufnahmen (Timer) des Receivers. */
    public static Node timersRoot() {
        return Node.folder("Timer", "Geplante Aufnahmen am Receiver", () -> {
            JSONArray ts = Net.a(api("api/timerlist"), "timers");
            List<Node> r = new ArrayList<>();
            for (int i = 0; i < ts.length(); i++) {
                JSONObject t = ts.getJSONObject(i);
                String ref = Net.s(t, "serviceref"), name = Net.clean(Net.s(t, "name")), ch = Net.clean(Net.s(t, "servicename"));
                long b = t.optLong("begin"), e = t.optLong("end");
                int state = t.optInt("state", 0);
                String st = t.optInt("disabled", 0) == 1 ? "deaktiviert" : state == 2 ? "● nimmt gerade auf" : state == 3 ? "beendet" : "geplant";
                String info = Net.lines(ch, Net.date(b) + "–" + Net.hhmm(e) + " · " + Net.minutes(e - b), "Status: " + st,
                        Net.clean(Net.s(t, "description")), Net.clean(Net.s(t, "descriptionextended")));
                Node del = Node.task("Timer löschen", "", () -> deleteTimer(ref, b, e, name));
                del.confirm = "Timer „" + name + "“ (" + ch + ", " + Net.date(b) + ") löschen?";
                del.reload = true;
                List<Node> opt = new ArrayList<>();
                opt.add(del);
                r.add(Node.choice(Net.date(b).replaceFirst("^\\S+ ", "") + "  " + (state == 2 ? "● " : "") + name + "  · " + ch, info, opt)
                        .img(picon(ref)));
            }
            if (r.isEmpty()) r.add(Node.note("(keine Timer)", "Aufnahmen lassen sich in der Programmübersicht oder im EPG planen."));
            return r;
        });
    }

    /** Aufnahme auf dem Receiver. */
    public static final class Movie {
        public String title, file, channel, info, length;
        public long time, size;
    }

    public static List<Movie> movies() throws Exception {
        JSONArray ms = Net.a(api("api/movielist"), "movies");
        List<Movie> r = new ArrayList<>();
        for (int i = 0; i < ms.length(); i++) {
            JSONObject o = ms.getJSONObject(i);
            Movie m = new Movie();
            m.file = Net.s(o, "filename");
            m.title = Net.clean(Net.s(o, "eventname"));
            if (m.title.isEmpty()) m.title = Net.s(o, "filename_stripped");
            m.channel = Net.clean(Net.s(o, "servicename"));
            m.time = o.optLong("recordingtime", 0);
            m.length = Net.s(o, "length");
            m.info = Net.lines(Net.clean(Net.s(o, "description")), Net.clean(Net.s(o, "descriptionExtended")));
            m.size = o.optLong("filesize", 0);
            r.add(m);
        }
        r.sort((a, b) -> Long.compare(b.time, a.time));
        return r;
    }

    /** Aufnahme als Datei-Stream vom Webinterface. */
    public static String fileUrl(String path) { return "http://" + host + "/file?file=" + Net.enc(path).replace("+", "%20"); }

    /** Aufnahmen des Receivers, neueste zuerst. */
    public static Node moviesRoot() {
        return Node.folder("Aufnahmen", "Aufnahmen auf dem Receiver", () -> {
            Map<String, String> refs = new HashMap<>();
            try { refs = allServices(); } catch (Exception ignored) { }
            List<Node> r = new ArrayList<>();
            for (Movie m : movies()) {
                String info = Net.lines(Net.dots(m.channel, Net.date(m.time), m.length.isEmpty() ? "" : m.length + " Min."), m.info, m.file);
                Node n = Node.file((m.time > 0 ? Net.date(m.time).replaceFirst("^\\S+ ", "").substring(0, 6) + "  " : "") + m.title
                        + (m.channel.isEmpty() ? "" : "  · " + m.channel), Net.lines(info, "OK: Abspielen"), fileUrl(m.file));
                n.label = m.title;
                r.add(n.img(picon(refs.get(m.channel))));
            }
            if (r.isEmpty()) r.add(Node.note("(keine Aufnahmen)", ""));
            return r;
        });
    }

    // ------------------------------------------------------------------ Zuordnung für das EPG

    private static Map<String, String> allCache;

    /** Alle TV-Sender des Receivers: Name → Service-Referenz (erste Fundstelle). */
    public static synchronized Map<String, String> allServices() throws Exception {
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
