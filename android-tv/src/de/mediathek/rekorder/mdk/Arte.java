package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** ARTE über die HbbTV-Schnittstelle (arte.tv/hbbtv-mw), wie ArteStart/Kategorien in arte.py des Kodi-Addons. */
final class Arte {
    private Arte() {}

    private static final String[][] CATS = {{"Dokus und Reportagen", "DOR"}, {"Kino", "CIN"}, {"Fernsehfilme und Serien", "SER"},
            {"Aktuelles und Gesellschaft", "ACT"}, {"Kultur und Pop", "CPO"}, {"ARTE Concert", "arte_concert"},
            {"Wissenschaft", "SCI"}, {"Entdeckung der Welt", "DEC"}, {"Geschichte", "HIS"}};
    private static final String[] SKIP = {"Meine Liste", "Meine Videos weiterschauen", "Ihre Woche auf arte.tv"};

    static List<Node> menu() {
        List<Node> r = new ArrayList<>();
        r.add(page("Startseite", "Startseite von arte.tv (" + lang() + ")", "/api/1/skeletons/pages/home"));
        List<Node> cats = new ArrayList<>();
        for (String[] c : CATS) cats.add(page(c[0], "Kategorie " + c[0], "/api/1/skeletons/pages/" + c[1]));
        r.add(Node.menu("Kategorien", "Dokus, Kino, Serien, Kultur, Concert, Wissenschaft, Geschichte …", cats));
        r.add(page("Barrierefreie Inhalte", "Untertitel für Hörgeschädigte, Audiodeskription",
                "/api/1/skeletons/pages/ACCESSIBLE_PROGRAMS"));
        return r;
    }

    static String lang() { return Urls.get("ARTE_LANG"); }

    static String url(String path) {
        String u = path.startsWith("http") ? path : Urls.get("ARTE_HBBTV") + path;
        return u.contains("lang=") ? u : u + (u.contains("?") ? "&" : "?") + "lang=" + lang();
    }

    static Node page(String title, String info, String path) { return Node.folder(title, info, () -> page(path)); }

    /** Skelett (collections → Ordner) oder Detailseite (cards → Beiträge, next_page → weitere). */
    static List<Node> page(String path) throws Exception {
        JSONObject p = Net.json(url(path));
        List<Node> r = new ArrayList<>();
        JSONArray cs = Net.a(p, "collections");
        for (int i = 0; i < cs.length(); i++) {
            JSONObject c = cs.getJSONObject(i);
            String title = Net.clean(Net.s(c, "title")), link = Net.s(c, "link");
            if (link.isEmpty() || skip(title)) continue;
            int n = c.optInt("card_count", 0);
            r.add(page(title.isEmpty() ? "Beiträge" : title, Net.lines(n > 0 ? n + " Beiträge" : "", Net.clean(Net.s(c, "description"))), link));
        }
        JSONArray cards = Net.a(p, "cards");
        for (int i = 0; i < cards.length(); i++) {
            Node n = card(cards.getJSONObject(i));
            if (n != null) r.add(n);
        }
        String next = Net.s(p, "next_page");
        if (!next.isEmpty() && cards.length() > 0) r.add(page("» Weitere Beiträge", "", "/" + next.replaceFirst("^/+", "")));
        if (r.size() == 1 && r.get(0).kind == Node.Kind.FOLDER && cards.length() == 0) return r.get(0).loader.load();
        if (r.isEmpty()) r.add(Node.note("(keine Beiträge)", ""));
        return r;
    }

    private static boolean skip(String t) {
        for (String s : SKIP) if (t.equals(s)) return true;
        return false;
    }

    private static Node card(JSONObject c) {
        String title = Net.clean(Net.s(c, "title"));
        String sub = Net.clean(Net.s(c, "subtitle"));
        String label = sub.isEmpty() ? title : title + " – " + sub;
        String info = Net.lines(Net.dots(Net.s(c, "duration"), Net.s(c, "geoblocking").isEmpty() ? "" : "Geo: " + Net.s(c, "geoblocking")),
                Net.clean(Net.s(c, "description")));
        if (c.optBoolean("isCollection", false) || (!c.optBoolean("playable", false) && !Net.s(c, "link").isEmpty())) {
            String link = Net.s(c, "link");
            if (link.isEmpty()) return null;
            return page(label, Net.lines("Sammlung / Serie", info), link).img(Net.s(Net.o(c, "images"), "landscape"));
        }
        String video = Net.s(c, "video_url");
        if (video.isEmpty()) return null;
        return Node.video(label, info, () -> video(video, title, sub)).img(Net.s(Net.o(c, "images"), "landscape"));
    }

    /** Player-Daten: MP4 in deutscher Fassung ohne eingeblendete Untertitel bevorzugt. */
    static Film video(String path, String title, String sub) throws Exception {
        JSONObject it = Net.o(Net.json(url(path)), "item");
        if (it == null) throw new java.io.IOException("ARTE: keine Player-Daten");
        Film f = new Film();
        f.channel = "ARTE.DE";
        f.title = Net.clean(Net.s(it, "title"));
        if (f.title.isEmpty()) f.title = title;
        String s2 = Net.clean(Net.s(it, "subtitle"));
        if (s2.isEmpty()) s2 = sub;
        if (!s2.isEmpty()) f.title = f.title + " – " + s2;
        f.topic = "";
        f.description = Net.clean(Net.s(it, "description"));
        f.duration = it.optLong("duration", 0);
        f.timestamp = Net.german(Net.s(it, "begin_date").replace('/', '.'));
        JSONArray st = Net.a(it, "streams");
        List<int[]> found = new ArrayList<>(); // {Höhe, Index}
        for (int pass = 0; pass < 3 && found.isEmpty(); pass++) {
            for (int i = 0; i < st.length(); i++) {
                JSONObject s = st.getJSONObject(i);
                JSONObject v = Net.a(s, "versions").optJSONObject(0);
                String code = Net.s(v, "code"), al = Net.s(v, "audioLanguage"), sl = Net.s(v, "subtitleLanguage");
                // 1. Fassung in der Sprache ohne Untertitel, 2. irgendeine in der Sprache, 3. irgendeine
                boolean ok = pass == 0 ? al.equals(lang()) && (sl.isEmpty() || sl.equals("und")) && !code.contains("STM")
                        : pass != 1 || al.equals(lang());
                if (!ok || Net.s(s, "url").isEmpty()) continue;
                int h = 0;
                try {
                    h = Integer.parseInt(Net.s(Net.o(s, "mainQuality"), "label").replaceAll("\\D", ""));
                } catch (NumberFormatException ignored) { }
                found.add(new int[]{h, i});
            }
        }
        java.util.Collections.sort(found, (x, y) -> y[0] - x[0]);
        f.urlHd = f.urlStd = f.urlLow = "";
        for (int[] x : found) {
            String u = Net.s(st.getJSONObject(x[1]), "url");
            if (x[0] >= 720 && f.urlHd.isEmpty()) f.urlHd = u;
            else if (x[0] < 720 && x[0] >= 400 && f.urlStd.isEmpty()) f.urlStd = u;
        }
        if (!found.isEmpty()) f.urlLow = Net.s(st.getJSONObject(found.get(found.size() - 1)[1]), "url");
        if (f.urlStd.isEmpty()) f.urlStd = !f.urlHd.isEmpty() ? f.urlHd : f.urlLow;
        if (f.urlStd.isEmpty()) throw new java.io.IOException("Keine Streams verfügbar (evtl. nur in Frankreich oder abgelaufen)");
        return f;
    }
}
