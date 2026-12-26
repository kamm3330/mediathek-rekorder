package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** KINO: Kinostarts in Deutschland, Filmdaten und Trailer (YouTube) aus der Schnittstelle von The Movie Database (API v3). */
public final class Tmdb {
    private Tmdb() {}

    public static final String NOTICE = "This product uses the TMDB API but is not endorsed or certified by TMDB.\n\n(Dieses Programm nutzt die Schnittstelle von TMDB, wird von TMDB aber weder unterstützt noch geprüft.)\n\n"
            + "Filmdaten und Bilder: themoviedb.org. Kinostart ist der Termin für Deutschland, der dort eingetragen ist. Die Trailer liegen bei YouTube.";
    /** Nur zum Testen änderbar. */
    static String api = "https://api.themoviedb.org/3/";
    private static final String IMG = "https://image.tmdb.org/t/p/";
    private static final int DAYS = 28;

    /** API-Schlüssel (32 Zeichen) oder Lesezugriffstoken (eyJ…). */
    public static volatile String key = "";

    /** Eintrag „In der YouTube-App öffnen“, von der Oberfläche gesetzt. */
    public interface Extras { Node open(String name, String youtube); }
    public static Extras extras;

    public static boolean valid(String k) { return k.matches("[0-9a-f]{32}") || k.matches("eyJ[\\w.-]{60,600}"); }

    public static void test(String k) throws Exception { request("configuration", k); }

    // ------------------------------------------------------------------ Listen

    /** Neueste Kinostarts zuerst; oben die kommenden, unten die älteren. */
    public static Node cinema() {
        return Node.folder("Kinostarts", "", () -> {
            LocalDate today = LocalDate.now();
            List<Node> r = new ArrayList<>();
            r.add(Node.folder("Demnächst im Kino …", "Die nächsten Kinostarts in Deutschland, der nächste zuerst.", () -> coming(today.plusDays(1))));
            r.addAll(started(today));
            return r;
        });
    }

    private static List<Node> started(LocalDate to) throws Exception {
        LocalDate from = to.minusDays(DAYS - 1);
        List<Node> r = films(from, to, true);
        if (r.isEmpty()) r.add(Node.note("(keine Kinostarts)", "Vom " + day(from) + " bis " + day(to) + " ist nichts eingetragen."));
        r.add(Node.folder("Ältere Kinostarts …", "Vor dem " + day(from), () -> started(from.minusDays(1))));
        return r;
    }

    private static List<Node> coming(LocalDate from) throws Exception {
        LocalDate to = from.plusDays(DAYS - 1);
        List<Node> r = films(from, to, false);
        if (r.isEmpty()) r.add(Node.note("(keine Kinostarts)", "Vom " + day(from) + " bis " + day(to) + " ist noch nichts eingetragen."));
        r.add(Node.folder("Spätere Kinostarts …", "Nach dem " + day(to), () -> coming(to.plusDays(1))));
        return r;
    }

    /** Alle Filme, die im Zeitraum in deutschen Kinos starten (3 = Kinostart, 2 = begrenzter Kinostart). */
    private static List<Node> films(LocalDate from, LocalDate to, boolean newestFirst) throws Exception {
        List<JSONObject> l = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (int page = 1, pages = 1; page <= pages && page <= 10; page++) {
            JSONObject o = request("discover/movie?language=de-DE&region=DE&with_release_type=3%7C2&include_adult=false&sort_by=popularity.desc"
                    + "&release_date.gte=" + from + "&release_date.lte=" + to + "&page=" + page, key);
            pages = o.optInt("total_pages", 1);
            JSONArray a = Net.a(o, "results");
            for (int i = 0; i < a.length(); i++) {
                JSONObject m = a.optJSONObject(i);
                if (m != null && seen.add(m.optInt("id"))) l.add(m);
            }
        }
        // Gleicher Tag: die bekannteren zuerst (Reihenfolge der Abfrage bleibt erhalten)
        l.sort((x, y) -> newestFirst ? Net.s(y, "release_date").compareTo(Net.s(x, "release_date")) : Net.s(x, "release_date").compareTo(Net.s(y, "release_date")));
        List<Node> r = new ArrayList<>();
        for (JSONObject m : l) r.add(film(m));
        return r;
    }

    private static Node film(JSONObject m) {
        String title = Net.s(m, "title"), date = german(Net.s(m, "release_date"));
        Node n = Node.note(title + (date.isEmpty() ? "" : "\n" + date), "");
        String wide = Net.s(m, "backdrop_path"), poster = Net.s(m, "poster_path"), pic = wide.isEmpty() ? poster : wide;
        if (!pic.isEmpty()) {
            n.img(IMG + (wide.isEmpty() ? "w342" : "w300") + pic);
            n.moreImage = IMG + "w780" + pic;
        }
        int id = m.optInt("id");
        n.more = () -> {
            JSONObject o = request("movie/" + id + "?language=de-DE&append_to_response=videos,credits,release_dates&include_video_language=de,en", key);
            List<Node.Media> t = trailers(o, title);
            synchronized (n.media) {
                n.media.clear();
                n.media.addAll(t);
            }
            if (extras != null && !t.isEmpty()) {
                List<Node> x = new ArrayList<>();
                x.add(extras.open("", t.get(0).youtube));
                n.options = x;
            }
            return new String[]{text(o, date, t), null};
        };
        return n;
    }

    // ------------------------------------------------------------------ Einzelheiten

    /** Deutsche Videos zuerst, darin Trailer vor Teaser, offizielle vor anderen; englische nur, wenn es keine deutschen gibt. */
    static List<Node.Media> trailers(JSONObject o, String title) {
        JSONArray a = Net.a(Net.o(o, "videos"), "results");
        List<JSONObject> de = new ArrayList<>(), en = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i);
            if (v == null || !"YouTube".equalsIgnoreCase(Net.s(v, "site")) || !Net.s(v, "key").matches("[\\w-]{6,20}")) continue;
            String type = Net.s(v, "type");
            if (!type.equals("Trailer") && !type.equals("Teaser") && !type.equals("Clip")) continue;
            (Net.s(v, "iso_639_1").equals("de") ? de : en).add(v);
        }
        List<JSONObject> l = de.isEmpty() ? en : de;
        l.sort((x, y) -> rank(x) != rank(y) ? rank(x) - rank(y) : Net.s(y, "published_at").compareTo(Net.s(x, "published_at")));
        List<Node.Media> r = new ArrayList<>();
        for (JSONObject v : l) {
            if (r.size() >= 12) break;
            String name = Net.clean(Net.s(v, "name"));
            r.add(new Node.Media((name.isEmpty() ? title : name) + (de.isEmpty() ? " (englisch)" : ""), null, Net.s(v, "key"), false, false, null));
        }
        return r;
    }

    private static int rank(JSONObject v) {
        String n = Net.s(v, "name").toLowerCase(Locale.GERMAN), t = Net.s(v, "type");
        int r = t.equals("Trailer") ? 0 : t.equals("Teaser") ? 20 : 40;
        if (!v.optBoolean("official", false)) r += 2;
        // Fassungen mit eingeblendeten Untertiteln bzw. Originalton nach hinten
        if (n.matches(".*(\\bomu\\b|untertitel|\\bov\\b|\\bomeu\\b|subtitle|originalfassung).*")) r += 10;
        return r;
    }

    private static String text(JSONObject o, String date, List<Node.Media> t) {
        String original = Net.s(o, "original_title"), over = Net.s(o, "overview"), tag = Net.s(o, "tagline");
        StringBuilder land = new StringBuilder();
        JSONArray c = Net.a(o, "production_countries");
        for (int i = 0; i < c.length(); i++) {
            String iso = Net.s(c.optJSONObject(i), "iso_3166_1");
            if (!iso.isEmpty()) land.append(land.length() > 0 ? ", " : "").append(new Locale("", iso).getDisplayCountry(Locale.GERMAN));
        }
        int votes = o.optInt("vote_count", 0);
        String fsk = fsk(o), home = Net.s(o, "homepage");
        return Net.lines(date.isEmpty() ? "" : "Kinostart: " + date,
                Net.dots(names(Net.a(o, "genres"), 6), Net.minutes(o.optInt("runtime", 0) * 60L), fsk.isEmpty() ? "" : "FSK " + fsk),
                votes < 5 ? "" : String.format(Locale.GERMAN, "Bewertung: %.1f von 10 (%,d Stimmen)", o.optDouble("vote_average", 0), votes))
                + (tag.isEmpty() ? "" : "\n\n„" + tag + "“")
                + "\n\n" + (over.isEmpty() ? "Es gibt noch keine deutsche Beschreibung." : over)
                + "\n\n" + Net.lines(crew(o), cast(o), original.isEmpty() || original.equals(Net.s(o, "title")) ? "" : "Originaltitel: " + original,
                land.length() == 0 ? "" : "Land: " + land, home.isEmpty() ? "" : "Webseite: " + home)
                + "\n\n" + (t.isEmpty() ? "Noch kein Trailer eingetragen." : t.size() == 1 ? "1 Trailer" : t.size() + " Trailer und Ausschnitte (OK lang: auswählen)")
                + (!t.isEmpty() && t.get(0).title.endsWith("(englisch)") ? "\nEin deutscher Trailer ist noch nicht eingetragen, daher der englische." : "")
                + "\n\nQuelle: themoviedb.org";
    }

    private static String names(JSONArray a, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(max, a.length()); i++) b.append(i > 0 ? ", " : "").append(Net.s(a.optJSONObject(i), "name"));
        return b.toString();
    }

    private static String crew(JSONObject o) {
        JSONArray a = Net.a(Net.o(o, "credits"), "crew");
        List<String> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            if ("Director".equals(Net.s(p, "job")) && !l.contains(Net.s(p, "name"))) l.add(Net.s(p, "name"));
        }
        return l.isEmpty() ? "" : "Regie: " + String.join(", ", l);
    }

    private static String cast(JSONObject o) {
        JSONArray a = Net.a(Net.o(o, "credits"), "cast");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(8, a.length()); i++) {
            JSONObject p = a.optJSONObject(i);
            String role = Net.s(p, "character");
            b.append(i > 0 ? ", " : "Mit: ").append(Net.s(p, "name")).append(role.isEmpty() ? "" : " (" + role + ")");
        }
        return b.toString();
    }

    private static String fsk(JSONObject o) {
        JSONArray a = Net.a(Net.o(o, "release_dates"), "results");
        for (int i = 0; i < a.length(); i++) {
            JSONObject c = a.optJSONObject(i);
            if (!"DE".equals(Net.s(c, "iso_3166_1"))) continue;
            JSONArray d = Net.a(c, "release_dates");
            for (int k = 0; k < d.length(); k++) if (!Net.s(d.optJSONObject(k), "certification").isEmpty()) return Net.s(d.optJSONObject(k), "certification");
        }
        return "";
    }

    // ------------------------------------------------------------------ Hilfen

    private static String day(LocalDate d) { return d.format(DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMAN)); }

    private static String german(String iso) {
        try { return day(LocalDate.parse(iso.length() > 10 ? iso.substring(0, 10) : iso)); } catch (RuntimeException e) { return ""; }
    }

    /** Fehlermeldungen enthalten nie die Adresse, denn dort steht der Schlüssel. */
    private static JSONObject request(String path, String k) throws Exception {
        boolean bearer = k.startsWith("eyJ");
        HttpURLConnection c = (HttpURLConnection) new URL(api + path + (bearer ? "" : (path.contains("?") ? "&" : "?") + "api_key=" + k)).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("Accept", "application/json");
            if (bearer) c.setRequestProperty("Authorization", "Bearer " + k);
            int code = c.getResponseCode();
            if (code == 200) try (InputStream in = c.getInputStream()) {
                return new JSONObject(new String(Http.readAll(in, 8 * 1024 * 1024), StandardCharsets.UTF_8));
            }
            if (code == 401) throw new IOException("TMDb lehnt den API-Schlüssel ab. Bitte in den Einstellungen neu eingeben („TMDb-Schlüssel (KINO)“).");
            if (code == 429) throw new IOException("Zu viele Anfragen an TMDb – bitte gleich noch einmal versuchen.");
            throw new IOException("TMDb antwortet mit HTTP " + code);
        } finally {
            c.disconnect();
        }
    }
}
