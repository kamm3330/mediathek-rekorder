package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Abruf und kleine Text-Hilfen für die Mediatheken. */
final class Net {
    private Net() {}

    static String text(String url) throws Exception { return Http.getText(url)[1]; }

    static JSONObject json(String url) throws Exception {
        String t = text(url).trim();
        if (t.isEmpty()) throw new java.io.IOException("Leere Antwort vom Sender");
        if (t.startsWith("[")) return new JSONObject().put("list", new JSONArray(t));
        JSONObject o = new JSONObject(t);
        String code = o.optString("code", "");
        if (!code.isEmpty() && o.has("message") && !o.has("elems")) throw new java.io.IOException(code + ": " + o.optString("message"));
        return o;
    }

    /** Wert als Text; JSON-null und fehlend = "". */
    static String s(JSONObject o, String k) {
        if (o == null || o.isNull(k)) return "";
        return o.optString(k, "").trim();
    }

    static JSONObject o(JSONObject o, String k) { return o == null ? null : o.optJSONObject(k); }

    static JSONArray a(JSONObject o, String k) {
        JSONArray r = o == null ? null : o.optJSONArray(k);
        return r == null ? new JSONArray() : r;
    }

    private static final Pattern TAG = Pattern.compile("<[^>]*>"), NUM = Pattern.compile("&#(x?)([0-9a-fA-F]+);");

    /** HTML-Reste entfernen und Entities auflösen. */
    static String clean(String s) {
        if (s == null || s.isEmpty()) return "";
        s = s.replace("</span><span", "</span> <span");
        s = TAG.matcher(s).replaceAll("");
        Matcher m = NUM.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int c;
            try {
                c = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
            } catch (NumberFormatException e) {
                c = '?';
            }
            m.appendReplacement(b, Matcher.quoteReplacement(c == 160 ? " " : new String(Character.toChars(c))));
        }
        m.appendTail(b);
        return b.toString().replace("&amp;", "&").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&nbsp;", " ").replace("&apos;", "'").replaceAll("[ \\t]+", " ").trim();
    }

    /** Mehrere Zeilen, leere weglassen. */
    static String lines(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty()) continue;
            if (b.length() > 0) b.append('\n');
            b.append(p.trim());
        }
        return b.toString();
    }

    /** Teile mit „ · “ verbinden, leere weglassen. */
    static String dots(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty()) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(p.trim());
        }
        return b.toString();
    }

    static String minutes(long seconds) {
        if (seconds <= 0) return "";
        long m = Math.max(1, Math.round(seconds / 60.0));
        return m >= 60 ? (m / 60) + " Std. " + (m % 60) + " Min." : m + " Min.";
    }

    /** ISO-Zeit (2026-12-11T20:15:00Z / +01:00) in Sekunden seit 1970; 0 wenn unlesbar. */
    static long iso(String t) {
        if (t == null || t.length() < 19) return 0;
        try {
            String x = t.replace("Z", "+0000").replaceAll("\\.\\d+", "");
            if (x.length() > 22 && x.charAt(x.length() - 3) == ':') x = x.substring(0, x.length() - 3) + x.substring(x.length() - 2);
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT);
            return f.parse(x).getTime() / 1000;
        } catch (Exception e) {
            return 0;
        }
    }

    /** dd.MM.yyyy in Sekunden; 0 wenn unlesbar. */
    static long german(String t) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN);
            f.setTimeZone(TimeZone.getTimeZone("Europe/Berlin"));
            return f.parse(t.trim()).getTime() / 1000;
        } catch (Exception e) {
            return 0;
        }
    }

    static String date(long sec) {
        if (sec <= 0) return "";
        SimpleDateFormat f = new SimpleDateFormat("EE dd.MM.yyyy HH:mm", Locale.GERMAN);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Berlin"));
        return f.format(new Date(sec * 1000));
    }

    static String day(long sec) {
        SimpleDateFormat f = new SimpleDateFormat("EEEE, dd.MM.", Locale.GERMAN);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Berlin"));
        return f.format(new Date(sec * 1000));
    }

    static String isoDay(long sec) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Berlin"));
        return f.format(new Date(sec * 1000));
    }

    static String hhmm(long sec) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("Europe/Berlin"));
        return f.format(new Date(sec * 1000));
    }

    /** Adresse relativ zu einer Basis auflösen. */
    static String abs(String base, String ref) {
        try {
            return Http.resolve(base, ref);
        } catch (Exception e) {
            return ref;
        }
    }

    static String enc(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
