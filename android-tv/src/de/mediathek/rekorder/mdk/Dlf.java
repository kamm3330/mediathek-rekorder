package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deutschlandfunk, Deutschlandfunk Kultur und Nova: Die Webseiten liefern ihre Daten als JSON mit
 * (script class="js-client-queries" data-json="…"); Podcasts und Themen gibt es als Feeds. Reines Java, am PC testbar.
 */
public final class Dlf {
    private Dlf() {}

    public static final int DLF = 0, KULTUR = 1, NOVA = 2;
    public static final String[] NAMES = {"Deutschlandfunk", "Deutschlandfunk Kultur", "Deutschlandfunk Nova"};
    static final String[] BASE = {"https://www.deutschlandfunk.de", "https://www.deutschlandfunkkultur.de", "https://www.deutschlandfunknova.de"};
    public static final String[] LIVE = {"https://st01.sslstream.dlf.de/dlf/01/128/mp3/stream.mp3",
            "https://st02.sslstream.dlf.de/dlf/02/128/mp3/stream.mp3", "https://st03.sslstream.dlf.de/dlf/03/128/mp3/stream.mp3"};
    private static final String[] PODCASTS = {"/podcasts", "/program-and-podcast", "/podcasts"};
    public static final int PAGE = 24;

    // ------------------------------------------------------------------ Seiten

    /** Die Daten einer Webseite. */
    static final class Page {
        final Map<String, JSONObject> teasers = new LinkedHashMap<>(), audios = new LinkedHashMap<>();
        final Map<String, String> images = new LinkedHashMap<>();
        final List<JSONObject> broadcasts = new ArrayList<>();
        JSONObject index, article, broadcast;
        JSONArray found;
        int total;
    }

    private static final Pattern DATA = Pattern.compile("<script[^>]*js-client-queries[^>]*?data-json=\"([^\"]*)\"");

    static Page page(String url) throws Exception {
        Page p = parse(Http.getText(url)[1]);
        return p;
    }

    static Page parse(String html) {
        Page p = new Page();
        Matcher m = DATA.matcher(html);
        while (m.find()) {
            JSONObject v;
            try {
                v = new JSONObject(unescape(m.group(1))).optJSONObject("value");
            } catch (JSONException e) {
                continue; // einzelner unlesbarer Block: Rest trotzdem verwenden
            }
            if (v == null) continue;
            String id = str(v, "sophoraExternalId");
            switch (str(v, "__typename")) {
                case "Teaser": if (!id.isEmpty()) p.teasers.put(id, v); break;
                case "Audio": if (!id.isEmpty()) p.audios.put(id, v); break;
                case "Image": {
                    String src = str(v, "src"); // …/<Bild-ID>/<Dateiname>
                    String[] s = src.split("/");
                    if (s.length > 2) p.images.put(s[s.length - 2], src);
                    break;
                }
                case "IndexDoc": if (p.index == null) p.index = v; break;
                case "Article": if (p.article == null) p.article = v; break;
                case "Broadcast": if (p.broadcast == null && v.has("audios")) p.broadcast = v; break;
                case "BroadcastLines": p.broadcasts.add(v); break;
                default: {
                    JSONObject d = v.optJSONObject("data");
                    JSONObject l = d == null ? null : d.optJSONObject("audioList");
                    if (l != null) {
                        p.found = l.optJSONArray("items");
                        JSONObject pg = l.optJSONObject("pagination");
                        if (pg != null) p.total = pg.optInt("total");
                    }
                }
            }
        }
        return p;
    }

    private static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    private static String str(JSONObject o, String k) { return o == null || o.isNull(k) ? "" : o.optString(k, "").trim(); }

    private static String ref(JSONObject o, String k) { return o == null ? "" : str(o.optJSONObject(k), "sophoraReferenceId"); }

    private static List<JSONObject> list(JSONObject o, String k) {
        List<JSONObject> r = new ArrayList<>();
        JSONArray a = o == null ? null : o.optJSONArray(k);
        for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i) != null) r.add(a.optJSONObject(i));
        return r;
    }

    private static String text(String html) { return Feeds.htmlToText(html, null); }

    private static String join(String sep, String... parts) {
        StringBuilder b = new StringBuilder();
        for (String s : parts) if (s != null && !s.isEmpty()) b.append(b.length() > 0 ? sep : "").append(s);
        return b.toString();
    }

    private static String when(String iso) { return iso.length() < 16 ? "" : stamp(Feeds.date(iso)); }

    private static String stamp(long t) {
        if (t <= 0) return "";
        return new java.text.SimpleDateFormat("dd.MM.yyyy, HH:mm 'Uhr'", Locale.GERMAN).format(new java.util.Date(t * 1000));
    }

    /** Kleinere Fassung des Bildes (die Feeds nennen 1920×1920). */
    private static String small(String img) {
        return img.startsWith("https://bilder.deutschlandfunk.de/") ? img.replace("-1920x1920.", "-512x512.") : img;
    }

    private static String minutes(long sec) { return sec <= 0 ? "" : sec < 60 ? sec + " Sek." : Math.round(sec / 60f) + " Min."; }

    // ------------------------------------------------------------------ Audios

    /** Folge/Beitrag als „Film“ (Abspielen, Speichern, Merkliste). null = kein Audio abrufbar. */
    static Film film(JSONObject a, String description) {
        Film f = new Film();
        f.urlStd = str(a, "audioUrl");
        if (f.urlStd.isEmpty()) f.urlStd = str(a, "downloadUrl");
        if (f.urlStd.isEmpty()) f.urlStd = str(a, "audioUrlPodcast");
        if (f.urlStd.isEmpty()) return null;
        f.urlHd = f.urlLow = "";
        f.channel = str(a, "producer");
        if (f.channel.isEmpty()) f.channel = NAMES[DLF];
        f.topic = str(a, "chapter2");
        if (f.topic.isEmpty()) f.topic = f.channel;
        f.title = text(str(a, "title"));
        String t = join("\n\n", text(str(a, "audioLeader")), text(str(a, "audioShowNotes")));
        f.description = t.isEmpty() ? description : t;
        f.timestamp = Feeds.date(str(a, "broadcastDateTime"));
        try { f.duration = Math.round(Double.parseDouble(str(a, "duration"))); } catch (NumberFormatException ignored) { }
        f.size = Math.max(0, a.optLong("fileSize", 0));
        return f;
    }

    private static Node audioNode(Page p, JSONObject a, String description) {
        Film f = film(a, description);
        if (f == null) return null;
        String img = p.images.get(ref(a, "audioImage"));
        String head = join(" · ", f.topic, stamp(f.timestamp), minutes(f.duration));
        String by = str(a, "authorText");
        return Node.audio(f.title, join("\n\n", head, f.description, by.isEmpty() ? "" : "Von: " + by), f).img(img);
    }

    private static void addAudios(List<Node> r, Page p, List<JSONObject> refs) {
        for (JSONObject x : refs) {
            JSONObject a = p.audios.get(str(x, "sophoraReferenceId"));
            Node n = a == null ? null : audioNode(p, a, "");
            if (n != null) r.add(n);
        }
    }

    // ------------------------------------------------------------------ Magazin

    /** Startseite des Senders: Rubriken mit Beiträgen. */
    static List<Node> magazine(int station) throws Exception {
        Page p = page(BASE[station] + "/");
        List<Node> top = new ArrayList<>(), r = new ArrayList<>();
        for (JSONObject g : list(p.index, "groups")) {
            List<Node> l = new ArrayList<>();
            for (JSONObject x : list(g, "items")) {
                Node n = teaser(p, p.teasers.get(str(x, "sophoraReferenceId")));
                if (n != null) l.add(n);
            }
            String t = str(g, "title");
            if (l.isEmpty() || t.equals("Programm")) continue; // nur Verweise auf die Seite selbst
            // Einzelbeiträge und interne Platzhalter („EINER“, „~~Trenner~~“) ohne Überschrift zeigen
            boolean named = l.size() > 2 && !t.isEmpty() && !t.startsWith("~") && !t.startsWith("Bannerlinks") && !t.matches("[A-ZÄÖÜ]{4,}");
            if (named) r.add(Node.menu(t, l.size() + " Beiträge", l).img(l.get(0).image));
            else top.addAll(l);
        }
        List<Node> all = new ArrayList<>();
        if (!top.isEmpty()) all.add(Node.menu("Aktuelle Beiträge", top.size() + " Beiträge", top).img(top.get(0).image));
        all.addAll(r);
        if (all.isEmpty()) all.add(Node.note("(keine Beiträge gefunden)", "Die Seite " + BASE[station] + " hat möglicherweise ihren Aufbau geändert."));
        return all;
    }

    /** Ein Beitrag: Audio direkt, Artikel/Podcast/Thema als Ordner. */
    private static Node teaser(Page p, JSONObject t) {
        if (t == null) return null;
        String type = str(t, "primaryType"), path = str(t, "path");
        String title = text(str(t, "title")), head = text(str(t, "teaserHeadline"));
        String body = text(str(t, "teasertext"));
        String img = p.images.get(ref(t, "articleImage"));
        if (type.endsWith("page-podcast")) {
            String feed = str(t, "pathPodcast");
            return feed.endsWith(".xml") ? podcast(title, feed, body, img) : null;
        }
        if (type.endsWith("page-index")) {
            String rss = str(t, "pathRss");
            return rss.endsWith(".rss") ? topic(topicTitle(t), rss, body, img) : null;
        }
        if (title.isEmpty() || !path.endsWith(".html") || t.optBoolean("isExternalLink")) return null;
        if (!head.isEmpty() && !title.contains(head)) title = head + " – " + title;
        String info = join("\n\n", when(str(t, "date")), body);
        JSONObject a = p.audios.get(ref(t, "mainAudio"));
        if (type.endsWith("page-audio") && a != null) {
            Node n = audioNode(p, a, body);
            if (n != null) return n.image == null ? n.img(img) : n;
        }
        return Node.folder(title, info, () -> article(path)).img(img);
    }

    /** Artikel: Text, zugehöriges Audio und die Webseite. */
    static List<Node> article(String url) throws Exception {
        Page p = page(url);
        List<Node> r = new ArrayList<>();
        String id = url.substring(url.lastIndexOf('/') + 1).replace(".html", "");
        JSONObject main = null;
        for (JSONObject a : p.audios.values()) if (str(a, "sophoraId").equals(id)) main = a;
        String title = id, img = null;
        if (p.article != null) {
            JSONObject a = p.article;
            title = text(str(a, "articleTitle"));
            img = p.images.get(ref(a, "articleImage"));
            if (main == null) main = p.audios.get(ref(a, "mainAudio"));
            StringBuilder b = new StringBuilder(join("\n\n", join(" · ", when(str(a, "broadcastDateTime")), text(str(a, "articleAuthor"))),
                    text(str(a, "articleLeader"))));
            for (JSONObject x : list(a, "articleCopyText")) {
                String t = text(str(x, "content"));
                if (t.isEmpty()) continue;
                b.append("\n\n").append(str(x, "__typename").equals("ParagraphTitle") ? "■ " + t : t);
            }
            r.add(Node.note(title, b.toString()).img(img));
        }
        if (main != null) {
            Node n = audioNode(p, main, "");
            if (n != null) r.add(n.image == null ? n.img(img) : n);
        }
        if (r.isEmpty()) r.add(Node.note("(kein Text oder Audio gefunden)", "Der Beitrag lässt sich nur als Webseite öffnen."));
        r.add(web(p.article != null ? title : "Beitrag", url));
        return r;
    }

    /** Öffnet eine Webseite; die Oberfläche setzt den Öffner. */
    public interface Web { void open(String title, String url); }
    public static Web browser;

    private static Node web(String title, String url) {
        return Node.action("Als Webseite öffnen", url, () -> { if (browser != null) browser.open(title, url); return false; });
    }

    // ------------------------------------------------------------------ Themen und Nachrichten

    private static String topicTitle(JSONObject t) {
        String h = text(str(t, "teaserHeadline"));
        return h.isEmpty() ? text(str(t, "title")) : h;
    }

    /** Themen (Politik, Wirtschaft, …) und Schwerpunkte des Senders. */
    static List<Node> topics(int station) throws Exception {
        Page p = page(BASE[station] + PODCASTS[station]); // enthält das vollständige Seitenmenü
        Map<String, Node> r = new LinkedHashMap<>();
        for (JSONObject t : p.teasers.values()) {
            String rss = str(t, "pathRss");
            if (!str(t, "primaryType").endsWith("page-index") || !rss.endsWith(".rss") || r.containsKey(rss)
                    || topicTitle(t).matches("Transparenz|Ausbildung und Karriere|Themen-Schwerpunkte|Presse.*")) continue;
            r.put(rss, topic(topicTitle(t), rss, text(str(t, "teasertext")), p.images.get(ref(t, "articleImage"))));
        }
        if (r.isEmpty()) r.put("", Node.note("(keine Themen gefunden)", ""));
        return new ArrayList<>(r.values());
    }

    private static Node topic(String title, String rss, String info, String img) {
        return Node.folder(title, info, () -> articles(rss)).img(img);
    }

    /** Artikelliste aus einem RSS-Feed des DLF. */
    static List<Node> articles(String rss) throws Exception {
        Feeds.Feed f = Feeds.parseFeed(Http.getText(rss)[1]);
        List<Node> r = new ArrayList<>();
        for (Feeds.Item it : f.items) {
            if (it.link.isEmpty()) continue;
            r.add(Node.folder(it.title, join("\n\n", stamp(it.time), it.text), () -> article(it.link)).img(small(it.image)));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    // ------------------------------------------------------------------ Podcasts

    /** Merken von Podcasts (Mein DLF); setzt die Oberfläche. */
    public interface Marks {
        boolean has(String feed);
        /** Rückgabe: jetzt gemerkt? */
        boolean toggle(String name, String feed, String image);
    }
    public static Marks marks;

    private static final Pattern NOVA_LINK = Pattern.compile(
            "<a href=\"(?:https://www\\.deutschlandfunknova\\.de)?/podcasts/download/([a-z0-9-]+)\"[^>]*>(.{0,600}?)</a>", Pattern.DOTALL);
    private static final Pattern SRC = Pattern.compile("src=\"([^\"]+)\"");

    /** Alle Podcasts eines Senders, alphabetisch. */
    static List<Node> podcasts(int station) throws Exception {
        Map<String, Node> m = new LinkedHashMap<>();
        if (station == NOVA) {
            Map<String, String> names = new LinkedHashMap<>(), imgs = new LinkedHashMap<>();
            Matcher x = NOVA_LINK.matcher(Http.getText(BASE[NOVA] + PODCASTS[NOVA])[1]);
            while (x.find()) {
                String t = text(x.group(2));
                if (!t.isEmpty() && !names.containsKey(x.group(1))) names.put(x.group(1), t);
                Matcher s = SRC.matcher(x.group(2));
                if (s.find() && !imgs.containsKey(x.group(1))) imgs.put(x.group(1), s.group(1));
            }
            for (String k : names.keySet()) m.put(k, podcast(names.get(k), BASE[NOVA] + "/podcast/" + k, "", imgs.get(k)));
        } else {
            Page p = page(BASE[station] + PODCASTS[station]);
            for (JSONObject t : p.teasers.values()) {
                String feed = str(t, "pathPodcast");
                if (!str(t, "primaryType").endsWith("page-podcast") || !feed.endsWith(".xml") || m.containsKey(feed)) continue;
                m.put(feed, podcast(text(str(t, "title")), feed, text(str(t, "teasertext")), p.images.get(ref(t, "articleImage"))));
            }
        }
        List<Node> r = new ArrayList<>(m.values());
        Collator c = Collator.getInstance(Locale.GERMAN);
        r.sort((a, b) -> c.compare(a.title.replaceAll("^[^\\p{L}\\d]+", ""), b.title.replaceAll("^[^\\p{L}\\d]+", "")));
        if (r.isEmpty()) r.add(Node.note("(keine Podcasts gefunden)", "Die Seite hat möglicherweise ihren Aufbau geändert."));
        return r;
    }

    public static Node podcast(String name, String feed, String info, String img) {
        return Node.folder(name, info, () -> episodes(name, feed, img)).img(img);
    }

    private static List<Node> episodes(String name, String feed, String img) throws Exception {
        Feeds.Feed f = Feeds.parseFeed(Http.getText(feed)[1]);
        List<Node> r = new ArrayList<>();
        for (Feeds.Item it : f.items) {
            if (it.audio.isEmpty()) continue;
            Film x = new Film();
            x.channel = x.topic = name;
            x.title = it.title;
            x.description = it.text;
            x.urlHd = x.urlLow = "";
            x.urlStd = it.audio;
            x.timestamp = it.time;
            x.duration = it.duration;
            r.add(Node.audio(it.title, join("\n\n", join(" · ", stamp(it.time), minutes(it.duration)), it.text), x)
                    .img(small(it.image.isEmpty() ? f.image : it.image)));
            if (r.size() >= 300) break;
        }
        if (r.isEmpty()) r.add(Node.note("(keine Folgen mit Audio)", f.description));
        if (marks != null) {
            boolean on = marks.has(feed);
            String cover = img != null ? img : f.image;
            Node n = Node.task(on ? "★ Podcast aus „Mein DLF“ entfernen" : "☆ Podcast in „Mein DLF“ merken", f.description,
                    () -> marks.toggle(name, feed, cover) ? "Podcast in „Mein DLF“ gemerkt" : "Podcast aus „Mein DLF“ entfernt").img(cover);
            n.reload = true;
            r.get(0).current = true; // Auswahl beginnt bei der neuesten Folge
            r.add(0, n);
        }
        return r;
    }

    // ------------------------------------------------------------------ Radio

    /** Laufende und nächste Sendung. */
    private static String[] now(Page p) {
        long t = System.currentTimeMillis() / 1000;
        String now = "", next = "", text = "";
        for (JSONObject b : p.broadcasts) {
            long s = Feeds.date(str(b, "startDateRaw")), e = Feeds.date(str(b, "endDateRaw"));
            String line = str(b, "startTime") + "  " + text(str(b, "title"));
            if (s <= t && t < e) {
                now = line;
                text = text(str(b, "shortText"));
            } else if (s > t && next.isEmpty()) {
                next = line;
            }
        }
        return new String[]{now, next, text};
    }

    /** Livestreams und Programmpläne. */
    static List<Node> radio() {
        Page[] pages = new Page[2];
        Thread[] t = new Thread[2];
        for (int i = 0; i < 2; i++) {
            final int k = i;
            t[i] = new Thread(() -> {
                try { pages[k] = page(BASE[k] + "/programm"); } catch (Exception ignored) { /* Livestream geht auch ohne Programmplan */ }
            });
            t[i].start();
        }
        for (Thread x : t) try { x.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String title = NAMES[i], info = "Livestream";
            if (i < 2 && pages[i] != null) {
                String[] n = now(pages[i]);
                if (!n[0].isEmpty()) title += ": " + n[0].substring(n[0].indexOf(' ')).trim();
                info = join("\n\n", n[0].isEmpty() ? "" : "Jetzt: " + n[0], n[2], n[1].isEmpty() ? "" : "Danach: " + n[1]);
            }
            Node n = Node.radio(title, info, LIVE[i]);
            n.label = NAMES[i];
            r.add(n);
        }
        for (int i = 0; i < 2; i++) {
            final int k = i;
            r.add(Node.folder("Programm " + NAMES[i], "Programmplan mit den Audios der vergangenen Sendungen", () -> days(k)));
        }
        return r;
    }

    private static List<Node> days(int station) {
        List<Node> r = new ArrayList<>();
        java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.GERMAN);
        java.text.SimpleDateFormat show = new java.text.SimpleDateFormat("EEEE, dd.MM.", Locale.GERMAN);
        for (int i = 2; i >= -14; i--) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.add(java.util.Calendar.DAY_OF_MONTH, i);
            String d = iso.format(c.getTime());
            String t = (i == 0 ? "Heute – " : i == -1 ? "Gestern – " : i == 1 ? "Morgen – " : "") + show.format(c.getTime());
            Node n = Node.folder(t, "", () -> day(station, d));
            n.current = i == 0;
            r.add(n);
        }
        return r;
    }

    static List<Node> day(int station, String date) throws Exception {
        Page p = page(BASE[station] + "/programm?drsearch:date=" + date);
        List<Node> r = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000;
        for (JSONObject b : p.broadcasts) {
            String title = str(b, "startTime") + "  " + text(str(b, "title"));
            long s = Feeds.date(str(b, "startDateRaw")), e = Feeds.date(str(b, "endDateRaw"));
            int audios = list(b, "audios").size() + list(b, "articles").size();
            StringBuilder i = new StringBuilder(join("\n\n", text(str(b, "shortText")), text(str(b, "pressText"))));
            for (JSONObject l : list(b, "lines")) {
                i.append(i.length() > 0 ? "\n" : "").append(str(l, "startTime")).append("  ").append(text(str(l, "title")));
            }
            String id = str(b, "sophoraExternalId");
            Node n;
            if (s <= now && now < e) {
                n = Node.radio("● " + title, join("\n\n", "Läuft gerade – OK: live hören", i.toString()), LIVE[station]);
                n.label = NAMES[station];
                n.current = true;
            } else if (audios > 0 && s <= now) {
                n = Node.folder(title, i.toString(), () -> broadcast(station, id));
            } else {
                n = Node.note(title, i.length() > 0 ? i.toString() : s > now ? "" : "(keine Audios zum Nachhören)");
            }
            r.add(n);
        }
        if (r.isEmpty()) r.add(Node.note("(kein Programm für diesen Tag)", ""));
        return r;
    }

    private static String partial(int station, String name, int from, int per, JSONObject props) throws Exception {
        return BASE[station] + "/api/partials/" + name + "?drsearch:currentItems=" + from + "&drsearch:itemsPerLoad=" + per
                + "&drsearch:partialProps=" + URLEncoder.encode(props.toString(), "UTF-8") + "&drsearch:_ajax=1";
    }

    /** Audios und Artikel einer Sendung. */
    static List<Node> broadcast(int station, String id) throws Exception {
        Page p = page(partial(station, "ProgramTeaserList", 0, 10, new JSONObject().put("sophoraExternalId", id)));
        List<Node> r = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (JSONObject a : p.audios.values()) {
            Node n = audioNode(p, a, "");
            if (n != null && seen.add(str(a, "audioUrl"))) r.add(n);
        }
        for (JSONObject x : list(p.broadcast, "articles")) {
            JSONObject t = p.teasers.get(str(x, "sophoraReferenceId"));
            if (t == null || p.audios.containsKey(ref(t, "mainAudio"))) continue; // Audio steht schon in der Liste
            Node n = teaser(p, t);
            if (n != null) r.add(n);
        }
        if (r.isEmpty()) r.add(Node.note("(keine Audios zum Nachhören)", ""));
        return r;
    }

    // ------------------------------------------------------------------ Suche

    /** Sucht in den Audios aller drei Programme, neueste zuerst. */
    public static Node search(String query) { return Node.folder("„" + query + "“", "Suche in allen Programmen", () -> results(query, 0)); }

    static List<Node> results(String query, int from) throws Exception {
        JSONObject q = new JSONObject().put("searchText", query).put("stations", new JSONArray()).put("stationsAll", new JSONArray())
                .put("seriesId", "").put("onlyAudio", true).put("max", PAGE);
        Page p = page(partial(DLF, "ListTeaserAudiotechLazy_Df", from, PAGE, q));
        List<Node> r = new ArrayList<>();
        JSONObject w = new JSONObject().put("i", p.found == null ? new JSONArray() : p.found);
        addAudios(r, p, list(w, "i"));
        int next = from + PAGE;
        if (r.isEmpty()) r.add(Node.note("(keine Treffer)", "Für „" + query + "“ wurden keine Audios gefunden."));
        else if (p.total > next) r.add(Node.folder("Weitere Treffer …", next + " von " + p.total + " angezeigt", () -> results(query, next)));
        return r;
    }

    // ------------------------------------------------------------------ Einstiege

    interface PerStation { List<Node> load(int station) throws Exception; }

    private static Node stations(String title, int n, PerStation l) {
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            final int k = i;
            r.add(Node.folder(NAMES[i], "", () -> l.load(k)));
        }
        return Node.menu(title, "", r);
    }

    public static Node magazineRoot() { return stations("Magazin", 2, Dlf::magazine); }
    public static Node radioRoot() { return Node.folder("Radio", "", Dlf::radio); }
    public static Node podcastRoot() { return stations("Podcasts", 3, Dlf::podcasts); }
    public static Node topicRoot() { return stations("Themen", 2, Dlf::topics); }
    public static Node newsRoot() { return Node.folder("Nachrichten", "", () -> articles(BASE[DLF] + "/nachrichten-100.rss")); }
}
