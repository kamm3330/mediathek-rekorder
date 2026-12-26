package de.mediathek.rekorder.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Kleine HTTP-Hilfe (folgt Weiterleitungen auch zwischen http und https). */
public final class Http {
    private static final int TIMEOUT = 30000;
    /** Obergrenze für Daten, die komplett im RAM gehalten werden (ein HLS-Segment). */
    private static final int MAX_RAM = 64 * 1024 * 1024;

    private Http() {}

    /** Öffnet die Verbindung. from&lt;0: ohne Range; to&lt;0: bis Dateiende. */
    public static HttpURLConnection open(String method, String url, long from, long to) throws IOException, FatalException {
        return open(method, url, from, to, TIMEOUT);
    }

    /** timeout: Wartezeit in ms für Verbindung und Antwort. */
    public static HttpURLConnection open(String method, String url, long from, long to, int timeout)
            throws IOException, FatalException {
        String u = url;
        for (int i = 0; i < 8; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(timeout);
            c.setReadTimeout(timeout);
            c.setUseCaches(false);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", "MediathekRekorder/1.0 (Android TV)");
            c.setRequestProperty("Accept-Encoding", "identity");
            if (from >= 0) {
                c.setRequestProperty("Range", "bytes=" + from + "-" + (to >= 0 ? String.valueOf(to) : ""));
            }
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("Weiterleitung ohne Ziel");
                u = resolve(u, loc);
                continue;
            }
            if (code == 200 || code == 206) return c;
            c.disconnect();
            if (code == 403 || code == 404 || code == 410 || code == 451) {
                throw new FatalException("Stream ist nicht (mehr) abrufbar (HTTP " + code + ")");
            }
            throw new IOException("Server antwortet mit HTTP " + code);
        }
        throw new IOException("Zu viele Weiterleitungen");
    }

    public static String resolve(String base, String ref) throws IOException {
        return new URL(new URL(base), ref).toString();
    }

    /** Endgültige Adresse und Inhalt einer Textdatei (Playlist). */
    public static String[] getText(String url) throws IOException, FatalException {
        HttpURLConnection c = open("GET", url, -1, -1);
        try (InputStream in = c.getInputStream()) {
            String text = new String(readAll(in, 16 * 1024 * 1024), StandardCharsets.UTF_8);
            return new String[]{c.getURL().toString(), text};
        } finally {
            c.disconnect();
        }
    }

    /** Lädt einen (Teil-)Bereich komplett in den RAM. len&lt;0: ganze Datei. */
    public static byte[] getBytes(String url, long off, long len) throws IOException, FatalException {
        HttpURLConnection c = len >= 0 ? open("GET", url, off, off + len - 1) : open("GET", url, -1, -1);
        try (InputStream in = c.getInputStream()) {
            if (len >= 0 && c.getResponseCode() != 206) throw new IOException("Server unterstützt keine Teilbereiche");
            byte[] b = readAll(in, MAX_RAM);
            if (len >= 0 && b.length != len) throw new IOException("Segment unvollständig");
            long cl = c.getContentLengthLong();
            if (cl >= 0 && cl != b.length) throw new IOException("Segment unvollständig");
            return b;
        } finally {
            c.disconnect();
        }
    }

    /** Dateigröße per HEAD oder -1. */
    public static long size(String url) throws IOException, FatalException {
        HttpURLConnection c = open("HEAD", url, -1, -1);
        long l = c.getContentLengthLong();
        c.disconnect();
        return l;
    }

    public static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(256 * 1024);
        byte[] b = new byte[32768];
        int n;
        while ((n = in.read(b)) > 0) {
            if (o.size() + n > max) throw new IOException("Antwort zu groß");
            o.write(b, 0, n);
        }
        return o.toByteArray();
    }
}
