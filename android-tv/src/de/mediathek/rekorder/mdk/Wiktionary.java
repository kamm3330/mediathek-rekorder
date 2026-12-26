package de.mediathek.rekorder.mdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Wörterbuch: Wiktionary über die offizielle MediaWiki-API (en.wiktionary.org und de.wiktionary.org). */
public final class Wiktionary {
    private Wiktionary() {}

    /** lang: „en“, „de“ oder „“ = beide. */
    public static Node search(String q, String lang) {
        return Node.folder("„" + q + "“", "Wiktionary-Suche", () -> {
            List<Node> r = new ArrayList<>();
            Exception err = null;
            for (String l : lang.isEmpty() ? new String[]{"de", "en"} : new String[]{lang}) {
                try { r.addAll(find(q, l, lang.isEmpty())); } catch (Exception e) { err = e; }
            }
            if (r.isEmpty() && err != null) throw err;
            if (r.isEmpty()) r.add(Node.note("(nichts gefunden)", "Kein Eintrag zu „" + q + "“."));
            return r;
        });
    }

    private static String api(String lang) { return "https://" + lang + ".wiktionary.org/w/api.php?format=json&formatversion=2&action="; }

    /** Bei „zu viele Anfragen“ (429) einmal kurz warten. */
    private static String get(String url) throws Exception {
        try { return Net.text(url); } catch (java.io.IOException e) {
            if (!String.valueOf(e.getMessage()).contains("429")) throw e;
            Thread.sleep(3000);
            try { return Net.text(url); } catch (java.io.IOException x) {
                throw String.valueOf(x.getMessage()).contains("429") ? new java.io.IOException("Wiktionary ist gerade überlastet, bitte in einer Minute noch einmal versuchen.") : x;
            }
        }
    }

    /** Zuerst genaue Treffer und Wortanfänge, dann Volltexttreffer. */
    private static List<Node> find(String q, String lang, boolean both) throws Exception {
        List<String> t = new ArrayList<>();
        JSONArray p = new JSONArray(get(api(lang) + "opensearch&limit=12&namespace=0&search=" + Net.enc(q))).optJSONArray(1);
        for (int i = 0; p != null && i < p.length(); i++) if (!t.contains(p.optString(i))) t.add(p.optString(i));
        int exact = t.size();
        // Volltextsuche nur, wenn es kaum passende Wörter gibt (weniger Abfragen)
        JSONArray s = exact > 4 ? new JSONArray() : Net.a(Net.o(new JSONObject(get(api(lang) + "query&list=search&srlimit=20&srprop=&srsearch=" + Net.enc(q))), "query"), "search");
        for (int i = 0; i < s.length(); i++) {
            String x = Net.s(s.optJSONObject(i), "title");
            if (!x.isEmpty() && !t.contains(x)) t.add(x);
        }
        List<Node> r = new ArrayList<>();
        int max = both ? Math.max(10, exact) : t.size();
        for (int i = 0; i < Math.min(max, t.size()); i++) {
            String w = t.get(i);
            Node n = Node.note(both ? w + "  (" + (lang.equals("de") ? "deutsch" : "englisch") + ")" : w, "");
            n.more = () -> text(w, lang);
            r.add(n);
        }
        return r;
    }

    static String[] text(String word, String lang) throws Exception {
        JSONArray pages = Net.a(Net.o(new JSONObject(get(api(lang) + "query&prop=extracts&explaintext=1&redirects=1&titles=" + Net.enc(word))), "query"), "pages");
        String raw = pages.length() == 0 ? "" : Net.s(pages.getJSONObject(0), "extract");
        if (raw.isEmpty()) throw new java.io.IOException("Eintrag nicht gefunden");
        return new String[]{format(raw) + "\n\nQuelle: " + lang + ".wiktionary.org (CC BY-SA 4.0)", null};
    }

    /** Abschnitte wie bei Wikipedia, aber Zeilen einer Liste dicht untereinander; Leeres entfällt. */
    static String format(String raw) {
        StringBuilder b = new StringBuilder();
        List<String> heads = new ArrayList<>();
        for (String l : raw.replace("\r", "").split("\n")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(={2,6})\\s*(.*?)\\s*=+\\s*$").matcher(l);
            if (m.matches()) {
                int lvl = m.group(1).length();
                while (!heads.isEmpty() && level(heads.get(heads.size() - 1)) >= lvl) heads.remove(heads.size() - 1);
                heads.add((lvl == 2 ? "▌ " : lvl == 3 ? "▸ " : lvl == 4 ? "   · " : "      · ") + (lvl == 2 ? m.group(2).toUpperCase(java.util.Locale.GERMAN) : m.group(2)));
                continue;
            }
            if (l.trim().isEmpty()) continue;
            for (String h : heads) b.append(b.length() > 0 ? "\n\n" : "").append(h);
            heads.clear();
            // Zwischenüberschriften im deutschen Wiktionary: „Bedeutungen:“
            b.append(l.matches("[A-ZÄÖÜ][\\p{L} /-]{3,40}:") && b.length() > 0 ? "\n\n" : b.length() > 0 ? "\n" : "").append(l.trim());
        }
        return b.toString();
    }

    private static int level(String h) { return h.startsWith("▌") ? 2 : h.startsWith("▸") ? 3 : h.startsWith("   · ") ? 4 : 5; }
}
