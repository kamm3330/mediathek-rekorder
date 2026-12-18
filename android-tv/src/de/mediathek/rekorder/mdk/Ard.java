package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** ARD-Mediathek (auch HbbTV) über die page-gateway-Schnittstelle (wie ARDnew.py im Kodi-Addon). */
final class Ard {
    private Ard() {}

    /** Sender wie im Addon (ARDSender): Anzeigename, Kürzel der Schnittstelle. */
    static final String[][] SENDERS = {{"ARD-Alle", "ard"}, {"Das Erste", "daserste"}, {"BR", "br"}, {"HR", "hr"},
            {"MDR", "mdr"}, {"NDR", "ndr"}, {"Radio Bremen", "radiobremen"}, {"RBB", "rbb"}, {"SR", "sr"}, {"SWR", "swr"},
            {"WDR", "wdr"}, {"ONE", "one"}, {"ARD-alpha", "alpha"}, {"tagesschau24", "tagesschau24"}, {"phoenix", "phoenix"},
            {"KiKA", "kika"}, {"funk", "funk"}};

    static String home(String code) { return Urls.get("ARD_API") + "pages/" + code + "/home?embedded=false"; }

    /** Seite (pages/…): jedes Widget ein Ordner; nur ein Widget → gleich dessen Beiträge. */
    static Node page(String title, String info, String url) { return Node.folder(title, info, () -> page(url)); }

    private static String path(String u) {
        int q = u.indexOf('?');
        return q < 0 ? u : u.substring(0, q);
    }

    static List<Node> page(String url) throws Exception {
        JSONObject p = Net.json(url);
        JSONArray ws = Net.a(p, "widgets");
        List<JSONObject> keep = new ArrayList<>();
        for (int i = 0; i < ws.length(); i++) {
            JSONObject w = ws.getJSONObject(i);
            String type = Net.s(w, "type");
            String self = Net.s(Net.o(Net.o(w, "links"), "self"), "href");
            if (type.startsWith("player_")) continue; // Videoseite: Player-Widget ist kein Menü
            if (self.contains("{") || type.equals("banner")) continue; // regionale Platzhalter, Werbung
            keep.add(w);
        }
        if (keep.size() == 1) return teasers(keep.get(0), url, url);
        // Navigations-Widgets (Unterseiten) nach hinten, Inhalte zuerst
        List<JSONObject> nav = new ArrayList<>();
        for (JSONObject w : keep) if (Net.s(w, "type").equals("navigation")) nav.add(w);
        keep.removeAll(nav);
        keep.addAll(nav);
        List<Node> r = new ArrayList<>();
        for (JSONObject w : keep) {
            String self = Net.s(Net.o(Net.o(w, "links"), "self"), "href");
            String title = Net.clean(Net.s(w, "title"));
            if (title.isEmpty()) title = Net.s(w, "type").equals("stage") ? "Highlights" : "Beiträge";
            if (Net.s(w, "type").equals("navigation")) title = "Unterseiten: " + title;
            JSONObject pg = Net.o(w, "pagination");
            int n = pg != null ? pg.optInt("totalElements", 0) : Net.a(w, "teasers").length();
            String info = n > 0 ? n + " Beiträge" : "";
            if (Net.a(w, "teasers").length() > 0 && self.isEmpty()) {
                r.add(Node.folder(title, info, () -> teasers(w, url, url)));
            } else if (!self.isEmpty()) {
                r.add(Node.folder(title, info, () -> widget(self, url)));
            }
        }
        return r;
    }

    static Node widgetFolder(String title, String info, String url) { return Node.folder(title, info, () -> widget(url, "")); }

    /** Widget nachladen (seitenweise); nur mit embedded=true liefert die Schnittstelle die Beiträge mit. */
    static List<Node> widget(String url, String owner) throws Exception {
        String u = url.contains("embedded=") ? url.replace("embedded=false", "embedded=true")
                : url + (url.contains("?") ? "&" : "?") + "embedded=true";
        return teasers(Net.json(u), u, owner);
    }

    /** owner: Seite, zu der das Widget gehört (Verweise darauf werden weggelassen). */
    private static List<Node> teasers(JSONObject w, String url, String owner) throws Exception {
        JSONArray ts = Net.a(w, "teasers");
        if (ts.length() == 0) {
            String self = Net.s(Net.o(Net.o(w, "links"), "self"), "href");
            if (!self.isEmpty() && !self.equals(url)) return widget(self, owner);
        }
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.getJSONObject(i);
            String target = path(Net.s(Net.o(Net.o(t, "links"), "target"), "href"));
            if (!target.isEmpty() && target.equals(path(owner))) continue; // „Übersicht“ = Seite selbst
            Node n = teaser(t);
            if (n != null) r.add(n);
        }
        JSONObject pg = Net.o(w, "pagination");
        if (pg != null && !url.isEmpty()) {
            int no = pg.optInt("pageNumber", 0), size = pg.optInt("pageSize", 0), total = pg.optInt("totalElements", 0);
            if (size > 0 && (no + 1) * size < total) {
                String next = url.contains("pageNumber=") ? url.replaceAll("pageNumber=\\d+", "pageNumber=" + (no + 1))
                        : url + (url.contains("?") ? "&" : "?") + "pageNumber=" + (no + 1) + "&pageSize=" + size;
                r.add(Node.folder("» Weitere Beiträge", "Seite " + (no + 2) + " von " + ((total + size - 1) / size)
                        + " · insgesamt " + total, () -> widget(next, owner)));
            }
        }
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    private static Node teaser(JSONObject t) {
        String type = Net.s(t, "type");
        JSONObject target = Net.o(Net.o(t, "links"), "target");
        String href = Net.s(target, "href");
        if (href.isEmpty() || type.equals("live") || type.equals("external") || type.equals("banner")) return null;
        String title = Net.clean(Net.s(t, "longTitle"));
        if (title.isEmpty()) title = Net.clean(Net.s(t, "mediumTitle"));
        if (title.isEmpty()) title = Net.clean(Net.s(t, "shortTitle"));
        String pub = Net.s(Net.o(t, "publicationService"), "name");
        String show = Net.clean(Net.s(Net.o(t, "show"), "title"));
        long when = Net.iso(Net.s(t, "broadcastedOn"));
        long to = Net.iso(Net.s(t, "availableTo"));
        String features = join(Net.a(t, "binaryFeatures"));
        String info = Net.lines(Net.dots(pub, show.equals(title) ? "" : show),
                Net.dots(Net.date(when), Net.minutes(t.optLong("duration", 0))),
                to > 0 ? "Verfügbar bis " + Net.date(to) : "",
                features.isEmpty() ? "" : "Merkmale: " + features,
                Net.clean(Net.s(t, "synopsis")));
        String img = Net.s(Net.o(Net.o(t, "images"), "aspect16x9"), "src").replace("{width}", "384");
        if (href.contains("/item/")) {
            String ttl = title;
            return Node.video(title, info, () -> item(href, ttl)).img(img);
        }
        String kind = type.equals("show") ? "Sendung" : type.equals("compilation") ? "Zusammenstellung" : "";
        return page(title, Net.lines(kind, info), href).img(img);
    }

    private static String join(JSONArray a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length(); i++) b.append(b.length() > 0 ? ", " : "").append(a.optString(i));
        return b.toString();
    }

    /** Videoseite: Streams aus dem Player-Widget. */
    static Film item(String url, String fallbackTitle) throws Exception {
        JSONObject p = Net.json(url);
        JSONArray ws = Net.a(p, "widgets");
        JSONObject pl = null;
        for (int i = 0; i < ws.length() && pl == null; i++) {
            if (Net.s(ws.getJSONObject(i), "type").startsWith("player_")) pl = ws.getJSONObject(i);
        }
        if (pl == null) throw new java.io.IOException("Kein Video auf dieser Seite (evtl. nur live oder nicht mehr verfügbar)");
        JSONObject emb = Net.o(Net.o(pl, "mediaCollection"), "embedded");
        if (emb == null) throw new java.io.IOException("Video ist nicht (mehr) verfügbar");
        JSONObject meta = Net.o(emb, "meta");
        Film f = new Film();
        f.title = Net.clean(Net.s(pl, "title"));
        if (f.title.isEmpty()) f.title = fallbackTitle;
        f.topic = Net.clean(Net.s(Net.o(pl, "show"), "title"));
        if (f.topic.isEmpty()) f.topic = Net.s(meta, "seriesTitle");
        f.channel = Net.s(Net.o(pl, "publicationService"), "name");
        f.description = Net.clean(Net.s(pl, "synopsis"));
        if (f.description.isEmpty()) f.description = Net.clean(Net.s(meta, "synopsis"));
        f.duration = meta != null ? meta.optLong("durationSeconds", 0) : 0;
        f.timestamp = Net.iso(Net.s(pl, "broadcastedOn"));
        f.urlHd = f.urlStd = f.urlLow = "";
        String hls = "";
        int hdW = 0, stdW = 0, lowW = Integer.MAX_VALUE;
        JSONArray streams = Net.a(emb, "streams");
        for (int i = 0; i < streams.length(); i++) {
            JSONObject s = streams.getJSONObject(i);
            if (!Net.s(s, "kind").equals("main")) continue; // Gebärdensprache u. a. nicht
            JSONArray media = Net.a(s, "media");
            for (int j = 0; j < media.length(); j++) {
                JSONObject m = media.getJSONObject(j);
                JSONArray au = Net.a(m, "audios");
                String ak = au.length() > 0 ? Net.s(au.getJSONObject(0), "kind") : "standard";
                if (!ak.equals("standard")) continue; // keine Hörfassung / sprachoptimiert
                String u = Net.s(m, "url"), mime = Net.s(m, "mimeType");
                int w = m.optInt("maxHResolutionPx", 0);
                if (u.isEmpty()) continue;
                if (mime.contains("mpegurl")) { if (hls.isEmpty()) hls = u; continue; }
                if (w > hdW) { hdW = w; f.urlHd = u; }
                if (w <= 1280 && w > stdW) { stdW = w; f.urlStd = u; }
                if (w > 0 && w < lowW) { lowW = w; f.urlLow = u; }
            }
        }
        if (hdW < 1280) f.urlHd = "";
        if (f.urlStd.isEmpty()) f.urlStd = !f.urlHd.isEmpty() ? f.urlHd : hls;
        if (f.urlStd.isEmpty() && f.urlLow.isEmpty()) throw new java.io.IOException("Keine abspielbaren Streams gefunden");
        if (f.urlStd.isEmpty()) f.urlStd = f.urlLow;
        return f;
    }

}
