package de.mediathek.rekorder.mdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Wikipedia (deutsch): Suche und Artikeltext über die offizielle MediaWiki-API. */
public final class Wiki {
    private static final String API = "https://de.wikipedia.org/w/api.php?format=json&formatversion=2&action=query";

    private Wiki() {}

    /** Suchergebnisse; der Artikel wird erst beim Anwählen geladen (Node.more). */
    public static Node search(String q) {
        return Node.folder("„" + q + "“", "Wikipedia-Suche", () -> {
            JSONObject o = Net.json(API + "&list=search&srlimit=50&srprop=snippet%7Cwordcount&srsearch=" + Net.enc(q));
            JSONArray l = Net.a(Net.o(o, "query"), "search");
            List<Node> r = new ArrayList<>();
            for (int i = 0; i < l.length(); i++) {
                JSONObject x = l.getJSONObject(i);
                String title = Net.s(x, "title");
                int words = x.optInt("wordcount", 0);
                r.add(article(title, Net.clean(Net.s(x, "snippet")) + (words > 0 ? " …\n\n(" + words + " Wörter)" : "")));
            }
            if (r.isEmpty()) {
                // Vorschlag „Meinten Sie …“
                String sug = Net.s(Net.o(Net.o(o, "query"), "searchinfo"), "suggestion");
                if (!sug.isEmpty()) r.add(Node.folder("Meinten Sie „" + sug + "“?", "", () -> search(sug).loader.load()));
                else r.add(Node.note("(nichts gefunden)", "Kein Artikel zu „" + q + "“."));
            }
            return r;
        });
    }

    public static Node article(String title, String preview) {
        Node n = Node.note(title, preview);
        n.more = () -> text(title);
        return n;
    }

    /** {Text, Bild} eines Artikels; Abschnittsüberschriften als eigene Zeilen. */
    static String[] text(String title) throws Exception {
        JSONObject o = Net.json(API + "&prop=extracts%7Cpageimages&explaintext=1&exsectionformat=wiki&piprop=thumbnail"
                + "&pithumbsize=800&redirects=1&titles=" + Net.enc(title));
        JSONArray pages = Net.a(Net.o(o, "query"), "pages");
        if (pages.length() == 0) throw new java.io.IOException("Artikel nicht gefunden");
        JSONObject p = pages.getJSONObject(0);
        if (p.optBoolean("missing", false)) throw new java.io.IOException("Artikel nicht gefunden");
        String t = format(Net.s(p, "extract"));
        String img = Net.s(Net.o(p, "thumbnail"), "source");
        return new String[]{t.isEmpty() ? "(kein Text)" : t, img.isEmpty() ? null : img};
    }

    /** „== Geschichte ==“ → „▌ GESCHICHTE“, tiefere Ebenen eingerückt; leere Abschnitte (Einzelnachweise …) entfallen. */
    static String format(String raw) {
        String[] lines = raw.replace("\r", "").split("\n");
        StringBuilder b = new StringBuilder();
        String pendingHead = null;
        for (String l : lines) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(={2,6})\\s*(.*?)\\s*=+\\s*$").matcher(l);
            if (m.matches()) {
                int lvl = m.group(1).length();
                String h = m.group(2);
                pendingHead = lvl == 2 ? "▌ " + h.toUpperCase(java.util.Locale.GERMAN) : (lvl == 3 ? "▸ " : "   · ") + h;
                continue;
            }
            if (l.trim().isEmpty()) continue;
            if (pendingHead != null) {
                b.append(b.length() > 0 ? "\n\n" : "").append(pendingHead).append("\n");
                pendingHead = null;
            } else if (b.length() > 0) {
                b.append("\n\n");
            }
            b.append(l.trim());
        }
        return b.toString();
    }
}
