package de.mediathek.rekorder.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Merkliste.txt und Suchverlauf.txt im Aufnahme-Ordner: am PC lesbar und von Hand bearbeitbar
 * (Einträge löschen genügt, die App übernimmt die Änderung).
 */
public final class TxtLists {
    public static final String WATCH_FILE = "Merkliste.txt", HISTORY_FILE = "Suchverlauf.txt";
    private static final Pattern NUM = Pattern.compile("\\[(\\d+)\\]\\s*$");

    private TxtLists() {}

    // ------------------------------------------------------------------ Suchverlauf

    public static String formatHistory(List<String> h) {
        StringBuilder s = new StringBuilder();
        s.append("# Suchverlauf – Mediathek Rekorder (neueste zuerst, eine Suche pro Zeile)\n");
        s.append("# Zeilen dürfen gelöscht werden; die App übernimmt die Änderung beim nächsten Start.\n\n");
        for (String q : h) s.append(q.replace('\n', ' ').trim()).append('\n');
        return s.toString();
    }

    public static List<String> parseHistory(String text) {
        List<String> r = new ArrayList<>();
        for (String l : text.split("\r?\n")) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            boolean dup = false;
            for (String x : r) dup |= x.equalsIgnoreCase(l);
            if (!dup) r.add(l);
        }
        return r;
    }

    // ------------------------------------------------------------------ Merkliste

    private static String one(String s) { return s == null ? "" : s.replaceAll("\\s*[\r\n]+\\s*", " ").trim(); }

    public static String formatWatch(List<Film> list) {
        StringBuilder s = new StringBuilder();
        s.append("# Merkliste – Mediathek Rekorder (").append(list.size()).append(list.size() == 1 ? " Film" : " Filme")
                .append(", zuletzt gemerkte zuerst)\n");
        s.append("# Ein Block pro Film. Ganze Blöcke dürfen gelöscht werden; die App übernimmt das beim nächsten Start.\n");
        for (Film f : list) {
            s.append('\n');
            s.append("Titel: ").append(one(f.title)).append('\n');
            s.append("Sender: ").append(one(f.channel)).append('\n');
            if (!f.topic.isEmpty()) s.append("Thema: ").append(one(f.topic)).append('\n');
            s.append("Sendung: ").append(Fmt.date(f.timestamp)).append(" [").append(f.timestamp).append("]\n");
            if (f.duration > 0) s.append("Dauer: ").append(Fmt.duration(f.duration)).append(" [").append(f.duration).append("]\n");
            if (f.size > 0) s.append("Größe: [").append(f.size).append("]\n");
            if (!f.description.isEmpty()) s.append("Beschreibung: ").append(one(f.description)).append('\n');
            if (!f.urlHd.isEmpty()) s.append("Video HD: ").append(f.urlHd).append('\n');
            if (!f.urlStd.isEmpty()) s.append("Video: ").append(f.urlStd).append('\n');
            if (!f.urlLow.isEmpty()) s.append("Video klein: ").append(f.urlLow).append('\n');
        }
        return s.toString();
    }

    private static long num(String v) {
        Matcher m = NUM.matcher(v);
        return m.find() ? Long.parseLong(m.group(1)) : 0;
    }

    public static List<Film> parseWatch(String text) {
        List<Film> r = new ArrayList<>();
        Film f = null;
        for (String l : (text + "\n.\n").split("\r?\n")) { // "." am Ende: split verwirft sonst leere Schlusszeilen
            if (l.trim().isEmpty() || l.equals(".")) {
                if (f != null && !f.title.isEmpty()) r.add(f);
                f = null;
                continue;
            }
            if (l.startsWith("#")) continue;
            int i = l.indexOf(':');
            if (i < 0) continue;
            String k = l.substring(0, i).trim(), v = l.substring(i + 1).trim();
            if (f == null) {
                f = new Film();
                f.channel = f.topic = f.title = f.description = f.urlHd = f.urlStd = f.urlLow = "";
            }
            switch (k) {
                case "Titel": f.title = v; break;
                case "Sender": f.channel = v; break;
                case "Thema": f.topic = v; break;
                case "Sendung": f.timestamp = num(v); break;
                case "Dauer": f.duration = num(v); break;
                case "Größe": f.size = num(v); break;
                case "Beschreibung": f.description = v; break;
                case "Video HD": f.urlHd = v; break;
                case "Video": f.urlStd = v; break;
                case "Video klein": f.urlLow = v; break;
                default: break;
            }
        }
        return r;
    }
}
