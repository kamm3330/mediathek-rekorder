package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Heimische Tier- und Pflanzenwelt: Arten, Fotos, Fundzahlen und Tierstimmen von iNaturalist (ohne Schlüssel),
 * Beschreibungen aus der deutschen Wikipedia.
 */
public final class Nature {
    private Nature() {}

    /** Deutschland bei iNaturalist. */
    private static final int GERMANY = 7207, PAGE = 100;
    private static final String API = "https://api.inaturalist.org/v1/", LANG = "&locale=de&preferred_place_id=" + GERMANY;
    private static final String NATIVE = "&native=true";
    static final String[] MONTHS = {"Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember"};

    /** {Symbol und Name, Filter, Art für das Bild}. Wo iNaturalist es zuverlässig weiß, nur heimische Arten. */
    private static final String[][] GROUPS = {
            {"🐦 Vögel", "&iconic_taxa=Aves" + NATIVE, "13094"},
            {"🦌 Säugetiere", "&iconic_taxa=Mammalia" + NATIVE, "42184"},
            {"🐸 Frösche, Molche und Kröten", "&iconic_taxa=Amphibia" + NATIVE, "25591"},
            {"🦎 Eidechsen und Schlangen", "&iconic_taxa=Reptilia" + NATIVE, "35912"},
            {"🐟 Fische", "&iconic_taxa=Actinopterygii" + NATIVE, "55387"},
            {"🦋 Schmetterlinge", "&taxon_id=47157", "207977"},
            {"🐝 Bienen, Wespen und Ameisen", "&taxon_id=47201", "57516"},
            {"🐞 Käfer", "&taxon_id=47208", "51702"},
            {"🐜 Alle Insekten", "&iconic_taxa=Insecta", "51824"},
            {"🕷 Spinnentiere", "&iconic_taxa=Arachnida", "52628"},
            {"🐌 Schnecken und Muscheln", "&iconic_taxa=Mollusca", "61523"},
            {"🌼 Blumen, Kräuter und Laubbäume", "&taxon_id=47125" + NATIVE, "56057"},
            {"🌲 Nadelbäume", "&taxon_id=136329" + NATIVE, "58722"},
            {"🌿 Farne und Schachtelhalme", "&taxon_id=121943", "76721"},
            {"🌱 Moose", "&taxon_id=311249", "68290"},
            {"🍄 Pilze und Flechten", "&iconic_taxa=Fungi", "48715"},
            {"⚠ Gefährdete Arten", "&threatened=true" + NATIVE, "5267"},
            {"🧳 Eingewanderte Arten", "&introduced=true", "72486"}};

    /** where = Filter für Gebiet und Monat (leer = ganz Deutschland, ganzes Jahr), label = dasselbe zum Anzeigen. */
    public static List<Node> groups(String where, String label) {
        Map<String, JSONObject> photos = photos();
        List<Node> r = new ArrayList<>();
        for (String[] g : GROUPS) {
            JSONObject p = photos.get(g[2]);
            String by = Net.s(p, "attribution");
            r.add(Node.folder(g[0], label + ", die am häufigsten gemeldeten Arten zuerst." + (by.isEmpty() ? "" : "\n\nFoto: " + by), () -> species(g[1] + where, 1))
                    .img(Net.s(p, "medium_url")));
        }
        return r;
    }

    private static Map<String, JSONObject> photos;

    /** Bilder der Gruppen (eine Anfrage je App-Start); ohne Verbindung bleibt die Liste ohne Bilder. */
    private static synchronized Map<String, JSONObject> photos() {
        if (photos != null) return photos;
        Map<String, JSONObject> r = new HashMap<>();
        try {
            StringBuilder ids = new StringBuilder();
            for (String[] g : GROUPS) ids.append(ids.length() > 0 ? "," : "").append(g[2]);
            JSONArray l = Net.a(Net.json(API + "taxa/" + ids), "results");
            for (int i = 0; i < l.length(); i++) {
                JSONObject p = Net.o(l.getJSONObject(i), "default_photo");
                if (p != null) r.put(l.getJSONObject(i).optString("id"), p);
            }
            photos = r;
        } catch (Exception ignored) { /* beim nächsten Öffnen noch einmal */ }
        return r;
    }

    public static Node search(String q, String where, String label) {
        return Node.folder("„" + q + "“", "Suche · " + label, () -> {
            List<Node> r = species("&search_on=names&q=" + Net.enc(q) + where, 1);
            if (r.isEmpty() || r.get(0).more == null) { // z. B. „Eulen“: Gruppe suchen und ihre Arten zeigen
                JSONArray t = Net.a(Net.json(API + "taxa/autocomplete?per_page=5&q=" + Net.enc(q) + LANG), "results");
                for (int i = 0; i < t.length(); i++) {
                    List<Node> l = species("&taxon_id=" + t.getJSONObject(i).getInt("id") + where, 1);
                    if (l.get(0).more != null) return l;
                }
            }
            return r;
        });
    }

    private static List<Node> species(String filter, int page) throws Exception {
        JSONObject o = Net.json(API + "observations/species_counts?verifiable=true&place_id=" + GERMANY + LANG + "&per_page=" + PAGE + "&page=" + page + filter);
        JSONArray l = Net.a(o, "results");
        List<Node> r = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) r.add(one(l.getJSONObject(i).getJSONObject("taxon"), l.getJSONObject(i).optInt("count")));
        int left = o.optInt("total_results") - page * PAGE;
        if (left > 0) r.add(Node.folder("Weitere " + Math.min(left, PAGE) + " Arten …", "Noch " + left + " Arten, seltener gemeldet.", () -> species(filter, page + 1)));
        if (r.isEmpty()) r.add(Node.note("(nichts gefunden)", "Dazu gibt es in diesem Gebiet und Zeitraum keine Meldungen.\n\nGebiet und Zeitraum lassen sich mit dem Knopf neben „Suchen“ ändern."));
        return r;
    }

    private static Node one(JSONObject t, int count) {
        String sci = Net.s(t, "name"), de = Net.s(t, "preferred_common_name"), title = de.isEmpty() ? sci : de;
        JSONObject p = Net.o(t, "default_photo");
        String photo = Net.s(p, "medium_url"), by = Net.s(p, "attribution");
        String means = Net.s(Net.o(t, "establishment_means"), "establishment_means");
        String state = means.equals("native") || means.equals("endemic") ? "heimisch" : means.equals("introduced") ? "eingewandert oder eingeführt" : "";
        String head = sci + (state.isEmpty() ? "" : "  ·  " + state) + "\n" + String.format(Locale.GERMAN, "%,d Meldungen in der Auswahl", count);
        int id = t.optInt("id");
        Node n = Node.note(title, head).img(photo);
        n.more = () -> details(n, id, sci, de, head, photo, by);
        return n;
    }

    private static String[] details(Node n, int id, String sci, String de, String head, String photo, String by) throws Exception {
        ExecutorService run = Executors.newFixedThreadPool(2);
        try {
            Future<String> season = run.submit(() -> season(id));
            Future<List<Node.Media>> voices = run.submit(() -> voices(id, de.isEmpty() ? sci : de));
            String text;
            try { text = article(sci, de); } catch (Exception e) { text = "(Beschreibung nicht abrufbar)"; }
            StringBuilder b = new StringBuilder(head);
            try { b.append(season.get()); } catch (Exception ignored) { /* nur Zugabe */ }
            try {
                List<Node.Media> v = voices.get();
                if (n.media.isEmpty()) n.media.addAll(v);
            } catch (Exception ignored) { /* nur Zugabe */ }
            b.append("\n\n").append(text).append("\n\nText: Wikipedia, CC BY-SA 4.0. Arten und Fundzahlen: iNaturalist.");
            if (!by.isEmpty()) b.append("\nFoto: ").append(by);
            return new String[]{b.toString(), photo.isEmpty() ? null : photo.replace("/medium.", "/large.")};
        } finally {
            run.shutdown();
        }
    }

    /** Der wissenschaftliche Name führt in der Wikipedia fast immer als Weiterleitung zum richtigen Artikel. */
    private static String article(String sci, String de) throws Exception {
        try { return trim(Wiki.text(sci)[0]); } catch (java.io.IOException e) {
            if (de.isEmpty()) return "In der deutschen Wikipedia gibt es dazu noch keinen Artikel.";
        }
        try {
            String t = Wiki.text(de)[0];
            if (t.contains(sci)) return trim(t); // sonst eine andere Bedeutung des Namens
        } catch (java.io.IOException ignored) { /* kein Artikel */ }
        return "In der deutschen Wikipedia gibt es dazu noch keinen Artikel.";
    }

    /** Ohne Literatur, Weblinks und Einzelnachweise am Ende. */
    static String trim(String t) { return t.replaceFirst("(?s)\\n\\n▌ (LITERATUR|WEBLINKS|EINZELNACHWEISE|QUELLEN|BELEGE|SIEHE AUCH)[^\\n]*\\n.*", ""); }

    /** Wann die Art in Deutschland gemeldet wird. */
    private static String season(int id) throws Exception {
        JSONObject m = Net.o(Net.o(Net.json(API + "observations/histogram?verifiable=true&date_field=observed&interval=month_of_year&place_id=" + GERMANY + "&taxon_id=" + id), "results"), "month_of_year");
        return m == null ? "" : season(m);
    }

    static String season(JSONObject m) {
        int max = 0, sum = 0;
        for (int i = 1; i <= 12; i++) { int v = m.optInt("" + i); max = Math.max(max, v); sum += v; }
        if (sum < 20) return "";
        StringBuilder bars = new StringBuilder(), best = new StringBuilder();
        for (int i = 1; i <= 12; i++) {
            int v = m.optInt("" + i);
            bars.append(i > 1 ? "  " : "").append(MONTHS[i - 1], 0, 3).append(' ').append("▁▂▃▄▅▆▇█".charAt(Math.min(7, v * 8 / Math.max(1, max))));
            if (v >= max * 0.7) best.append(best.length() > 0 ? ", " : "").append(MONTHS[i - 1]);
        }
        return "\n\nAm häufigsten gemeldet: " + best + "\n" + bars;
    }

    /** Aufnahmen mit freier Lizenz, die beliebtesten zuerst. */
    private static List<Node.Media> voices(int id, String name) throws Exception {
        List<Node.Media> r = new ArrayList<>();
        JSONArray l = Net.a(Net.json(API + "observations?sounds=true&quality_grade=research&order_by=votes&per_page=4&sound_license=cc-by,cc-by-nc,cc-by-sa,cc-by-nc-sa,cc0&place_id="
                + GERMANY + "&taxon_id=" + id), "results");
        for (int i = 0; i < l.length(); i++) {
            JSONArray s = Net.a(l.getJSONObject(i), "sounds");
            if (s.length() == 0) continue;
            String url = Net.s(s.getJSONObject(0), "file_url"), by = Net.s(s.getJSONObject(0), "attribution").replaceFirst(", some rights reserved", "");
            if (url.isEmpty()) continue;
            Film f = new Film();
            f.channel = "iNaturalist";
            f.topic = "Tierstimmen";
            f.title = name + " – Aufnahme " + (r.size() + 1);
            f.description = by;
            f.urlHd = f.urlLow = "";
            f.urlStd = url;
            r.add(new Node.Media("Aufnahme " + (r.size() + 1) + "  " + by, url, null, true, false, f));
        }
        return r;
    }
}
