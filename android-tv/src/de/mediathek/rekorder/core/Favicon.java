package de.mediathek.rekorder.core;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Symbol einer Webseite finden – direkt auf der Seite selbst, ohne fremden Symbol-Dienst. */
public final class Favicon {
    private static final Pattern LINK = Pattern.compile("<link\\s[^>]*>", Pattern.CASE_INSENSITIVE);

    private Favicon() {}

    /** Mögliche Symbol-Adressen, die beste zuerst. */
    public static List<String> candidates(String page) throws Exception {
        String base = page, html = "";
        try {
            HttpURLConnection c = Http.open("GET", page, -1, -1);
            try (InputStream in = c.getInputStream()) {
                base = c.getURL().toString();
                byte[] b = new byte[256 * 1024]; // die Angaben stehen im Kopf der Seite
                int n = 0, k;
                while (n < b.length && (k = in.read(b, n, b.length - n)) > 0) n += k;
                html = new String(b, 0, n, StandardCharsets.UTF_8);
            } finally {
                c.disconnect();
            }
        } catch (Exception ignored) { /* manche Seiten lehnen Apps ab; das Symbol geht oft trotzdem */ }
        List<String> r = new ArrayList<>();
        List<Integer> score = new ArrayList<>();
        Matcher m = LINK.matcher(html);
        while (m.find()) {
            String rel = attr(m.group(), "rel").toLowerCase(java.util.Locale.ROOT), href = attr(m.group(), "href");
            if (!rel.contains("icon") || rel.contains("mask-icon") || href.isEmpty() || href.startsWith("data:")) continue;
            if (href.toLowerCase(java.util.Locale.ROOT).split("[?#]")[0].endsWith(".svg")) continue; // kann Android nicht zeichnen
            Matcher z = Pattern.compile("(\\d+)x\\d+").matcher(attr(m.group(), "sizes"));
            int s = z.find() ? Integer.parseInt(z.group(1)) : rel.contains("apple") ? 180 : 32;
            if (s > 512) s = 40;
            int i = 0;
            while (i < r.size() && score.get(i) >= s) i++;
            r.add(i, Http.resolve(base, href.replace("&amp;", "&")));
            score.add(i, s);
        }
        r.add(Http.resolve(base, "/apple-touch-icon.png"));
        r.add(Http.resolve(base, "/favicon.ico"));
        return r;
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\b" + name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return "";
        return (m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)).trim();
    }
}
