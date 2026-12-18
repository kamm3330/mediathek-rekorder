package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ZDF über die Schnittstelle der HbbTV-App (hbbtv.zdf.de/legacy-al), wie ZDF_Start/ZDF_getHBBTV_content und
 * ZDFSourcesHBBTV im Kodi-Addon. Liefert direkte MP4-Adressen.
 */
final class Zdf {
    private Zdf() {}

    static List<Node> menu() {
        List<Node> r = new ArrayList<>();
        r.add(coll("Startseite", "Startseite der ZDF Mediathek", Urls.get("ZDF_START")));
        r.add(page("Sendung verpasst", "Sendungen der letzten Tage, mit Senderfilter (ZDF, ZDFneo, ZDFinfo, 3sat, KiKA)",
                special("special:time")));
        r.add(page("Sendungen A-Z", "Alle Sendungen nach Anfangsbuchstaben", special("special:atoz")));
        r.add(Node.folder("Kategorien", "Filme, Serien, Dokus, Comedy, Krimi …", Zdf::categories));
        r.add(coll("Nachrichten und Politik", "", Urls.get("ZDF_NACHRICHTEN")));
        r.add(coll("ZDF-Sportstudio", "Sport im ZDF", Urls.get("ZDF_SPORT")));
        r.add(coll("Barrierearm", "Untertitel, Audiodeskription, Gebärdensprache", Urls.get("ZDF_BARRIEREARM")));
        r.add(coll("ZDFtivi", "Kinderprogramm des ZDF", Urls.get("ZDF_TIVI")));
        return r;
    }

    static String base() { return Urls.get("ZDF_HBBTV"); }

    static String special(String id) { return base() + "special-page?id=" + Net.enc(id); }

    static Node coll(String title, String info, String id) {
        return page(title, info, base() + "curated-collection?id=" + Net.enc(id));
    }

    /** Verpasst einzelner Sender (Senderfilter der HbbTV-App), z. B. ":ZDFneo". */
    static Node missed(String title, String filter) {
        return Node.folder(title, "Sendungen der letzten Tage", () -> {
            JSONArray es = Net.a(Net.json(special("special:time")), "elems");
            List<Node> r = new ArrayList<>();
            for (int i = 0; i < es.length(); i++) {
                JSONArray days = es.getJSONObject(i).optJSONArray("elems");
                if (days == null) continue;
                for (int k = 0; k < days.length(); k++) {
                    JSONObject d = days.getJSONObject(k);
                    String id = Net.s(Net.o(d, "link"), "id");
                    if (id.startsWith("special:time:")) r.add(page(Net.clean(Net.s(d, "titletxt")), title, special(id + filter)));
                }
            }
            return r;
        });
    }

    /** Kategorien = letzter Block der Startseite. */
    private static List<Node> categories() throws Exception {
        JSONObject p = Net.json(base() + "curated-collection?id=" + Net.enc(Urls.get("ZDF_START")));
        JSONArray es = Net.a(p, "elems");
        for (int i = es.length() - 1; i >= 0; i--) {
            JSONObject e = es.getJSONObject(i);
            if (Net.s(e, "title").contains("Kategorien")) return items(Net.a(e, "elems"));
        }
        throw new java.io.IOException("Kategorien nicht gefunden");
    }

    static Node page(String title, String info, String url) { return Node.folder(title, info, () -> page(url)); }

    /** HbbTV-Seite: Blöcke (covers/list) als Ordner, Auswahl-Listen (dropdown) als Ordner, Tagesliste direkt. */
    static List<Node> page(String url) throws Exception {
        JSONObject p = Net.json(url);
        JSONArray es = Net.a(p, "elems");
        List<Node> blocks = new ArrayList<>();
        List<Node> dropdown = new ArrayList<>();
        Set<String> seenDrop = new HashSet<>();
        for (int i = 0; i < es.length(); i++) {
            JSONObject e = es.getJSONObject(i);
            String type = Net.s(e, "type");
            if (type.equals("dropdown")) {
                String prefix = Net.s(e, "pagePrefix");
                JSONArray os = Net.a(e, "options");
                for (int k = 0; k < os.length(); k++) {
                    JSONObject o = os.getJSONObject(k);
                    String id = prefix + Net.s(o, "id");
                    if (!seenDrop.add(id) || id.equals(Net.s(p, "id"))) continue;
                    dropdown.add(page(Net.clean(Net.s(o, "name")), Net.s(e, "noseltxt"), special(id)));
                }
                continue;
            }
            JSONArray items = e.optJSONArray("elems");
            if (items == null || items.length() == 0) continue;
            String title = Net.clean(Net.s(e, "title"));
            if (title.isEmpty()) {
                JSONObject first = items.getJSONObject(0);
                title = Net.s(first, "type").equals("stageitem") ? "Highlights" : Net.clean(Net.s(first, "titletxt"));
            }
            if (title.isEmpty()) title = "Beiträge";
            final JSONArray its = items;
            if (type.equals("list") && dropdownLike(items)) {
                // z. B. Tagesauswahl von „Sendung verpasst“: Einträge sind selbst Seiten
                blocks.addAll(items(its));
                continue;
            }
            blocks.add(Node.folder(title, items.length() + " Beiträge", () -> items(its)));
        }
        List<Node> r = new ArrayList<>();
        if (blocks.size() == 1 && blocks.get(0).kind == Node.Kind.FOLDER && blocks.get(0).loader != null && dropdown.isEmpty()) {
            return blocks.get(0).loader.load();
        }
        r.addAll(blocks);
        if (!dropdown.isEmpty()) {
            if (r.isEmpty()) return dropdown;
            r.add(Node.menu("Auswahl: " + dropdownTitle(p), "Weitere Seiten dieser Liste", dropdown));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    private static String dropdownTitle(JSONObject p) {
        String t = Net.s(p, "__typename");
        if (t.startsWith("special:time")) return "Sender";
        if (t.startsWith("special:atoz")) return "Buchstaben";
        return "weitere";
    }

    private static boolean dropdownLike(JSONArray items) {
        JSONObject first = items.optJSONObject(0);
        return first != null && Net.s(Net.o(first, "link"), "id").startsWith("special:");
    }

    static List<Node> items(JSONArray items) {
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            Node n = item(items.optJSONObject(i));
            if (n != null) r.add(n);
        }
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    private static Node item(JSONObject it) {
        if (it == null) return null;
        JSONObject link = Net.o(it, "link");
        if (link == null) return null;
        String id = Net.s(link, "id"), ltype = Net.s(link, "type"), ctype = Net.s(link, "ctype");
        if (id.isEmpty()) return null;
        String title = Net.clean(Net.s(it, "titletxt"));
        if (title.isEmpty()) title = Net.clean(Net.s(link, "title"));
        String head = Net.clean(Net.s(it, "headtxt"));
        String label = Net.clean(Net.s(it, "headlabel"));
        String line = Net.clean(Net.s(Net.o(it, "infoline"), "text"));
        String foot = Net.clean(Net.s(it, "foottxt"));
        String info = Net.lines(label, head.equals(title) ? "" : head, Net.dots(line, foot), Net.clean(Net.s(it, "text")));
        if (ltype.equals("video")) {
            if (ctype.equalsIgnoreCase("live")) return null; // TV-Livestreams werden hier nicht gebraucht
            String t = title, h = head;
            return Node.video(title, info, () -> video(id, t, h)).img(Net.s(it, "img"));
        }
        String type = Net.s(it, "__typename");
        String kind = type.contains("Series") ? "Serie" : type.contains("Movie") ? "Film" : "";
        return page(title, Net.lines(kind, info), base() + endpoint(type, id) + "?id=" + Net.enc(id)).img(Net.s(it, "img"));
    }

    /** Wie die HbbTV-App die Seitenart in einen Pfad übersetzt. */
    private static String endpoint(String type, String id) {
        if (id.startsWith("special:")) return "special-page";
        String t = type.toLowerCase(Locale.ROOT);
        if (t.equals("metacollection")) return "meta-collection";
        if (t.equals("curatedcollection")) return "curated-collection";
        if (t.contains("smartcollection")) return "smart-collection";
        return t.isEmpty() ? "curated-collection" : t;
    }

    /** Video: MP4-Adressen aus streams[].h264_aac_mp4_http_na_na.main.deu.q1–q5. */
    static Film video(String id, String fallbackTitle, String fallbackHead) throws Exception {
        JSONObject v = Net.json(base() + "video?id=" + Net.enc(id));
        Film f = new Film();
        f.channel = "ZDF";
        JSONObject cpix = Net.o(v, "cpix");
        String bc = findBroadcast(cpix);
        if (!bc.isEmpty()) f.channel = bc;
        f.title = Net.clean(Net.s(v, "title"));
        if (f.title.isEmpty()) f.title = fallbackTitle;
        f.topic = Net.clean(Net.s(v, "head"));
        if (f.topic.isEmpty()) f.topic = fallbackHead;
        f.description = Net.clean(Net.s(v, "text"));
        f.duration = v.optLong("duration", 0);
        f.timestamp = Net.german(Net.s(v, "editorialDate"));
        f.urlHd = f.urlStd = f.urlLow = "";
        JSONArray streams = Net.a(v, "streams");
        for (int i = 0; i < streams.length(); i++) {
            JSONObject s = streams.getJSONObject(i);
            if (!Net.s(s, "kind").isEmpty() && !Net.s(s, "kind").equals("default")) continue; // DGS u. a.
            JSONObject deu = Net.o(Net.o(Net.o(s, "h264_aac_mp4_http_na_na"), "main"), "deu");
            if (deu == null) continue;
            f.urlHd = q(deu, "q4");
            f.urlStd = first(q(deu, "q3"), q(deu, "q2"), f.urlHd);
            f.urlLow = first(q(deu, "q1"), q(deu, "q2"));
            break;
        }
        if (f.urlStd.isEmpty() && f.urlLow.isEmpty()) {
            if (v.optBoolean("livestream", false)) throw new java.io.IOException("Nur als Livestream verfügbar");
            throw new java.io.IOException("Keine Streams verfügbar (evtl. abgelaufen oder nur im Web)");
        }
        if (f.urlStd.isEmpty()) f.urlStd = f.urlLow;
        return f;
    }

    private static String findBroadcast(JSONObject cpix) {
        try {
            return Net.s(cpix.getJSONObject("ati").getJSONObject("data").getJSONObject("customObject"), "broadcast");
        } catch (Exception e) {
            return "";
        }
    }

    private static String q(JSONObject deu, String k) {
        Object o = deu.opt(k);
        if (o instanceof JSONObject) return Net.s((JSONObject) o, "url");
        return o instanceof String ? ((String) o).trim() : "";
    }

    static String first(String... s) {
        for (String x : s) if (x != null && !x.isEmpty()) return x;
        return "";
    }
}
