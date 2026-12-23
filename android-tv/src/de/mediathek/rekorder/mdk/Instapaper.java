package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Gespeicherte Artikel von Instapaper über die offizielle Schnittstelle v2 (https://www.instapaper.com/developers),
 * angemeldet mit dem persönlichen Zugangsschlüssel des Nutzers. Reines Java, am PC testbar.
 */
public final class Instapaper {
    private Instapaper() {}

    static String base = "https://www.instapaper.com/api/2/";
    /** Persönlicher Zugangsschlüssel („access token“); setzt die Oberfläche. */
    public static volatile String token = "";
    private static final int PAGE = 50;
    private static final String[] CATEGORY = {"", "E-Mail", "Video", "PDF", "Social Media", "Text", "Markdown"};

    /** Öffnet eine Webseite; setzt die Oberfläche. */
    public interface Web { void open(String title, String url); }
    public static Web browser;

    // ------------------------------------------------------------------ Anfragen

    private static String call(String method, String path, String key, JSONObject body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false); // Schlüssel nie an eine andere Adresse schicken
        c.setRequestMethod(method);
        c.setRequestProperty("Authorization", "Bearer " + key);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "MediathekRekorder (Android TV)");
        try {
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = "";
            if (in != null) try (InputStream s = in) { text = new String(Http.readAll(s, 16 * 1024 * 1024), StandardCharsets.UTF_8); }
            if (code == 200) return text;
            throw new IOException(error(code, text));
        } finally {
            c.disconnect();
        }
    }

    private static String error(int code, String text) {
        String m = "";
        try { m = new JSONObject(text).getJSONObject("error").optString("message"); } catch (Exception ignored) { }
        switch (code) {
            case 401: return "Instapaper lehnt den Zugangsschlüssel ab. Bitte unter „Zugang einrichten“ neu eingeben.";
            case 402: case 429: return "Zu viele Anfragen an Instapaper – bitte später noch einmal versuchen.";
            default:
                if (m.startsWith("Parsed content unavailable") || m.startsWith("Error generating text"))
                    return "Instapaper hat zu diesem Artikel keinen Text.";
                return "Instapaper meldet Fehler " + code + (m.isEmpty() ? "" : ": " + m);
        }
    }

    private static JSONObject get(String path) throws Exception { return new JSONObject(call("GET", path, token, null)); }

    /** Prüft einen Zugangsschlüssel; Rückgabe = Zahl der Artikel auf der Startseite. */
    public static int test(String key) throws Exception {
        return new JSONObject(call("GET", "bookmarks?limit=1", key, null)).optInt("total");
    }

    private static String str(JSONObject o, String k) { return o == null || o.isNull(k) ? "" : o.optString(k, "").trim(); }

    private static String text(String html) { return Feeds.htmlToText(html, null); }

    private static String date(long t) {
        return t <= 0 ? "" : new SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN).format(new Date(t * 1000));
    }

    private static String join(String sep, String... parts) {
        StringBuilder b = new StringBuilder();
        for (String s : parts) if (!s.isEmpty()) b.append(b.length() > 0 ? sep : "").append(s);
        return b.toString();
    }

    private static String enc(String s) throws IOException { return java.net.URLEncoder.encode(s, "UTF-8"); }

    // ------------------------------------------------------------------ Menüs

    /** Die Listen des Kontos. */
    public static List<Node> sections() {
        List<Node> r = new ArrayList<>();
        r.add(section("Startseite", "Gespeicherte, ungelesene Artikel", "section=home"));
        r.add(section("Favoriten", "Artikel mit „Gefällt mir“", "section=liked"));
        r.add(section("Archiv", "Gelesene Artikel", "section=archive"));
        r.add(Node.folder("Ordner", "Eigene Ordner", () -> groups("folders", "title")));
        r.add(Node.folder("Schlagwörter", "Eigene Tags", () -> groups("tags", "name")));
        return r;
    }

    private static Node section(String title, String info, String query) {
        Node n = Node.folder(title, info, () -> bookmarks(query, 0));
        n.fresh = true; // nach Archivieren usw. neu laden
        return n;
    }

    private static List<Node> groups(String what, String name) throws Exception {
        JSONArray a = get(what).optJSONArray(what);
        List<Node> r = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String t = str(o, name);
            int n = o.optInt("count");
            r.add(section(t, n + " Artikel", what.equals("folders") ? "section=folder&folder_id=" + o.getLong("id")
                    : "section=tag&tag=" + enc(t)));
        }
        if (r.isEmpty()) r.add(Node.note("(nichts vorhanden)", ""));
        return r;
    }

    static List<Node> bookmarks(String query, int from) throws Exception {
        JSONObject o = get("bookmarks?" + query + "&limit=" + PAGE + "&offset=" + from);
        JSONArray a = o.optJSONArray("bookmarks");
        List<Node> r = new ArrayList<>();
        int n = a == null ? 0 : a.length();
        for (int i = 0; i < n; i++) {
            JSONObject b = a.getJSONObject(i);
            r.add(Node.folder(title(b), info(b), () -> article(b)).img(str(b, "image")));
        }
        int next = from + n, total = o.optInt("total");
        if (r.isEmpty()) r.add(Node.note("(keine Artikel)", ""));
        else if (next < total) r.add(Node.folder("Weitere Artikel …", next + " von " + total + " angezeigt", () -> bookmarks(query, next)));
        return r;
    }

    private static String title(JSONObject b) {
        String t = text(str(b, "title"));
        return !t.isEmpty() ? t : !str(b, "url").isEmpty() ? str(b, "url") : "(ohne Titel)";
    }

    private static String host(JSONObject b) {
        return str(b, "url").replaceFirst("^https?://(www\\.)?", "").replaceFirst("[/?#].*$", "");
    }

    private static String info(JSONObject b) {
        int c = b.optInt("category");
        JSONObject p = b.optJSONObject("progress");
        int read = p == null ? 0 : (int) Math.round(p.optDouble("percentage", 0) * 100);
        StringBuilder tags = new StringBuilder();
        JSONArray t = b.optJSONArray("tags");
        for (int i = 0; t != null && i < t.length(); i++) tags.append(i > 0 ? ", " : "").append(str(t.optJSONObject(i), "name"));
        String saved = date(b.optLong("time"));
        return join("\n\n", join(" · ", host(b), text(str(b, "author")), date(b.optLong("pubtime", 0))),
                text(str(b, "description")),
                join("\n", saved.isEmpty() ? "" : "Gespeichert: " + saved, read > 0 ? "Gelesen: " + read + " %" : "",
                        tags.length() > 0 ? "Schlagwörter: " + tags : "", c > 0 && c < CATEGORY.length ? "Art: " + CATEGORY[c] : ""));
    }

    /** Artikel: Text und Aktionen. */
    private static List<Node> article(JSONObject b) throws Exception {
        long id = b.getLong("id");
        String title = title(b), img = str(b, "image"), url = str(b, "url");
        List<Node> r = new ArrayList<>();
        String body;
        try {
            JSONObject p = get("bookmarks/" + id + "/parse");
            JSONObject m = p.optJSONObject("metadata"), c = p.optJSONObject("content");
            body = text(str(c, "body"));
            if (img.isEmpty()) img = str(m, "thumbnail");
            int words = c == null ? 0 : c.optInt("words");
            String head = join(" · ", host(b), text(str(m == null ? null : m.optJSONObject("author"), "name")),
                    words > 0 ? "etwa " + Math.max(1, Math.round(words / 200f)) + " Min. Lesezeit" : "");
            body = join("\n\n", head, body.isEmpty() ? "(kein Text)" : body,
                    c != null && c.optBoolean("paywalled") ? "Hinweis: Der Artikel liegt vermutlich hinter einer Bezahlschranke." : "");
        } catch (IOException e) {
            body = join("\n\n", info(b), "Text nicht abrufbar: " + e.getMessage()); // Aktionen und Webseite trotzdem anbieten
        }
        r.add(Node.note(title, body).img(img));
        if (url.startsWith("http"))
            r.add(Node.action("Als Webseite öffnen", url, () -> { if (browser != null) browser.open(title, url); return false; }));
        boolean liked = b.optBoolean("liked"), archived = b.optBoolean("archived");
        r.add(change(b, liked ? "★ Aus Instapaper-Favoriten entfernen" : "☆ Zu Instapaper-Favoriten", liked ? "DELETE" : "POST", id + "/like", null,
                liked ? "Aus den Favoriten entfernt" : "Zu den Favoriten hinzugefügt", "liked", !liked));
        r.add(change(b, archived ? "Zurück auf die Startseite" : "Ins Archiv verschieben", "POST", id + "/move",
                new JSONObject().put("section", archived ? "home" : "archive"),
                archived ? "Wieder auf der Startseite" : "Ins Archiv verschoben", "archived", !archived));
        return r;
    }

    private static Node change(JSONObject b, String title, String method, String path, JSONObject body, String done, String field, boolean now) {
        Node n = Node.task(title, "", () -> {
            call(method, "bookmarks/" + path, token, body);
            b.put(field, now);
            return done;
        });
        n.reload = true;
        return n;
    }
}
