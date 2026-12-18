package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 3sat über die HbbTV-Schnittstelle (hbbtv.zdf.de/3satm), wie my3Sat.py und m3satSourcesHBBTV im Kodi-Addon. */
final class Sat3 {
    private Sat3() {}

    static List<Node> menu() {
        List<Node> r = new ArrayList<>();
        r.add(page("Startseite", "Startseite der 3sat-Mediathek", Urls.get("SAT3_START")));
        r.add(Node.folder("Verpasst", "Sendungen der letzten Tage nach Sendezeit", Sat3::missed));
        r.add(page("Sendungen A-Z | 0-9", "Alle Sendungen nach Anfangsbuchstaben", "special:atoz"));
        r.add(page("Themen", "Themenschwerpunkte", Urls.get("SAT3_THEMEN")));
        r.add(page("Rubriken", "Kultur, Wissen, Gesellschaft, Film, Kabarett …", Urls.get("SAT3_RUBRIKEN")));
        return r;
    }

    static String url(String id) { return Urls.get("SAT3_HBBTV") + Net.enc(id); }

    static Node page(String title, String info, String id) { return Node.folder(title, info, () -> page(id)); }

    static List<Node> page(String id) throws Exception {
        JSONObject p = Net.json(url(id));
        if (p.has("error") && !p.has("elems")) throw new java.io.IOException("3sat: " + Net.s(p, "error"));
        JSONArray es = Net.a(p, "elems");
        List<Node> blocks = new ArrayList<>(), drop = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < es.length(); i++) {
            JSONObject e = es.getJSONObject(i);
            String type = Net.s(e, "type");
            if (type.equals("dropdown")) {
                JSONArray os = Net.a(e, "options");
                for (int k = 0; k < os.length(); k++) {
                    JSONObject o = os.getJSONObject(k);
                    String nid = Net.s(e, "pagePrefix") + Net.s(o, "id");
                    if (seen.add(nid) && !nid.equals(id)) drop.add(page(Net.clean(Net.s(o, "name")), "", nid));
                }
                continue;
            }
            JSONArray items = e.optJSONArray("elems");
            if (items == null || items.length() == 0) continue;
            String title = Net.clean(Net.s(e, "title"));
            if (title.isEmpty()) title = Net.s(e, "variant").equals("stage") ? "Highlights" : "Beiträge";
            final JSONArray its = items;
            blocks.add(Node.folder(title, items.length() + " Beiträge", () -> items(its)));
        }
        if (blocks.size() == 1 && drop.isEmpty()) return blocks.get(0).loader.load();
        List<Node> r = new ArrayList<>(blocks);
        if (!drop.isEmpty()) r.add(Node.menu("Auswahl: weitere Buchstaben", "", drop));
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    static List<Node> items(JSONArray items) {
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            JSONObject link = Net.o(it, "link");
            String id = Net.s(link, "id");
            if (id.isEmpty()) continue;
            String title = Net.clean(Net.s(it, "titletxt"));
            String info = Net.lines(Net.clean(Net.s(it, "headtxt")), Net.dots(Net.clean(Net.s(it, "vidlentxt")),
                    Net.clean(Net.s(it, "foottxt"))), Net.clean(Net.s(it, "text")));
            if (Net.s(link, "type").equals("video")) {
                String t = title;
                r.add(Node.video(title, info, () -> video(id, t)));
            } else {
                r.add(page(title, info, id));
            }
        }
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    /** Verpasst: Programmliste nach Tagen, nur Sendungen mit Video. */
    private static List<Node> missed() throws Exception {
        JSONObject p = Net.json(url(Urls.get("SAT3_VERPASST")));
        JSONArray es = Net.a(p, "elems");
        JSONObject epg = null;
        for (int i = 0; i < es.length() && epg == null; i++) if (Net.s(es.getJSONObject(i), "type").equals("epg")) epg = es.getJSONObject(i);
        if (epg == null) throw new java.io.IOException("3sat: Programmliste nicht gefunden");
        String now = Net.s(epg, "nowKey");
        JSONArray data = Net.a(epg, "data"), days = Net.a(epg, "days");
        List<Node> r = new ArrayList<>();
        for (int d = days.length() - 1; d >= 0; d--) {
            JSONObject day = days.getJSONObject(d);
            String dayId = Net.s(day, "id");
            if (!now.isEmpty() && dayId.compareTo(now.substring(0, Math.min(8, now.length()))) > 0) continue; // Zukunft
            List<Node> items = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) {
                JSONObject x = data.getJSONObject(i);
                if (!Net.s(x, "tkey").startsWith(dayId)) continue;
                String vid = Net.s(x, "vid");
                String title = Net.s(x, "tim") + "  " + Net.clean(Net.s(x, "title"));
                String info = Net.lines(Net.clean(Net.s(x, "head")), Net.dots(Net.s(x, "foot"), Net.s(x, "tim"), Net.s(x, "dur")));
                if (vid.isEmpty()) continue;
                String t = Net.clean(Net.s(x, "title"));
                items.add(Node.video(title, info, () -> video(vid, t)));
            }
            if (items.isEmpty()) continue;
            r.add(Node.menu(Net.s(day, "longname"), items.size() + " Sendungen mit Video", items));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Sendungen)", ""));
        return r;
    }

    /** Video: vidurls.h264_aac_mp4_http_na_na.main.deu.q1–q5. */
    static Film video(String id, String fallbackTitle) throws Exception {
        JSONObject v = Net.json(url(id));
        if (v.has("error")) throw new java.io.IOException("3sat: " + Net.s(v, "error"));
        Film f = new Film();
        f.channel = "3sat";
        f.title = Net.clean(Net.s(v, "title"));
        if (f.title.isEmpty()) f.title = fallbackTitle;
        f.topic = Net.clean(Net.s(v, "brand"));
        if (f.topic.isEmpty()) f.topic = Net.clean(Net.s(v, "head"));
        f.description = Net.clean(Net.s(v, "text"));
        f.duration = v.optLong("duration", 0) / 1000;
        f.timestamp = 0;
        JSONObject deu = Net.o(Net.o(Net.o(Net.o(v, "vidurls"), "h264_aac_mp4_http_na_na"), "main"), "deu");
        f.urlHd = Net.s(deu, "q4");
        f.urlStd = Zdf.first(Net.s(deu, "q3"), Net.s(deu, "q2"), f.urlHd);
        f.urlLow = Zdf.first(Net.s(deu, "q1"), Net.s(deu, "q2"));
        if (f.urlStd.isEmpty() && f.urlLow.isEmpty()) throw new java.io.IOException("Keine Streams verfügbar (evtl. abgelaufen)");
        if (f.urlStd.isEmpty()) f.urlStd = f.urlLow;
        return f;
    }
}
