package de.mediathek.rekorder.mdk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Übersetzen mit MyMemory (ohne Schlüssel, etwa 5000 Zeichen am Tag, höchstens 500 je Anfrage). */
public final class Translate {
    private Translate() {}

    private static final String API = "https://api.mymemory.translated.net/get?q=";
    private static final int MAX = 450;

    public static final class Result {
        public String text = "";
        /** Erkannte Sprache (nur bei automatischer Erkennung) oder "". */
        public String from = "";
        /** Weitere Übersetzungen eines Wortes. */
        public final Set<String> more = new LinkedHashSet<>();
    }

    /** from leer = automatisch erkennen. */
    public static Result run(String text, String from, String to) throws Exception {
        Result r = new Result();
        StringBuilder b = new StringBuilder();
        List<String> parts = split(text.trim());
        String src = from;
        for (String p : parts) {
            if (p.trim().isEmpty()) { b.append(p); continue; }
            String core = p.trim(), lead = p.substring(0, p.indexOf(core)), tail = p.substring(p.indexOf(core) + core.length());
            JSONObject o;
            try {
                o = Net.json(API + Net.enc(core) + "&langpair=" + Net.enc((src.isEmpty() ? "Autodetect" : src) + "|" + to));
            } catch (Exception e) {
                if (String.valueOf(e.getMessage()).contains("429")) throw new java.io.IOException(LIMIT);
                throw e;
            }
            JSONObject d = Net.o(o, "responseData");
            String t = Net.clean(Net.s(d, "translatedText")), status = Net.s(o, "responseStatus");
            if (o.optBoolean("quotaFinished") || status.equals("429") || t.startsWith("MYMEMORY WARNING")) throw new java.io.IOException(LIMIT);
            if (t.contains("DISTINCT LANGUAGES")) t = core; // schon in der Zielsprache
            else if (!status.equals("200")) throw new java.io.IOException("Übersetzung nicht möglich: " + (Net.s(o, "responseDetails").isEmpty() ? status : Net.s(o, "responseDetails")));
            String found = Net.s(d, "detectedLanguage");
            if (src.isEmpty() && !found.isEmpty()) r.from = src = found; // Rest des Textes in derselben Sprache
            b.append(lead).append(t).append(tail);
            if (parts.size() == 1 && core.split("\\s+").length <= 3) {
                JSONArray m = Net.a(o, "matches");
                for (int i = 0; i < m.length(); i++) {
                    String x = Net.clean(Net.s(m.getJSONObject(i), "translation")).trim();
                    if (m.getJSONObject(i).optDouble("match") >= 0.9 && !x.equalsIgnoreCase(t) && x.length() < 80) r.more.add(x);
                }
            }
        }
        r.text = b.toString();
        return r;
    }

    private static final String LIMIT = "Das kostenlose Tageskontingent des Übersetzungsdienstes ist aufgebraucht. Morgen geht es weiter.";

    private static int size(String s) { return s.getBytes(StandardCharsets.UTF_8).length; }

    /** Teile bis MAX Bytes, möglichst an Absatz, Satzende oder Wortgrenze; aneinandergehängt ergeben sie wieder den Text. */
    static List<String> split(String s) {
        List<String> r = new ArrayList<>();
        while (size(s) > MAX) {
            int end = 0, n = 0;
            while (end < s.length()) {
                int c = s.codePointAt(end), w = c < 0x80 ? 1 : c < 0x800 ? 2 : c < 0x10000 ? 3 : 4;
                if (n + w > MAX) break;
                n += w;
                end += Character.charCount(c);
            }
            String head = s.substring(0, end);
            int cut = head.lastIndexOf('\n') + 1;
            if (cut < end / 3) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[.!?…。！？][\"“”»)]*\\s+|[。！？]").matcher(head);
                while (m.find()) cut = Math.max(cut, m.end());
            }
            if (cut < end / 3) cut = Math.max(cut, head.lastIndexOf(' ') + 1);
            if (cut <= 0) cut = end;
            r.add(s.substring(0, cut));
            s = s.substring(cut);
        }
        r.add(s);
        return r;
    }
}
