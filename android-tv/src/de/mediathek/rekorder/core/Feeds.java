package de.mediathek.rekorder.core;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/** Radio.txt / RSS.txt (Name=URL), Podcasts.opml und RSS-/Atom-Feeds lesen. Reines Java, am PC testbar. */
public final class Feeds {
    public static final String RADIO_FILE = "Radio.txt", RSS_FILE = "RSS.txt", PODCAST_FILE = "Podcasts.opml";

    private Feeds() {}

    /** Ein Eintrag aus einer Name=URL-Datei; logo optional („Name=URL | Logo-URL“). */
    public static final class Entry {
        public String name, url, logo = "";
    }

    /** Zeilen „Name=URL“ bzw. „Name=URL | Logo-URL“; # = Kommentar. */
    public static List<Entry> parseList(String text) {
        List<Entry> r = new ArrayList<>();
        for (String l : text.split("\r?\n")) {
            l = l.trim();
            if (l.isEmpty() || l.startsWith("#") || l.startsWith(";")) continue;
            int i = l.indexOf('=');
            int h = l.indexOf("http");
            if (i <= 0 || (h >= 0 && h < i)) continue; // „=“ in der Adresse zählt nicht als Trenner
            Entry e = new Entry();
            e.name = l.substring(0, i).trim();
            String v = l.substring(i + 1).trim();
            int bar = v.indexOf('|');
            if (bar >= 0) {
                e.logo = v.substring(bar + 1).trim();
                v = v.substring(0, bar).trim();
            }
            e.url = v;
            if (!e.name.isEmpty() && v.matches("(?i)https?://\\S+")) r.add(e);
        }
        return r;
    }

    /** Podcasts aus einer OPML-Datei (outline mit xmlUrl). */
    public static List<Entry> parseOpml(String text) throws Exception {
        Document d = xml(text);
        NodeList ol = d.getElementsByTagName("outline");
        List<Entry> r = new ArrayList<>();
        for (int i = 0; i < ol.getLength(); i++) {
            Element o = (Element) ol.item(i);
            String url = o.getAttribute("xmlUrl").trim();
            if (url.isEmpty()) continue;
            Entry e = new Entry();
            e.url = url;
            e.name = o.getAttribute("text").trim();
            if (e.name.isEmpty()) e.name = o.getAttribute("title").trim();
            if (e.name.isEmpty()) e.name = url;
            e.logo = o.getAttribute("imageUrl").trim();
            r.add(e);
        }
        return r;
    }

    public static final class Feed {
        public String title = "", description = "", image = "";
        public final List<Item> items = new ArrayList<>();
    }

    public static final class Item {
        public String title = "", link = "", text = "", audio = "", audioType = "", image = "";
        public long time, duration;
        public final List<String> links = new ArrayList<>();
    }

    /** RSS 2.0 oder Atom. */
    public static Feed parseFeed(String text) throws Exception {
        Document d = xml(text);
        Element root = d.getDocumentElement();
        Feed f = new Feed();
        boolean atom = root.getTagName().equals("feed") || root.getTagName().endsWith(":feed");
        Element ch = atom ? root : first(root, "channel");
        if (ch == null) ch = root;
        f.title = clean(childText(ch, "title"));
        f.description = clean(htmlToText(childText(ch, "description"), null));
        Element img = first(ch, "image");
        if (img != null) f.image = childText(img, "url");
        Element it = first(ch, "itunes:image");
        if (it != null && !it.getAttribute("href").isEmpty()) f.image = it.getAttribute("href");
        if (atom && f.image.isEmpty()) f.image = childText(ch, "logo");
        NodeList items = d.getElementsByTagName(atom ? (root.getTagName().contains(":") ? root.getPrefix() + ":entry" : "entry") : "item");
        for (int i = 0; i < items.getLength(); i++) f.items.add(item((Element) items.item(i), atom));
        return f;
    }

    private static Item item(Element e, boolean atom) {
        Item r = new Item();
        r.title = clean(htmlToText(childText(e, "title"), null));
        if (atom) {
            NodeList ls = e.getElementsByTagName("link");
            for (int i = 0; i < ls.getLength(); i++) {
                Element l = (Element) ls.item(i);
                String rel = l.getAttribute("rel"), href = l.getAttribute("href");
                if (rel.equals("enclosure")) { r.audio = href; r.audioType = l.getAttribute("type"); }
                else if (r.link.isEmpty() && (rel.isEmpty() || rel.equals("alternate"))) r.link = href;
            }
            r.time = date(childText(e, "published"));
            if (r.time == 0) r.time = date(childText(e, "updated"));
        } else {
            r.link = childText(e, "link").trim();
            r.time = date(childText(e, "pubDate"));
            if (r.time == 0) r.time = date(childText(e, "dc:date"));
            Element enc = first(e, "enclosure");
            if (enc != null) {
                String type = enc.getAttribute("type");
                if (type.startsWith("image/")) r.image = enc.getAttribute("url");
                else { r.audio = enc.getAttribute("url"); r.audioType = type; }
            }
        }
        String html = childText(e, "content:encoded");
        if (html.isEmpty()) html = childText(e, "content");
        if (html.isEmpty()) html = childText(e, "description");
        if (html.isEmpty()) html = childText(e, "summary");
        if (html.isEmpty()) html = childText(e, "itunes:summary");
        Set<String> links = new LinkedHashSet<>();
        r.text = htmlToText(html, links);
        if (r.image.isEmpty()) {
            Element mt = first(e, "media:thumbnail");
            if (mt == null) mt = first(e, "media:content");
            if (mt != null && !mt.getAttribute("url").isEmpty() && !mt.getAttribute("url").matches("(?i).*\\.(mp3|mp4|m4a)(\\?.*)?$")) r.image = mt.getAttribute("url");
            Element ii = first(e, "itunes:image");
            if (r.image.isEmpty() && ii != null) r.image = ii.getAttribute("href");
            if (r.image.isEmpty()) {
                Matcher m = IMG.matcher(html);
                if (m.find()) r.image = m.group(1);
            }
        }
        String dur = childText(e, "itunes:duration").trim();
        r.duration = parseDuration(dur);
        if (!r.link.isEmpty()) links.remove(r.link);
        r.links.addAll(links);
        return r;
    }

    private static final Pattern IMG = Pattern.compile("<img[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern HREF = Pattern.compile("<a\\s[^>]*href=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    static long parseDuration(String d) {
        if (d.isEmpty()) return 0;
        try {
            String[] p = d.split(":");
            long s = 0;
            for (String x : p) s = s * 60 + Long.parseLong(x.trim());
            return s;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** HTML in lesbaren Text; Verweise (href) werden in links gesammelt. */
    public static String htmlToText(String html, Set<String> links) {
        if (html == null || html.isEmpty()) return "";
        if (links != null) {
            Matcher m = HREF.matcher(html);
            while (m.find()) {
                String u = entities(m.group(1)).trim();
                if (u.startsWith("http")) links.add(u);
            }
        }
        String s = html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "");
        s = s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</(p|div|h\\d|li|tr|blockquote)>", "\n\n").replaceAll("(?i)<li[^>]*>", "• ");
        s = s.replaceAll("<[^>]*>", "");
        s = entities(s);
        s = s.replaceAll("[ \\t\\u00a0]+", " ").replaceAll(" *\n *", "\n").replaceAll("\n{3,}", "\n\n");
        return s.trim();
    }

    private static final Pattern NUM = Pattern.compile("&#(x?)([0-9a-fA-F]+);");

    static String entities(String s) {
        Matcher m = NUM.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int c;
            try { c = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16); } catch (NumberFormatException e) { c = '?'; }
            m.appendReplacement(b, Matcher.quoteReplacement(c == 160 ? " " : new String(Character.toChars(c))));
        }
        m.appendTail(b);
        return b.toString().replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&apos;", "'").replace("&auml;", "ä").replace("&ouml;", "ö").replace("&uuml;", "ü").replace("&Auml;", "Ä")
                .replace("&Ouml;", "Ö").replace("&Uuml;", "Ü").replace("&szlig;", "ß").replace("&ndash;", "–").replace("&mdash;", "—")
                .replace("&bdquo;", "„").replace("&ldquo;", "“").replace("&rdquo;", "”").replace("&hellip;", "…").replace("&amp;", "&");
    }

    private static String clean(String s) { return s.replaceAll("\\s+", " ").trim(); }

    // ------------------------------------------------------------------ XML

    private static Document xml(String text) throws Exception {
        String t = text.trim();
        if (t.startsWith("\ufeff")) t = t.substring(1);
        // HTML-Entities, die XML nicht kennt, vorher ersetzen (kommen in Feeds häufig vor)
        t = t.replaceAll("&(?!(amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);)([a-zA-Z]+);", "&amp;$2;");
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(false);
        f.setExpandEntityReferences(false);
        try { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); } catch (Exception ignored) { }
        DocumentBuilder b = f.newDocumentBuilder();
        return b.parse(new ByteArrayInputStream(t.getBytes(StandardCharsets.UTF_8)));
    }

    /** Erstes direktes Kind mit diesem Namen. */
    private static Element first(Element e, String tag) {
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && ((Element) n).getTagName().equals(tag)) return (Element) n;
        }
        return null;
    }

    private static String childText(Element e, String tag) {
        Element c = first(e, tag);
        return c == null ? "" : c.getTextContent();
    }

    public static long date(String s) {
        s = s == null ? "" : s.trim();
        if (s.isEmpty()) return 0;
        String[] fmts = {"EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z", "dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd"};
        for (String p : fmts) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.ENGLISH);
                if (p.endsWith("'Z'")) f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                return f.parse(s).getTime() / 1000;
            } catch (Exception ignored) { }
        }
        return 0;
    }
}
