package linux;

import java.io.InputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
/** Media-Playliste eines HLS-Streams: Ist er live, wie lang ist das Fenster zum Zurückspulen? */
final class LiveHls {
    final List<Double> seg = new ArrayList<>();
    boolean live, event;
    double window, target = 6;
    final long at = System.nanoTime();

    /** Verkleinerte Hauptliste: nur die beste Bildqualität mit ihren Tonspuren (mpv würde sonst alle Qualitäten öffnen). */
    String master;
    /** Untertitel, die ffmpeg in HLS nicht liest: {Sprache, Name, Adresse der Liste}. */
    final List<String[]> subs = new ArrayList<>();

    /** Liegt der ganze Film in einer einzigen MP4-Datei (arte), deren Adresse: ffmpeg spult in solchen HLS-Listen falsch. */
    String single;
    /** Dazu die Tonspuren: {Sprache, Name, Adresse}; die beste zuerst. */
    final List<String[]> audio = new ArrayList<>();

    private static String single(String t, URL base) throws Exception {
        Matcher m = Pattern.compile("#EXT-X-MAP:.*URI=\"([^\"]+)\"").matcher(t);
        if (!t.contains("#EXT-X-ENDLIST") || !t.contains("#EXT-X-BYTERANGE") || t.contains("#EXT-X-KEY") || !m.find()) return null;
        String f = m.group(1);
        for (String x : t.split("\n")) if (!x.trim().isEmpty() && !x.startsWith("#") && !x.trim().equals(f)) return null;
        return new URL(base, f).toString();
    }

    private static final Pattern ATTR = Pattern.compile("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)");
    private static Map<String, String> attrs(String line) {
        Map<String, String> m = new HashMap<>();
        Matcher x = ATTR.matcher(line.substring(line.indexOf(':') + 1));
        while (x.find()) m.put(x.group(1), x.group(2).replace("\"", ""));
        return m;
    }

    static LiveHls load(String url, String ua) throws Exception {
        URL[] real = {new URL(url)};
        String t = get(real, ua);
        if (!t.contains("#EXT-X-STREAM-INF")) return parse(t);
        String[] l = t.split("\n");
        String inf = null, uri = null;
        double best = -1;
        for (int i = 0; i < l.length; i++) {
            if (!l[i].startsWith("#EXT-X-STREAM-INF")) continue;
            int k = i + 1;
            while (k < l.length && (l[k].trim().isEmpty() || l[k].startsWith("#"))) k++;
            if (k == l.length) break;
            Map<String, String> a = attrs(l[i]);
            String c = a.getOrDefault("CODECS", "");
            int h = 0;
            Matcher r = Pattern.compile("\\d+x(\\d+)").matcher(a.getOrDefault("RESOLUTION", ""));
            if (r.matches()) h = Integer.parseInt(r.group(1));
            // Höchstens 1080 Zeilen; bei gleicher Größe H.264 vor HEVC (leichter für kleine Rechner)
            double v = (h > 1088 ? 0 : h) * 1e10 + (c.contains("hvc1") || c.contains("hev1") || c.contains("av01") || c.contains("dvh") ? 0 : 5e9) + Math.min(4e9, Double.parseDouble("0" + a.getOrDefault("BANDWIDTH", "0")));
            if (v > best) { best = v; inf = l[i]; uri = l[k].trim(); }
        }
        if (inf == null) return parse(t);
        Map<String, String> a = attrs(inf);
        StringBuilder m = new StringBuilder("#EXTM3U\n");
        List<String[]> subs = new ArrayList<>(), snd = new ArrayList<>();
        for (String x : l) {
            if (!x.startsWith("#EXT-X-MEDIA:")) continue;
            Map<String, String> e = attrs(x);
            String u = e.get("URI"), g = e.get("GROUP-ID");
            if ("AUDIO".equals(e.get("TYPE")) && g != null && g.equals(a.get("AUDIO"))) m.append(u == null ? x : x.replace("\"" + u + "\"", "\"" + new URL(real[0], u) + "\"")).append('\n');
            if ("AUDIO".equals(e.get("TYPE")) && u != null && g != null && g.equals(a.get("AUDIO"))) {
                String n = e.getOrDefault("NAME", ""), lang = e.getOrDefault("LANGUAGE", "");
                int p = (lang.startsWith("de") || lang.equals("ger") ? 4 : 0) + ("YES".equals(e.get("DEFAULT")) ? 2 : 0) - (e.getOrDefault("CHARACTERISTICS", "").contains("describes-video") || n.toLowerCase(Locale.ROOT).matches(".*(audiodesk|audio-desk|hörfassung).*") ? 8 : 0);
                snd.add(new String[]{lang, n, new URL(real[0], u).toString(), "" + p});
            }
            if ("SUBTITLES".equals(e.get("TYPE")) && u != null && (a.get("SUBTITLES") == null || a.get("SUBTITLES").equals(g))) subs.add(new String[]{e.get("LANGUAGE"), e.getOrDefault("NAME", ""), new URL(real[0], u).toString()});
        }
        URL media = new URL(real[0], uri);
        m.append(inf.replaceAll(",(SUBTITLES|CLOSED-CAPTIONS|VIDEO)=(\"[^\"]*\"|[^,]*)", "")).append('\n').append(media).append('\n');
        URL[] at = {media};
        String pl = get(at, ua);
        LiveHls r = parse(pl);
        r.single = single(pl, at[0]);
        if (r.single != null) {
            snd.sort((x, y) -> Integer.parseInt(y[3]) - Integer.parseInt(x[3]));
            for (String[] x : snd) {
                URL[] w = {new URL(x[2])};
                String f = null;
                try { f = single(get(w, ua), w[0]); } catch (java.io.IOException ignored) { }
                if (f == null) { r.single = null; break; }
                r.audio.add(new String[]{x[0], x[1], f});
            }
        }
        r.master = m.toString();
        r.subs.addAll(subs);
        return r;
    }

    /** Untertitel eines Films als eine Datei zusammensetzen. */
    static String vtt(String list, String ua) throws Exception {
        URL[] real = {new URL(list)};
        String t = get(real, ua);
        List<String> f = new ArrayList<>();
        for (String x : t.split("\n")) if (!x.trim().isEmpty() && !x.startsWith("#")) f.add(x.trim());
        if (!t.contains("#EXT-X-ENDLIST") || f.isEmpty() || f.size() > 400) return null;
        StringBuilder o = new StringBuilder("WEBVTT\n\n");
        Set<String> seen = new HashSet<>();
        for (String x : f) for (String b : get(new URL[]{new URL(real[0], x)}, ua).split("\n[ \t]*\n+")) {
            b = b.trim();
            if ((b.contains("-->") || b.startsWith("STYLE")) && !b.startsWith("WEBVTT") && seen.add(b)) o.append(b).append("\n\n");
        }
        return seen.isEmpty() ? null : o.toString();
    }
    private static LiveHls parse(String t) {
        LiveHls h = new LiveHls();
        h.live = t.contains("#EXTINF") && !t.contains("#EXT-X-ENDLIST");
        h.event = t.contains("#EXT-X-PLAYLIST-TYPE:EVENT");
        Matcher m = Pattern.compile("#EXTINF:\\s*([0-9.]+)").matcher(t);
        while (m.find()) { double d = Double.parseDouble(m.group(1)); h.seg.add(d); h.window += d; }
        m = Pattern.compile("#EXT-X-TARGETDURATION:(\\d+)").matcher(t);
        if (m.find()) h.target = Double.parseDouble(m.group(1));
        return h;
    }
    private static String get(URL[] u, String ua) throws Exception {
        for (int i = 0; i < 6; i++) {
            HttpURLConnection c = (HttpURLConnection) u[0].openConnection();
            c.setConnectTimeout(10000); c.setReadTimeout(15000); c.setInstanceFollowRedirects(false);
            if (ua != null) c.setRequestProperty("User-Agent", ua);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) { u[0] = new URL(u[0], c.getHeaderField("Location")); c.disconnect(); continue; }
            if (code >= 400) throw new java.io.IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) { return new String(in.readNBytes(8 << 20), StandardCharsets.UTF_8).replace("\r", ""); }
        }
        throw new java.io.IOException("Zu viele Weiterleitungen");
    }
    /** Segment, in dem die Stelle (Sekunden ab Fensteranfang) liegt; out[0] = dessen Anfang. */
    int index(double pos, double[] out) {
        double x = 0;
        for (int i = 0; i < seg.size(); i++) { if (x + seg.get(i) > pos || i == seg.size() - 1) { out[0] = x; return i; } x += seg.get(i); }
        return 0;
    }
}
