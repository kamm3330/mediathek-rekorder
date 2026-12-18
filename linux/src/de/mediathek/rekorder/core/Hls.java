package de.mediathek.rekorder.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minimaler HLS-Playlist-Leser (VOD). */
public final class Hls {
    public static class Variant {
        public String url, audioUrl = "", resolution = "", codecs = "";
        public long bandwidth;
        public int height;

        public boolean isHevc() { return codecs.contains("hev1") || codecs.contains("hvc1"); }
    }

    public static class Seg {
        public String url, keyUrl;
        public long off, len = -1, seq;
        public double dur, start;
        public byte[] iv;
    }

    public static class Media {
        public final List<Seg> segs = new ArrayList<>();
        public Seg map;
        public double duration;

        public boolean isFmp4() { return map != null; }

        /** Exakte Größe, falls die Playlist Byte-Bereiche nennt; sonst -1. */
        public long exactSize() {
            long s = map == null ? 0 : map.len;
            if (s < 0) return -1;
            for (Seg x : segs) { if (x.len < 0) return -1; s += x.len; }
            return s;
        }
    }

    public static class Playlist {
        public final List<Variant> variants = new ArrayList<>();
        public Media media;
    }

    private static final Pattern ATTR = Pattern.compile("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)");

    private Hls() {}

    static String attr(String line, String name) {
        Matcher m = ATTR.matcher(line.substring(line.indexOf(':') + 1));
        while (m.find()) {
            if (m.group(1).equals(name)) {
                String v = m.group(2);
                return v.startsWith("\"") ? v.substring(1, v.length() - 1) : v;
            }
        }
        return "";
    }

    static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    public static Playlist load(String url) throws IOException, FatalException {
        String[] r = Http.getText(url);
        if (!r[1].trim().startsWith("#EXTM3U")) throw new FatalException("Ungültige HLS-Playlist");
        return parse(r[0], r[1]);
    }

    static Playlist parse(String base, String text) throws IOException, FatalException {
        Playlist p = new Playlist();
        String[] lines = text.split("\r?\n");
        if (text.contains("#EXT-X-STREAM-INF")) {
            parseMaster(p, base, lines);
        } else {
            p.media = parseMedia(base, lines, text.contains("#EXT-X-ENDLIST"));
        }
        return p;
    }

    private static void parseMaster(Playlist p, String base, String[] lines) throws IOException {
        List<String> audio = new ArrayList<>();
        for (String l : lines) if (l.startsWith("#EXT-X-MEDIA:") && attr(l, "TYPE").equals("AUDIO")) audio.add(l);
        String info = null;
        for (String l : lines) {
            l = l.trim();
            if (l.startsWith("#EXT-X-STREAM-INF:")) {
                info = l;
            } else if (info != null && !l.isEmpty() && !l.startsWith("#")) {
                Variant v = new Variant();
                v.url = Http.resolve(base, l);
                v.codecs = attr(info, "CODECS");
                v.resolution = attr(info, "RESOLUTION");
                int x = v.resolution.indexOf('x');
                if (x > 0) v.height = (int) num(v.resolution.substring(x + 1));
                v.bandwidth = num(attr(info, "AVERAGE-BANDWIDTH"));
                if (v.bandwidth == 0) v.bandwidth = num(attr(info, "BANDWIDTH"));
                String group = attr(info, "AUDIO"), best = null;
                for (String a : audio) {
                    if (!attr(a, "GROUP-ID").equals(group)) continue;
                    if (best == null || (attr(a, "DEFAULT").equals("YES") && !attr(best, "DEFAULT").equals("YES"))) best = a;
                }
                if (best != null && !attr(best, "URI").isEmpty()) v.audioUrl = Http.resolve(base, attr(best, "URI"));
                boolean audioOnly = v.height == 0 && !v.codecs.isEmpty() && !v.codecs.contains("avc")
                        && !v.isHevc() && !v.codecs.contains("av01");
                if (!audioOnly) p.variants.add(v);
                info = null;
            }
        }
        // Beste Auflösung zuerst, bei gleicher Auflösung H.264 vor H.265
        p.variants.sort((a, b) -> {
            if (a.height != b.height) return b.height - a.height;
            if (a.isHevc() != b.isHevc()) return a.isHevc() ? 1 : -1;
            return Long.compare(b.bandwidth, a.bandwidth);
        });
    }

    private static Media parseMedia(String base, String[] lines, boolean ended) throws IOException, FatalException {
        if (!ended) throw new FatalException("Live-Streams können nicht gespeichert werden");
        Media m = new Media();
        double dur = 0;
        long seq = 0, brLen = -1, brOff = -1, lastEnd = 0;
        String lastUrl = null, keyUrl = null;
        byte[] iv = null;
        for (String l : lines) {
            l = l.trim();
            if (l.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                seq = num(l.substring(22));
            } else if (l.startsWith("#EXTINF:")) {
                String d = l.substring(8).split(",")[0];
                try { dur = Double.parseDouble(d); } catch (NumberFormatException e) { dur = 0; }
            } else if (l.startsWith("#EXT-X-BYTERANGE:")) {
                String[] a = l.substring(17).split("@");
                brLen = num(a[0]);
                brOff = a.length > 1 ? num(a[1]) : -1;
            } else if (l.startsWith("#EXT-X-KEY:")) {
                String method = attr(l, "METHOD");
                if (method.equals("NONE")) { keyUrl = null; iv = null; }
                else if (method.equals("AES-128")) {
                    keyUrl = Http.resolve(base, attr(l, "URI"));
                    iv = hex(attr(l, "IV"));
                } else throw new FatalException("Kopiergeschützter Stream (" + method + ")");
            } else if (l.startsWith("#EXT-X-MAP:")) {
                Seg s = new Seg();
                s.url = Http.resolve(base, attr(l, "URI"));
                String br = attr(l, "BYTERANGE");
                if (!br.isEmpty()) {
                    String[] a = br.split("@");
                    s.len = num(a[0]);
                    s.off = a.length > 1 ? num(a[1]) : 0;
                    lastUrl = s.url;
                    lastEnd = s.off + s.len;
                }
                if (m.map != null && !(m.map.url.equals(s.url) && m.map.off == s.off)) {
                    throw new FatalException("HLS-Stream mit wechselnden Formaten wird nicht unterstützt");
                }
                m.map = s;
            } else if (!l.isEmpty() && !l.startsWith("#")) {
                Seg s = new Seg();
                s.url = Http.resolve(base, l);
                s.dur = dur;
                s.start = m.duration;
                s.seq = seq++;
                s.keyUrl = keyUrl;
                s.iv = iv;
                if (brLen >= 0) {
                    s.len = brLen;
                    s.off = brOff >= 0 ? brOff : (s.url.equals(lastUrl) ? lastEnd : 0);
                    lastUrl = s.url;
                    lastEnd = s.off + s.len;
                }
                m.duration += dur;
                m.segs.add(s);
                dur = 0;
                brLen = -1;
            }
        }
        if (m.segs.isEmpty()) throw new FatalException("HLS-Playlist enthält keine Segmente");
        return m;
    }

    private static byte[] hex(String s) {
        if (s.length() < 3) return null;
        s = s.substring(2);
        byte[] b = new byte[16];
        while (s.length() < 32) s = "0" + s;
        for (int i = 0; i < 16; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }
}
