package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** YouTube über die offizielle Data-API v3 mit eigenem API-Schlüssel; abgespielt wird im eingebetteten YouTube-Player. */
public final class Youtube {
    private static final String API = "https://www.googleapis.com/youtube/v3/";
    /** API-Schlüssel (aus den Einstellungen). */
    public static volatile String key = "";

    /** Zusatz-Einträge für OK lang (Merken, Kanal, YouTube-App), von der Oberfläche gesetzt. */
    public interface Extras { List<Node> video(String id, String title, String channelId, String channel, String image); }
    public static Extras extras;
    /** Gemerkte Kanäle umschalten. */
    public interface Channels { boolean has(String id); void toggle(String id, String name, String image); }
    public static Channels marks;

    public static final String PRIVATE = "Deine Abos sind auf „privat“ gestellt.\n\nFreigeben: am PC oder Handy youtube.com/account_privacy öffnen und "
            + "„Alle meine Abos geheim halten“ ausschalten.\n\nOder privat lassen: bei takeout.google.com nur „YouTube“ › „Abos“ exportieren und die Datei "
            + "Abos.csv in den Aufnahme-Ordner kopieren.";

    private Youtube() {}

    /** Beliebte Videos in Deutschland; category leer = alle. */
    public static Node popular(String title, String category) {
        return Node.folder(title, "", () -> popularPage(category, ""));
    }

    private static List<Node> popularPage(String category, String page) throws Exception {
        String path = "videos?part=snippet,contentDetails,statistics,status&chart=mostPopular&regionCode=DE&hl=de&maxResults=50"
                + (category.isEmpty() ? "" : "&videoCategoryId=" + category);
        JSONObject o = get(path + token(page));
        List<Node> r = videos(Net.a(o, "items"));
        more(r, o, p -> popularPage(category, p));
        return r;
    }

    public static Node search(String q) { return Node.folder("„" + q + "“", "YouTube-Suche", () -> found(q, "")); }

    private static List<Node> found(String q, String page) throws Exception {
        JSONObject o = get("search?part=snippet&type=video&videoEmbeddable=true&maxResults=50&regionCode=DE&relevanceLanguage=de&q=" + Net.enc(q) + token(page));
        List<Node> r = byIds(ids(o, "id", "videoId"));
        more(r, o, p -> found(q, p));
        if (r.isEmpty()) r.add(Node.note("(nichts gefunden)", "Keine Videos zu „" + q + "“."));
        return r;
    }

    /** Kanäle nach Namen suchen. */
    public static Node searchChannels(String q) {
        return Node.folder("Kanäle: „" + q + "“", "Kanalsuche", () -> {
            JSONObject o = get("search?part=snippet&type=channel&maxResults=25&regionCode=DE&q=" + Net.enc(q));
            JSONArray l = Net.a(o, "items");
            List<Node> r = new ArrayList<>();
            for (int i = 0; i < l.length(); i++) {
                JSONObject x = l.getJSONObject(i), s = Net.o(x, "snippet");
                r.add(channel(Net.s(Net.o(x, "id"), "channelId"), Net.clean(Net.s(s, "title")), Net.clean(Net.s(s, "description")), thumb(s)));
            }
            if (r.isEmpty()) r.add(Node.note("(nichts gefunden)", "Kein Kanal zu „" + q + "“."));
            return r;
        });
    }

    /** Neueste Videos eines Kanals (Upload-Playlist: UC… → UU…). */
    public static Node channel(String id, String name, String info, String image) {
        Node f = Node.folder(name, info, () -> {
            List<Node> r = new ArrayList<>();
            if (marks != null) {
                boolean on = marks.has(id);
                Node m = Node.task(on ? "★ Kanal gemerkt (OK: entfernen)" : "☆ Kanal merken", "Gemerkte Kanäle stehen unter „Kanäle“.", () -> {
                    marks.toggle(id, name, image);
                    return on ? "Kanal entfernt" : "Kanal gemerkt";
                });
                m.reload = true;
                r.add(m);
            }
            r.addAll(uploads(id, ""));
            return r;
        });
        return f.img(image);
    }

    private static List<Node> uploads(String id, String page) throws Exception {
        if (!id.startsWith("UC")) throw new java.io.IOException("Unbekannte Kanal-Kennung");
        JSONObject o = get("playlistItems?part=contentDetails&maxResults=50&playlistId=UU" + id.substring(2) + token(page));
        List<Node> r = byIds(ids(o, "contentDetails", "videoId"));
        more(r, o, p -> uploads(id, p));
        return r;
    }

    // ------------------------------------------------------------------ Abos

    /** Ein abonnierter Kanal. */
    public static final class Sub {
        public final String id, name, image;
        public Sub(String id, String name, String image) { this.id = id; this.name = name; this.image = image; }
    }

    /** Eigenen Kanal finden: @Name, Kanal-Adresse oder UC…-Kennung. */
    public static Sub findChannel(String in) throws Exception {
        String s = in.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("UC[\\w-]{22}").matcher(s);
        String by;
        if (m.find()) by = "id=" + m.group();
        else {
            s = s.replaceFirst("(?i)^(https?://)?(www\\.|m\\.)?youtube\\.com/", "").replaceFirst("[/?].*$", "");
            by = "forHandle=" + Net.enc(s.startsWith("@") ? s : "@" + s);
        }
        JSONObject c = Net.a(get("channels?part=snippet&" + by), "items").optJSONObject(0);
        if (c == null) throw new java.io.IOException("Keinen YouTube-Kanal „" + in.trim() + "“ gefunden.");
        JSONObject sn = Net.o(c, "snippet");
        return new Sub(Net.s(c, "id"), Net.clean(Net.s(sn, "title")), thumb(sn));
    }

    /** Alle Abos eines Kanals; YouTube gibt sie mit API-Schlüssel nur heraus, wenn sie öffentlich sind. */
    public static List<Sub> subscriptions(String channelId) throws Exception {
        List<Sub> r = new ArrayList<>();
        String page = "";
        do {
            JSONObject o = get("subscriptions?part=snippet&order=alphabetical&maxResults=50&channelId=" + Net.enc(channelId) + token(page));
            JSONArray l = Net.a(o, "items");
            for (int i = 0; i < l.length(); i++) {
                JSONObject s = Net.o(l.optJSONObject(i), "snippet");
                String id = Net.s(Net.o(s, "resourceId"), "channelId");
                if (id.startsWith("UC")) r.add(new Sub(id, Net.clean(Net.s(s, "title")), thumb(s)));
            }
            page = Net.s(o, "nextPageToken");
        } while (!page.isEmpty() && r.size() < 1000);
        return r;
    }

    /** Abo-Datei aus dem Google-Export (Takeout): Kanal-ID,Kanal-URL,Kanaltitel; Bilder werden ergänzt. */
    public static List<Sub> fromCsv(String csv) throws Exception {
        Map<String, String> names = new java.util.LinkedHashMap<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^\"?(UC[\\w-]{22})\"?,[^,\\r\\n]*,(.*)$").matcher(csv);
        while (m.find()) names.put(m.group(1), m.group(2).trim().replaceAll("^\"|\"$", "").replace("\"\"", "\""));
        List<String> ids = new ArrayList<>(names.keySet());
        Map<String, String> images = new HashMap<>();
        for (int from = 0; from < ids.size(); from += 50) {
            JSONArray l = Net.a(get("channels?part=snippet&maxResults=50&id=" + String.join(",", ids.subList(from, Math.min(ids.size(), from + 50)))), "items");
            for (int i = 0; i < l.length(); i++) images.put(Net.s(l.optJSONObject(i), "id"), thumb(Net.o(l.optJSONObject(i), "snippet")));
        }
        List<Sub> r = new ArrayList<>();
        for (String id : ids) r.add(new Sub(id, names.get(id), images.get(id)));
        r.sort((x, y) -> x.name.compareToIgnoreCase(y.name));
        return r;
    }

    /** Die neuesten Videos aller Abos, neueste zuerst (eine Kontingent-Einheit je Kanal). */
    public static List<Node> newest(List<Sub> subs) throws Exception {
        java.util.concurrent.ExecutorService ex = java.util.concurrent.Executors.newFixedThreadPool(8);
        List<String[]> all = new ArrayList<>();
        Exception bad = null;
        int ok = 0;
        try {
            List<java.util.concurrent.Future<JSONObject>> l = new ArrayList<>();
            for (Sub s : subs) l.add(ex.submit(() -> get("playlistItems?part=contentDetails&maxResults=8&playlistId=UU" + s.id.substring(2))));
            for (java.util.concurrent.Future<JSONObject> f : l) {
                try {
                    JSONArray a = Net.a(f.get(), "items");
                    ok++;
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject d = Net.o(a.optJSONObject(i), "contentDetails");
                        all.add(new String[]{Net.s(d, "videoPublishedAt"), Net.s(d, "videoId")});
                    }
                } catch (java.util.concurrent.ExecutionException e) { // z. B. Kanal ohne Videos
                    if (e.getCause() instanceof Exception) bad = (Exception) e.getCause();
                }
            }
        } finally {
            ex.shutdownNow();
        }
        if (ok == 0 && bad != null) throw bad;
        all.sort((x, y) -> y[0].compareTo(x[0]));
        List<String> ids = new ArrayList<>();
        for (String[] x : all) if (ids.size() < 100 && !x[1].isEmpty() && !ids.contains(x[1])) ids.add(x[1]);
        return byIds(ids);
    }

    /** Einzelne (gemerkte) Videos in der angegebenen Reihenfolge. */
    public static List<Node> byIds(List<String> ids) throws Exception {
        List<Node> r = new ArrayList<>();
        for (int from = 0; from < ids.size(); from += 50) {
            List<String> part = ids.subList(from, Math.min(ids.size(), from + 50));
            JSONArray l = Net.a(get("videos?part=snippet,contentDetails,statistics,status&hl=de&id=" + String.join(",", part)), "items");
            Map<String, JSONObject> m = new HashMap<>();
            for (int i = 0; i < l.length(); i++) m.put(Net.s(l.getJSONObject(i), "id"), l.getJSONObject(i));
            JSONArray sorted = new JSONArray();
            for (String id : part) if (m.containsKey(id)) sorted.put(m.get(id));
            r.addAll(videos(sorted));
        }
        return r;
    }

    /** Schlüssel prüfen (1 Einheit). */
    public static void test(String k) throws Exception { request("videoCategories?part=id&regionCode=DE", k); }

    // ------------------------------------------------------------------ Hilfen

    private interface Page { List<Node> load(String token) throws Exception; }

    private static void more(List<Node> r, JSONObject o, Page p) {
        String t = Net.s(o, "nextPageToken");
        if (!t.isEmpty() && !r.isEmpty()) r.add(Node.folder("Weitere Videos …", "", () -> p.load(t)));
    }

    private static String token(String t) { return t.isEmpty() ? "" : "&pageToken=" + Net.enc(t); }

    private static List<String> ids(JSONObject o, String obj, String field) {
        JSONArray l = Net.a(o, "items");
        List<String> r = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) {
            String id = Net.s(Net.o(l.optJSONObject(i), obj), field);
            if (!id.isEmpty() && !r.contains(id)) r.add(id);
        }
        return r;
    }

    private static String thumb(JSONObject snippet) {
        JSONObject t = Net.o(snippet, "thumbnails");
        for (String k : new String[]{"medium", "high", "default"}) {
            String u = Net.s(Net.o(t, k), "url");
            if (!u.isEmpty()) return u;
        }
        return null;
    }

    private static List<Node> videos(JSONArray l) {
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) {
            JSONObject v = l.optJSONObject(i), s = Net.o(v, "snippet"), st = Net.o(v, "statistics");
            String id = Net.s(v, "id");
            if (s == null || !id.matches("[\\w-]{6,20}")) continue;
            JSONObject loc = Net.o(s, "localized");
            String title = Net.s(loc, "title").isEmpty() ? Net.s(s, "title") : Net.s(loc, "title");
            String text = Net.s(loc, "description").isEmpty() ? Net.s(s, "description") : Net.s(loc, "description");
            String ch = Net.s(s, "channelTitle");
            boolean live = "live".equals(Net.s(s, "liveBroadcastContent"));
            boolean embed = Net.o(v, "status") == null || Net.o(v, "status").optBoolean("embeddable", true);
            String head = Net.lines(Net.dots(ch, live ? "● LIVE" : duration(Net.s(Net.o(v, "contentDetails"), "duration"))),
                    Net.dots(views(Net.s(st, "viewCount")), Net.date(Net.iso(Net.s(s, "publishedAt")))),
                    embed ? "" : "Dieses Video darf nur auf YouTube selbst abgespielt werden (OK lang: YouTube-App).");
            Node n = Node.note(title, head + (text.isEmpty() ? "" : "\n\n" + text));
            n.img(thumb(s));
            if (embed) n.media.add(new Node.Media(title, null, id, false, live, null));
            if (extras != null) n.options = extras.video(id, title, Net.s(s, "channelId"), ch, thumb(s));
            r.add(n);
        }
        return r;
    }

    /** PT1H2M3S → 1:02:03. */
    static String duration(String iso) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").matcher(iso);
        if (!m.matches()) return "";
        int[] x = new int[4];
        for (int i = 0; i < 4; i++) x[i] = m.group(i + 1) == null ? 0 : Integer.parseInt(m.group(i + 1));
        int h = x[0] * 24 + x[1];
        if (h + x[2] + x[3] == 0) return "";
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, x[2], x[3]) : String.format(Locale.ROOT, "%d:%02d", x[2], x[3]);
    }

    private static String views(String n) {
        try { return String.format(Locale.GERMAN, "%,d Aufrufe", Long.parseLong(n)); } catch (NumberFormatException e) { return ""; }
    }

    private static JSONObject get(String path) throws Exception {
        if (key.isEmpty()) throw new java.io.IOException("Kein YouTube-API-Schlüssel eingerichtet (Einstellungen › „YouTube-API-Schlüssel“)");
        return request(path, key);
    }

    /** Der Schlüssel geht als Kopfzeile mit, damit er nie in einer Adresse oder Fehlermeldung steht. */
    private static JSONObject request(String path, String k) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("X-Goog-Api-Key", k);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code == 200) {
                try (InputStream in = c.getInputStream()) {
                    return new JSONObject(new String(Http.readAll(in, 8 * 1024 * 1024), StandardCharsets.UTF_8));
                }
            }
            String why = "", msg = "";
            try (InputStream in = c.getErrorStream()) {
                JSONObject e = new JSONObject(new String(Http.readAll(in, 1 << 20), StandardCharsets.UTF_8)).getJSONObject("error");
                msg = Net.clean(Net.s(e, "message"));
                why = Net.s(Net.a(e, "errors").optJSONObject(0), "reason");
            } catch (Exception ignored) { }
            if (why.contains("quota") || why.contains("rateLimit") || code == 429)
                throw new java.io.IOException("Tageskontingent des API-Schlüssels ist aufgebraucht (wird nachts zurückgesetzt).");
            if (msg.contains("API key not valid")) throw new java.io.IOException("Der API-Schlüssel ist ungültig.");
            if (why.equals("subscriptionForbidden")) throw new java.io.IOException(PRIVATE);
            if (code == 403) throw new java.io.IOException("YouTube lehnt den API-Schlüssel ab: " + msg);
            if (code == 404) throw new java.io.IOException("Bei YouTube nicht (mehr) vorhanden.");
            throw new java.io.IOException("YouTube antwortet mit HTTP " + code + (msg.isEmpty() ? "" : ": " + msg));
        } finally {
            c.disconnect();
        }
    }
}
