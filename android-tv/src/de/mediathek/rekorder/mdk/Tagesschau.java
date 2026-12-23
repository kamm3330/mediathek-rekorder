package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Tagesschau: Meldungen, Videos und Sendungen aus der Schnittstelle der Tagesschau-App (www.tagesschau.de/api2u). */
public final class Tagesschau {
    private static final String API = "https://www.tagesschau.de/api2u/";
    private static final String[] LANDS = {"Baden-Württemberg", "Bayern", "Berlin", "Brandenburg", "Bremen", "Hamburg", "Hessen",
            "Mecklenburg-Vorpommern", "Niedersachsen", "Nordrhein-Westfalen", "Rheinland-Pfalz", "Saarland", "Sachsen",
            "Sachsen-Anhalt", "Schleswig-Holstein", "Thüringen"};

    private Tagesschau() {}

    public static Node home() { return Node.folder("Startseite", "", () -> list(API + "homepage/", "news")); }

    public static Node news() { return Node.folder("Nachrichten", "", () -> list(API + "news/", "news")); }

    public static Node ressort(String title, String key) {
        return Node.folder(title, "", () -> list(API + "news/?ressort=" + key, "news"));
    }

    public static Node channels() { return Node.folder("Sendungen", "", () -> list(API + "channels/", "channels")); }

    public static Node regional() {
        return Node.folder("Regional", "", () -> {
            List<Node> r = new ArrayList<>();
            r.add(Node.folder("Alle Bundesländer", "Die neuesten Meldungen aus den Ländern.", () -> list(API + "homepage/", "regional")));
            for (int i = 0; i < LANDS.length; i++) {
                String u = API + "news/?regions=" + (i + 1);
                r.add(Node.folder(LANDS[i], "Meldungen aus " + LANDS[i], () -> list(u, "news")));
            }
            return r;
        });
    }

    public static Node search(String q) { return Node.folder("„" + q + "“", "Suche bei tagesschau.de", () -> found(q, 0)); }

    private static List<Node> found(String q, int page) throws Exception {
        JSONObject o = Net.json(API + "search/?searchText=" + Net.enc(q) + "&pageSize=30&resultPage=" + page);
        JSONArray l = Net.a(o, "searchResults");
        List<Node> r = nodes(l);
        if ((page + 1) * 30 < o.optInt("totalItemCount", 0) && l.length() > 0)
            r.add(Node.folder("Weitere Treffer …", o.optInt("totalItemCount") + " Treffer insgesamt", () -> found(q, page + 1)));
        if (r.isEmpty()) r.add(Node.note("(nichts gefunden)", "Keine Meldung zu „" + q + "“."));
        return r;
    }

    private static List<Node> list(String url, String key) throws Exception {
        JSONObject o = Net.json(url);
        List<Node> r = nodes(Net.a(o, key));
        String next = Net.s(o, "nextPage");
        if (next.startsWith("https://www.tagesschau.de/")) r.add(Node.folder("Ältere Meldungen …", "", () -> list(next, key)));
        if (r.isEmpty()) r.add(Node.note("(keine Einträge)", ""));
        return r;
    }

    private static List<Node> nodes(JSONArray l) {
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) {
            JSONObject n = l.optJSONObject(i);
            if (n == null) continue;
            Node x = "video".equals(Net.s(n, "type")) ? video(n) : "story".equals(Net.s(n, "type")) ? story(n) : null;
            if (x != null) r.add(x);
        }
        return r;
    }

    // ------------------------------------------------------------------ Einträge

    private static Node video(JSONObject n) {
        long t = Net.iso(Net.s(n, "date"));
        String title = title(Net.s(n, "title"), "Video");
        // Mehrere Ausgaben derselben Sendung unterscheiden
        boolean show = title.toLowerCase(Locale.GERMAN).matches("(tagesschau|tagesthemen).*") && title.length() < 40;
        String name = show && t > 0 && !title.contains(" vom ") ? title + " · " + Net.date(t) : title;
        boolean live = title.toLowerCase(Locale.GERMAN).contains("livestream");
        Node x = Node.note(name, Net.lines(t > 0 ? Net.date(t) + " Uhr" : "", body(n, null, name)));
        x.img(image(Net.o(n, "teaserImage"), "16x9-512"));
        Node.Media m = media(n, name, t, live);
        if (m != null) x.media.add(m);
        return x;
    }

    private static Node story(JSONObject n) {
        String title = title(Net.s(n, "title"), "Meldung");
        String top = Net.s(n, "topline");
        long t = Net.iso(Net.s(n, "date"));
        String head = Net.dots(t > 0 ? Net.date(t) + " Uhr" : "", top.equals(title) ? "" : top);
        String details = Net.s(n, "details");
        // Der Kurztext der Übersicht lautet oft anders als der volle Text; ihn erst zu zeigen und dann auszutauschen flackert
        Node x = Node.note(title, head);
        x.img(image(Net.o(n, "teaserImage"), "16x9-512"));
        x.moreImage = image(Net.o(n, "teaserImage"), "16x9-960"); // gleich das große Bild, damit es später nicht wechselt
        x.more = () -> {
            JSONObject full = Net.a(n, "content").length() > 0 || !details.startsWith("https://www.tagesschau.de/") ? n : Net.json(details);
            List<Node.Media> media = new ArrayList<>();
            JSONObject v = Net.o(full, "video");
            if (v != null) add(media, media(v, title, t, false));
            String text = body(full, media, title);
            if (text.isEmpty()) text = Net.clean(Net.s(full, "firstSentence"));
            synchronized (x.media) {
                x.media.clear();
                x.media.addAll(media);
            }
            return new String[]{head + (text.isEmpty() ? "" : "\n\n" + text), null};
        };
        return x;
    }

    private static void add(List<Node.Media> l, Node.Media m) {
        if (m == null) return;
        for (Node.Media x : l) if (x.url.equals(m.url)) return;
        l.add(m);
    }

    /** Interne Dateinamen („APP0345 NiF- …_vapp.mxf“) sind keine Titel. */
    private static String title(String t, String instead) {
        t = Net.clean(t);
        return t.isEmpty() || t.matches("(?i).*(\\.mxf|_vapp).*") || t.matches("^APP\\d.*") ? instead : t;
    }

    private static Node.Media media(JSONObject v, String fallback, long time, boolean live) {
        JSONObject s = Net.o(v, "streams");
        String xl = Net.s(s, "h264xl"), m = Net.s(s, "h264m"), low = Net.s(s, "h264s"), hls = Net.s(s, "adaptivestreaming");
        String url = !xl.isEmpty() ? xl : !m.isEmpty() ? m : !hls.isEmpty() ? hls : low;
        if (url.isEmpty()) return null;
        String title = title(Net.s(v, "title"), fallback);
        if (live) return new Node.Media(title, hls.isEmpty() ? url : hls, null, false, true, null);
        long t = Net.iso(Net.s(v, "date"));
        return new Node.Media(title, url, null, false, false, film(title, t > 0 ? t : time, xl, !m.isEmpty() ? m : url, low));
    }

    private static Film film(String title, long time, String hd, String std, String low) {
        Film f = new Film();
        f.channel = "ARD";
        f.topic = "tagesschau";
        f.title = title;
        f.description = "";
        f.urlHd = hd;
        f.urlStd = std;
        f.urlLow = low;
        f.timestamp = time;
        return f;
    }

    static String image(JSONObject img, String want) {
        JSONObject v = Net.o(img, "imageVariants");
        if (v == null) return null;
        for (String k : new String[]{want, "16x9-640", "16x9-512", "16x9-960", "16x9-384", "16x9-256", "original"}) {
            String u = Net.s(v, k);
            if (!u.isEmpty()) return u;
        }
        return null;
    }

    // ------------------------------------------------------------------ Text

    private static final Pattern LI = Pattern.compile("(?i)<li[^>]*>"), BR = Pattern.compile("(?i)<br\\s*/?>|</p>|</li>|</h\\d>|</tr>");

    static String text(String html) {
        String s = BR.matcher(LI.matcher(html).replaceAll("• ")).replaceAll("\u0001");
        return Net.clean(s.replaceAll("\\s+", " ")).replaceAll(" *\u0001 *", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    /** Text einer Meldung; Videos und Audios darin landen in media (null = nicht sammeln). */
    static String body(JSONObject n, List<Node.Media> media, String title) {
        JSONArray c = Net.a(n, "content");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < c.length(); i++) {
            JSONObject x = c.optJSONObject(i);
            if (x == null) continue;
            String type = Net.s(x, "type"), p = "";
            if (type.equals("headline") || type.equals("accordionHeadline")) {
                p = "▌ " + text(Net.s(x, "value"));
            } else if (type.equals("quotation")) {
                p = text(Net.s(Net.o(x, "quotation"), "text"));
                if (!p.isEmpty()) p = "„" + p.replaceAll("^[„\"]|[“\"]$", "") + "“";
            } else if (type.equals("box")) {
                JSONObject o = Net.o(x, "box");
                String t = text(Net.s(o, "text"));
                String h = Net.dots(text(Net.s(o, "title")), text(Net.s(o, "subtitle")));
                if (!t.isEmpty()) p = "┃ " + Net.lines(h, t).replace("\n", "\n┃ ");
            } else if (type.equals("video") && media != null) {
                Node.Media m = media(Net.o(x, "video") != null ? Net.o(x, "video") : x, title, Net.iso(Net.s(n, "date")), false);
                add(media, m);
                if (m != null) p = "▶ Video: " + m.title;
            } else if (type.equals("audio") && media != null) {
                JSONObject a = Net.o(x, "audio") != null ? Net.o(x, "audio") : x;
                String u = Net.s(a, "stream");
                if (!u.isEmpty()) {
                    String t = title(Net.s(a, "title"), title);
                    add(media, new Node.Media(t, u, null, true, false, film(t, Net.iso(Net.s(a, "date")), "", u, "")));
                    p = "♪ Audio: " + t;
                }
            } else if (x.opt("value") instanceof String) {
                p = text(Net.s(x, "value"));
            }
            if (p.isEmpty() || p.equals("▌ ")) continue;
            boolean afterHead = b.length() > 0 && b.substring(b.lastIndexOf("\n") + 1).startsWith("▌ ");
            b.append(b.length() == 0 ? "" : afterHead ? "\n" : "\n\n").append(p);
        }
        return b.toString();
    }
}
