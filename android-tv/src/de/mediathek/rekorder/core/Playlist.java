package de.mediathek.rekorder.core;

import com.jcraft.jsch.ChannelSftp;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Wiedergabelisten (M3U/M3U8, PLS, XSPF, ASX/WAX/WVX, WPL) lesen und ihre Einträge auf dem Netzlaufwerk finden. Reines Java. */
public final class Playlist {
    private Playlist() {}

    public static final class Item {
        public String title = "", location = "", logo = "";
        /** Sekunden, 0 = unbekannt. */
        public long duration;

        /** Internet-Adresse (kein Pfad)? */
        public boolean remote() { return location.matches("(?i)[a-z][a-z0-9+.-]+://.*") && !location.matches("(?i)file:.*"); }
    }

    /** Eintrag im Playlist-Ordner. */
    public static final class Entry {
        public final String path, name;
        public final boolean dir;
        Entry(String path, String name, boolean dir) { this.path = path; this.name = name; this.dir = dir; }
    }

    public static final class Listing {
        public final List<Entry> dirs = new ArrayList<>(), lists = new ArrayList<>(), media = new ArrayList<>();
    }

    private static final String[] LISTS = {".m3u", ".m3u8", ".pls", ".xspf", ".asx", ".wax", ".wvx", ".wpl"};
    private static final String[] AUDIO = {".mp3", ".m4a", ".m4b", ".aac", ".flac", ".ogg", ".oga", ".opus", ".wav", ".mp2", ".mka", ".ac3", ".amr"};

    private static boolean ends(String name, String[] ext) {
        String l = name.toLowerCase(Locale.ROOT);
        for (String e : ext) if (l.endsWith(e)) return true;
        return false;
    }

    public static boolean isList(String name) { return ends(name, LISTS); }

    /** Adresse ohne Parameter. */
    private static String bare(String url) { return url.split("[?#|]")[0]; }

    /** Video mit fester Länge (Stelle merken lohnt sich), kein Livestream. */
    public static boolean isVideoFile(String location) {
        return Sftp.isMedia(location.contains("://") ? bare(location) : location);
    }

    /** Verweis auf eine weitere Playlist im Netz (Radiosender)? .m3u8 spielt der Player selbst. */
    public static boolean isRemoteList(String url) {
        return isList(bare(url)) && !bare(url).toLowerCase(Locale.ROOT).endsWith(".m3u8");
    }

    // ------------------------------------------------------------------ Lesen

    /** UTF-8, sonst Windows-1252 (ältere .m3u). */
    public static String decode(byte[] b) {
        int from = b.length >= 3 && (b[0] & 255) == 0xEF && (b[1] & 255) == 0xBB && (b[2] & 255) == 0xBF ? 3 : 0;
        if (b.length >= 2 && (b[0] & 255) == 0xFF && (b[1] & 255) == 0xFE) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        if (b.length >= 2 && (b[0] & 255) == 0xFE && (b[1] & 255) == 0xFF) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b, from, b.length - from)).toString();
        } catch (CharacterCodingException e) {
            return new String(b, Charset.forName("windows-1252"));
        }
    }

    /** Format nach Inhalt, nicht nach Endung. */
    public static List<Item> parse(String text) throws FatalException {
        String head = text.substring(0, Math.min(2000, text.length())).toLowerCase(Locale.ROOT);
        List<Item> r;
        if (head.contains("[playlist]")) r = pls(text);
        else if (head.contains("<asx")) r = asx(text);
        else if (head.contains("<smil") || head.contains("<?wpl")) r = wpl(text);
        else if (head.contains("<playlist")) r = xspf(text);
        else r = m3u(text);
        for (Item i : r) if (i.title.isEmpty()) i.title = name(i.location);
        return r;
    }

    private static final Pattern ATTR = Pattern.compile("([\\w-]+)=\"([^\"]*)\"");

    private static List<Item> m3u(String text) throws FatalException {
        if (text.contains("#EXT-X-TARGETDURATION") || text.contains("#EXT-X-STREAM-INF"))
            throw new FatalException("Das ist keine Playlist, sondern die Segmentliste eines einzelnen HLS-Streams.");
        List<Item> r = new ArrayList<>();
        Item next = new Item();
        for (String l : text.split("\r\n|\r|\n")) {
            l = l.trim();
            if (l.isEmpty()) continue;
            if (l.toUpperCase(Locale.ROOT).startsWith("#EXTINF:")) {
                String s = l.substring(8), rest = s;
                Matcher m = ATTR.matcher(s);
                String named = "";
                while (m.find()) {
                    if (m.group(1).equalsIgnoreCase("tvg-logo") || m.group(1).equalsIgnoreCase("logo")) next.logo = m.group(2).trim();
                    if (m.group(1).equalsIgnoreCase("tvg-name")) named = m.group(2).trim();
                }
                rest = m.replaceAll(""); // Kommas in Attributen stören sonst
                int c = rest.indexOf(',');
                next.title = c < 0 ? named : rest.substring(c + 1).trim();
                if (next.title.isEmpty()) next.title = named;
                next.duration = seconds((c < 0 ? rest : rest.substring(0, c)).trim().split("\\s")[0]);
            } else if (l.toUpperCase(Locale.ROOT).startsWith("#EXTIMG:")) {
                next.logo = l.substring(8).trim();
            } else if (!l.startsWith("#")) {
                next.location = l;
                r.add(next);
                next = new Item();
            }
        }
        return r;
    }

    private static long seconds(String s) {
        try { return Math.max(0, (long) Double.parseDouble(s)); } catch (NumberFormatException e) { return 0; }
    }

    private static List<Item> pls(String text) {
        java.util.TreeMap<Integer, Item> m = new java.util.TreeMap<>();
        Matcher x = Pattern.compile("(?im)^\\s*(File|Title|Length)(\\d{1,6})\\s*=(.*)$").matcher(text);
        while (x.find()) {
            Item i = m.computeIfAbsent(Integer.parseInt(x.group(2)), k -> new Item());
            String v = x.group(3).trim();
            switch (x.group(1).toLowerCase(Locale.ROOT)) {
                case "file": i.location = v; break;
                case "title": i.title = v; break;
                default: i.duration = seconds(v);
            }
        }
        List<Item> r = new ArrayList<>();
        for (Item i : m.values()) if (!i.location.isEmpty()) r.add(i);
        return r;
    }

    private static List<Item> xspf(String text) {
        List<Item> r = new ArrayList<>();
        for (String t : blocks(text, "track")) {
            Item i = new Item();
            i.location = tag(t, "location");
            String by = tag(t, "creator");
            i.title = tag(t, "title");
            if (!by.isEmpty() && !i.title.isEmpty()) i.title = by + " – " + i.title;
            if (i.title.isEmpty()) i.title = name(unescape(i.location)); // Adressen sind hier immer kodiert
            i.logo = tag(t, "image");
            i.duration = seconds(tag(t, "duration")) / 1000;
            if (!i.location.isEmpty()) r.add(i);
        }
        return r;
    }

    private static List<Item> asx(String text) {
        List<Item> r = new ArrayList<>();
        for (String t : blocks(text, "entry")) {
            Item i = new Item();
            Matcher m = Pattern.compile("(?is)<ref\\b[^>]*?href\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").matcher(t);
            if (!m.find()) continue;
            i.location = value(m.group(2) != null ? m.group(2) : m.group(3));
            i.title = tag(t, "title");
            r.add(i);
        }
        return r;
    }

    private static List<Item> wpl(String text) {
        List<Item> r = new ArrayList<>();
        Matcher m = Pattern.compile("(?is)<media\\b[^>]*?src\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").matcher(text);
        while (m.find()) {
            Item i = new Item();
            i.location = value(m.group(2) != null ? m.group(2) : m.group(3));
            if (!i.location.isEmpty()) r.add(i);
        }
        return r;
    }

    private static List<String> blocks(String text, String tag) {
        List<String> r = new ArrayList<>();
        Matcher m = Pattern.compile("(?is)<" + tag + "\\b[^>]*>(.*?)</" + tag + "\\s*>").matcher(text);
        while (m.find()) r.add(m.group(1));
        return r;
    }

    private static String tag(String block, String tag) {
        Matcher m = Pattern.compile("(?is)<" + tag + "\\b[^>]*>(.*?)</" + tag + "\\s*>").matcher(block);
        return m.find() ? value(m.group(1)) : "";
    }

    private static String value(String s) {
        Matcher c = Pattern.compile("(?s)^\\s*<!\\[CDATA\\[(.*?)\\]\\]>\\s*$").matcher(s);
        return c.matches() ? c.group(1).trim() : Feeds.entities(s).trim();
    }

    /** Anzeigename aus Pfad oder Adresse: Dateiname ohne Endung. */
    public static String name(String location) {
        String s = location.contains("://") ? unescape(bare(location)) : location;
        s = s.replaceAll("[/\\\\]+$", "");
        s = s.substring(Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\')) + 1);
        String n = s.replaceFirst("\\.[A-Za-z0-9]{2,4}$", "");
        return n.isEmpty() ? location : n;
    }

    private static String unescape(String s) {
        try { return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { return s; }
    }

    // ------------------------------------------------------------------ Netzlaufwerk

    private static String join(String dir, String name) { return dir.endsWith("/") ? dir + name : dir + "/" + name; }

    /** Unterordner, Playlisten und abspielbare Dateien eines Ordners (A–Z, Zahlen der Größe nach). */
    public static Listing list(Sftp s, String dir) throws Exception {
        Listing r = new Listing();
        for (ChannelSftp.LsEntry e : s.ch.ls(Sftp.esc(dir))) {
            String n = e.getFilename();
            if (n.startsWith(".") || n.startsWith("@") || n.equals("#recycle")) continue;
            boolean d = e.getAttrs().isDir() || e.getAttrs().isLink() && s.isDirSafe(join(dir, n));
            Entry x = new Entry(join(dir, n), n, d);
            if (d) r.dirs.add(x);
            else if (isList(n)) r.lists.add(x);
            else if (Sftp.isMedia(n) || ends(n, AUDIO)) r.media.add(x);
        }
        java.util.Comparator<Entry> c = (a, b) -> natural(a.name, b.name);
        r.dirs.sort(c);
        r.lists.sort(c);
        r.media.sort(c);
        return r;
    }

    /** Vergleich mit Zahlen: „2 …“ vor „10 …“. */
    static int natural(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (x >= '0' && x <= '9' && y >= '0' && y <= '9') {
                int p = i, q = j;
                while (p < a.length() && a.charAt(p) >= '0' && a.charAt(p) <= '9') p++;
                while (q < b.length() && b.charAt(q) >= '0' && b.charAt(q) <= '9') q++;
                int c = new java.math.BigInteger(a.substring(i, p)).compareTo(new java.math.BigInteger(b.substring(j, q)));
                if (c != 0) return c;
                i = p;
                j = q;
            } else {
                int c = Character.compare(Character.toLowerCase(x), Character.toLowerCase(y));
                if (c != 0) return c;
                i++;
                j++;
            }
        }
        int c = Integer.compare(a.length() - i, b.length() - j);
        return c != 0 ? c : a.compareTo(b);
    }

    public static List<Item> read(Sftp s, String path) throws Exception {
        try (InputStream in = s.ch.get(Sftp.esc(path))) {
            return parse(decode(Http.readAll(in, 8 * 1024 * 1024)));
        }
    }

    /** Die abspielbaren Dateien eines Ordners als Playlist. */
    public static List<Item> files(Listing l) {
        List<Item> r = new ArrayList<>();
        for (Entry e : l.media) {
            Item i = new Item();
            i.location = e.path;
            i.title = e.name.replaceFirst("\\.[A-Za-z0-9]{2,4}$", "");
            r.add(i);
        }
        return r;
    }

    /**
     * Mögliche Orte eines Eintrags, beste zuerst. Passt ein absoluter Pfad nicht (Liste stammt von einem anderen PC,
     * z. B. D:\Musik\… oder ein anderer Einhängepunkt), werden die hinteren Teile des Pfads in den Ordnern über der Playlist gesucht.
     */
    static List<String> candidates(String dir, String location) {
        String l = location;
        boolean uri = l.matches("(?i)file:.*");
        if (uri) l = l.replaceFirst("(?i)^file:(//(localhost)?(?=/))?", "").replaceFirst("^//+", "/");
        boolean drive = l.matches("(?s)/?[A-Za-z]:[/\\\\].*");
        if (drive || l.contains("\\") && !l.contains("/")) l = l.replace('\\', '/');
        if (drive) l = l.replaceFirst("^/?[A-Za-z]:", "");
        Set<String> r = new LinkedHashSet<>(), forms = new LinkedHashSet<>();
        if (uri) forms.add(unescape(l));
        forms.add(l);
        forms.add(unescape(l));
        for (String f : forms) r.add(normalize(f.startsWith("/") ? f : join(dir, f)));
        for (String f : forms) {
            String[] p = f.replaceFirst("^/+", "").split("/+");
            for (int from = f.startsWith("/") ? 0 : 1; from < p.length; from++) {
                String tail = String.join("/", java.util.Arrays.copyOfRange(p, from, p.length));
                for (String d = dir; ; d = d.substring(0, Math.max(1, d.lastIndexOf('/')))) {
                    if (r.size() < 60) r.add(normalize(join(d, tail)));
                    if (d.length() <= 1) break;
                }
            }
        }
        return new ArrayList<>(r);
    }

    static String normalize(String p) {
        java.util.ArrayDeque<String> s = new java.util.ArrayDeque<>();
        for (String x : p.split("/+")) {
            if (x.isEmpty() || x.equals(".")) continue;
            if (x.equals("..")) s.pollLast();
            else s.addLast(x);
        }
        return "/" + String.join("/", s);
    }

    /** Absoluter Pfad der Datei auf dem Server. */
    public static String find(Sftp s, String dir, String location) throws Exception {
        for (String c : candidates(dir, location)) if (s.size(c) >= 0 && !s.isDir(c)) return c;
        throw new FatalException("Datei nicht gefunden: " + location);
    }
}
