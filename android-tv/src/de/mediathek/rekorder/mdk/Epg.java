package de.mediathek.rekorder.mdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Fernsehprogramm von tvtoday.de (wie EPG.py im Kodi-Addon). Ist ein Enigma2-Receiver eingerichtet, lässt sich der
 * Sender aus dem EPG heraus live ansehen.
 */
public final class Epg {
    private Epg() {}

    /** Sender für „Jetzt im TV“ und „Heute ab 20:15“ (tvtoday-Kürzel), in dieser Reihenfolge. */
    static final String[] MAIN = {"ARD", "ZDF", "RTL", "SAT1", "PRO7", "VOX", "K1", "RTL2", "3SAT", "ARTE", "2NEO", "ZINFO",
            "FES", "ALPHA", "PHOEN", "TAG24", "WDR", "N3", "BR", "HR", "MDR", "RBB", "SWR", "KIKA", "SUPER", "TELE5", "RTL-N",
            "SIXX", "RTLPL", "SAT1G", "PRO7M", "VOXUP", "DMAX", "TLC", "K1DOKU", "N24DOKU", "NTV", "WELT", "SPORT", "EURO"};

    static final class Channel {
        String id, name;
        boolean pub, free, pay;
    }

    private static Map<String, Channel> channels;

    static String api() { return Urls.get("EPG_API"); }

    static synchronized Map<String, Channel> channels() throws Exception {
        if (channels != null) return channels;
        JSONArray a = Net.json(api() + "channels").optJSONArray("list");
        if (a == null) throw new java.io.IOException("tvtoday: keine Senderliste");
        Map<String, Channel> m = new LinkedHashMap<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Channel c = new Channel();
            c.id = Net.s(o, "channelId");
            c.name = Net.clean(Net.s(o, "channelName"));
            c.pub = o.optBoolean("isPublicTv");
            c.free = o.optBoolean("isFreeTv");
            c.pay = o.optBoolean("isPayTv");
            if (!c.id.isEmpty()) m.put(c.id, c);
        }
        channels = m;
        return m;
    }

    static String name(String id) {
        try {
            Channel c = channels().get(id);
            return c != null ? c.name : id;
        } catch (Exception e) {
            return id;
        }
    }

    /** Sendungen; timeFrame: now, prime, evening oder day. Höchstens 40 Sender je Abfrage. */
    static List<JSONObject> broadcasts(List<String> ids, String day, String timeFrame) throws Exception {
        List<JSONObject> r = new ArrayList<>();
        for (int from = 0; from < ids.size(); from += 40) {
            StringBuilder u = new StringBuilder(api()).append("broadcasts?");
            for (String id : ids.subList(from, Math.min(ids.size(), from + 40))) u.append("channelId%5B%5D=").append(Net.enc(id)).append('&');
            u.append("dates%5B%5D=").append(day).append("&timeFrame=").append(timeFrame).append("&limit=9999&offset=0");
            JSONArray it = Net.a(Net.json(u.toString()), "items");
            for (int i = 0; i < it.length(); i++) r.add(it.getJSONObject(i));
        }
        return r;
    }

    static String today() { return Net.isoDay(System.currentTimeMillis() / 1000); }

    // ------------------------------------------------------------------ Menü

    public static Node root() {
        return Node.folder("EPG", "Fernsehprogramm (tvtoday.de)", () -> {
            List<Node> r = new ArrayList<>();
            r.add(Node.folder("Jetzt im TV", "Was gerade läuft · OK: Tagesprogramm des Senders", Epg::now));
            r.add(Node.folder("Heute ab 20:15", "Das Abendprogramm der wichtigsten Sender", Epg::prime));
            r.add(Node.folder("Alle Sender", "192 Sender nach Gruppen · Programm von gestern bis in 6 Tagen", Epg::groups));
            return r;
        });
    }

    private static List<Node> now() throws Exception {
        List<String> ids = java.util.Arrays.asList(MAIN);
        Map<String, JSONObject> by = new HashMap<>();
        for (JSONObject b : broadcasts(ids, today(), "now")) by.putIfAbsent(Net.s(b, "channelId"), b);
        List<Node> r = new ArrayList<>();
        for (String id : MAIN) {
            JSONObject b = by.get(id);
            String ch = name(id);
            if (b == null) {
                r.add(Node.folder(ch + ":  –", "Keine Angaben", () -> days(id)));
                continue;
            }
            long s = Net.iso(Net.s(b, "startDate")), e = Net.iso(Net.s(b, "endDate"));
            String title = pad(ch) + Net.clean(Net.s(b, "title")) + "   bis " + Net.hhmm(e);
            r.add(Node.folder(title, Net.lines(ch, describe(b), progress(s, e), "OK: Tagesprogramm" + (E2.configured() ? " und Live ansehen" : "")),
                    () -> day(id, today())));
        }
        return r;
    }

    private static List<Node> prime() throws Exception {
        List<String> ids = java.util.Arrays.asList(MAIN);
        Map<String, List<JSONObject>> by = new HashMap<>();
        for (JSONObject b : broadcasts(ids, today(), "prime")) {
            by.computeIfAbsent(Net.s(b, "channelId"), k -> new ArrayList<>()).add(b);
        }
        List<Node> r = new ArrayList<>();
        for (String id : MAIN) {
            List<JSONObject> l = by.get(id);
            if (l == null || l.isEmpty()) continue;
            JSONObject b = l.get(0);
            for (JSONObject x : l) { // erste Sendung ab 20:10 (die „20:15“)
                if (Net.hhmm(Net.iso(Net.s(x, "startDate"))).compareTo("20:10") >= 0) { b = x; break; }
            }
            long s = Net.iso(Net.s(b, "startDate"));
            String ch = name(id);
            StringBuilder later = new StringBuilder();
            for (JSONObject x : l) {
                if (x == b || Net.iso(Net.s(x, "startDate")) < s) continue;
                later.append(Net.hhmm(Net.iso(Net.s(x, "startDate")))).append("  ").append(Net.clean(Net.s(x, "title"))).append('\n');
            }
            r.add(Node.folder(pad(ch) + Net.hhmm(s) + "  " + Net.clean(Net.s(b, "title")),
                    Net.lines(ch, describe(b), later.length() > 0 ? "Danach:\n" + later : ""), () -> day(id, today())));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Angaben)", ""));
        return r;
    }

    private static String pad(String ch) { return ch + ":  "; }

    private static List<Node> groups() throws Exception {
        List<Node> pub = new ArrayList<>(), priv = new ArrayList<>(), pay = new ArrayList<>(), other = new ArrayList<>();
        for (Channel c : channels().values()) {
            Node n = Node.folder(c.name, "Programm von gestern bis in 6 Tagen", () -> days(c.id));
            if (c.pub) pub.add(n);
            else if (c.pay) pay.add(n);
            else if (c.free) priv.add(n);
            else other.add(n);
        }
        List<Node> r = new ArrayList<>();
        r.add(Node.menu("Öffentlich-rechtlich", pub.size() + " Sender", pub));
        r.add(Node.menu("Privat (frei empfangbar)", priv.size() + " Sender", priv));
        r.add(Node.menu("Pay-TV", pay.size() + " Sender", pay));
        if (!other.isEmpty()) r.add(Node.menu("Weitere", other.size() + " Sender", other));
        return r;
    }

    private static List<Node> days(String id) {
        List<Node> r = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000;
        for (int i = -1; i <= 6; i++) {
            long t = now + i * 86400L;
            String d = Net.isoDay(t);
            String label = i == -1 ? "Gestern" : i == 0 ? "Heute" : i == 1 ? "Morgen" : Net.day(t);
            if (i >= -1 && i <= 1) label += ", " + Net.day(t).replaceFirst("^\\S+, ", "");
            Node n = Node.folder(label, name(id) + " am " + Net.day(t), () -> day(id, d));
            if (i == 0) n.current = true;
            r.add(n);
        }
        return r;
    }

    /** Tagesprogramm eines Senders; die laufende Sendung ist vorgewählt. Mit Receiver oben „Live ansehen“. */
    private static List<Node> day(String id, String day) throws Exception {
        List<Node> r = new ArrayList<>();
        String ch = name(id);
        String ref = E2.configured() ? receiverRef(ch, id) : null;
        if (ref != null) {
            Node l = Node.live("▶ " + ch + " live ansehen (Receiver)", "Über den Enigma2-Receiver", E2.streamUrl(ref));
            l.label = ch;
            r.add(l);
        }
        long now = System.currentTimeMillis() / 1000;
        for (JSONObject b : broadcasts(java.util.Collections.singletonList(id), day, "day")) {
            long s = Net.iso(Net.s(b, "startDate")), e = Net.iso(Net.s(b, "endDate"));
            boolean running = s <= now && now < e;
            String title = Net.hhmm(s) + "  " + Net.clean(Net.s(b, "title")) + (running ? "   ◄ läuft" : "");
            String info = Net.lines(Net.date(s) + "–" + Net.hhmm(e) + " · " + Net.minutes(e - s), describe(b),
                    running ? progress(s, e) : "");
            Node n;
            if (ref != null && e > now) { // laufend oder künftig: live ansehen bzw. am Receiver aufnehmen
                List<Node> opt = new ArrayList<>();
                if (running) {
                    Node l = Node.live("Live ansehen", "", E2.streamUrl(ref));
                    l.label = ch;
                    opt.add(l);
                }
                String t = Net.clean(Net.s(b, "title"));
                String r0 = ref;
                opt.add(Node.task("● Aufnehmen (Timer am Receiver setzen)", "", () -> E2.addTimerAt(r0, s, e, t)));
                n = Node.choice(title, Net.lines(info, "OK: " + (running ? "live ansehen oder " : "") + "aufnehmen (Receiver)"), opt);
            } else {
                n = Node.note(title, info);
            }
            n.current = running;
            n.label = ch;
            r.add(n);
        }
        if (r.isEmpty() || r.size() == 1 && ref != null) r.add(Node.note("(keine Sendungen)", "tvtoday.de liefert für diesen Tag nichts."));
        return r;
    }

    private static String progress(long s, long e) {
        long now = System.currentTimeMillis() / 1000;
        if (now < s || now >= e || e <= s) return "";
        return "Läuft seit " + Net.minutes(now - s) + ", noch " + Net.minutes(e - now);
    }

    /** Genre, Untertitel, Folge, Land/Jahr, FSK, Kennzeichen. */
    static String describe(JSONObject b) {
        String se = "";
        if (!Net.s(b, "season").isEmpty() || !Net.s(b, "episodeNo").isEmpty()) {
            se = Net.dots(Net.s(b, "season").isEmpty() ? "" : "Staffel " + Net.s(b, "season"),
                    Net.s(b, "episodeNo").isEmpty() ? "" : "Folge " + Net.s(b, "episodeNo"));
        }
        StringBuilder sym = new StringBuilder();
        JSONArray a = Net.a(b, "specialSymbols");
        for (int i = 0; i < a.length(); i++) {
            String x = a.optString(i).toLowerCase(Locale.ROOT);
            String t = x.equals("ut") ? "Untertitel" : x.equals("tipp") ? "Tipp" : x.equals("live") ? "Live" : x.equals("neu") ? "Neu"
                    : x.equals("hd") ? "HD" : x.equals("ad") || x.equals("hf") ? "Hörfassung" : x.equals("dolby") ? "Dolby" : x.toUpperCase(Locale.ROOT);
            sym.append(sym.length() > 0 ? ", " : "").append(t);
        }
        if (b.optBoolean("primetimeTip")) sym.append(sym.length() > 0 ? ", " : "").append("Primetime-Tipp");
        String fsk = Net.s(b, "fsk");
        return Net.lines(Net.clean(Net.s(b, "subtitle")),
                Net.dots(Net.clean(Net.s(b, "genre")), Net.s(b, "artLabel")),
                se,
                Net.dots(Net.s(b, "publicationCountryId"), Net.s(b, "productionYear"), fsk.isEmpty() ? "" : "FSK " + fsk),
                Net.clean(Net.s(b, "showHost")).isEmpty() ? "" : "Moderation: " + Net.clean(Net.s(b, "showHost")),
                sym.length() > 0 ? "Kennzeichen: " + sym : "");
    }

    // ------------------------------------------------------------------ Zuordnung Receiver ↔ tvtoday

    static String norm(String s) {
        String x = s.toLowerCase(Locale.GERMAN).replace("television", "").replace("fernsehen", "");
        x = x.replaceAll("\\b(u?hd|sd|austria|schweiz|deutschland)\\b", "");
        return x.replaceAll("[^a-z0-9äöüß]", "");
    }

    /** tvtoday-Kürzel zu einem Sendernamen des Receivers (exakt, sonst längster passender Anfang). */
    static String matchId(String receiverName) throws Exception {
        String n = norm(receiverName);
        if (n.isEmpty()) return null;
        String best = null;
        int bestLen = 0;
        for (Channel c : channels().values()) {
            for (String k : new String[]{norm(c.name), norm(c.id)}) {
                if (k.length() < 2) continue;
                if (k.equals(n)) return c.id;
                if (k.length() >= 3 && n.startsWith(k) && k.length() > bestLen) { best = c.id; bestLen = k.length(); }
            }
        }
        return best;
    }

    /** Service-Referenz des Receivers zu einem tvtoday-Sender. */
    private static String receiverRef(String chName, String id) {
        try {
            Map<String, String> all = E2.allServices();
            String exact = null, prefix = null;
            for (Map.Entry<String, String> e : all.entrySet()) {
                String m = matchId(e.getKey());
                if (!id.equals(m)) continue;
                if (norm(e.getKey()).equals(norm(chName)) || norm(e.getKey()).equals(norm(id))) { exact = e.getValue(); break; }
                if (prefix == null) prefix = e.getValue();
            }
            return exact != null ? exact : prefix;
        } catch (Exception e) {
            return null;
        }
    }

    /** Für die Senderliste des Receivers: Name → „Jetzt: …“ (wenn der Receiver selbst kein EPG hat). */
    static Map<String, String> nowByName(List<String> names) throws Exception {
        Map<String, String> idByName = new LinkedHashMap<>();
        for (String n : names) {
            String id = matchId(n);
            if (id != null) idByName.put(n, id);
        }
        Map<String, JSONObject> by = new HashMap<>();
        List<String> ids = new ArrayList<>(new java.util.LinkedHashSet<>(idByName.values()));
        if (!ids.isEmpty()) for (JSONObject b : broadcasts(ids, today(), "now")) by.putIfAbsent(Net.s(b, "channelId"), b);
        Map<String, String> r = new HashMap<>();
        for (Map.Entry<String, String> e : idByName.entrySet()) {
            JSONObject b = by.get(e.getValue());
            if (b == null) continue;
            long s = Net.iso(Net.s(b, "startDate")), en = Net.iso(Net.s(b, "endDate"));
            r.put(e.getKey(), Net.lines("Jetzt: " + Net.clean(Net.s(b, "title")) + "  (" + Net.hhmm(s) + "–" + Net.hhmm(en) + ")",
                    describe(b), progress(s, en), "EPG: tvtoday.de (" + name(e.getValue()) + ")"));
        }
        return r;
    }
}
