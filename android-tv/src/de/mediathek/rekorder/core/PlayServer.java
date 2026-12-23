package de.mediathek.rekorder.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Kleiner HTTP-Server nur für dieses Gerät (127.0.0.1): reicht eine Datei vom SFTP-Server
 * an einen Player weiter, mit Spulen (Range) und ohne Zwischenspeicherung.
 * So braucht der Player die SFTP-Zugangsdaten nicht.
 */
public class PlayServer {
    private static class Entry { SftpConfig cfg; java.io.File file; String path, mime; long size; }

    /** Möglichst immer derselbe Port, damit VLC einen Film wiedererkennt (Fortsetzen an der letzten Stelle). */
    private static final int PORT = 47821;

    private final ServerSocket server;
    private final byte[] secret;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final AtomicInteger active = new AtomicInteger();
    private volatile long lastUse = System.currentTimeMillis();

    public PlayServer(byte[] secret) throws IOException {
        this.secret = secret;
        InetAddress lo = InetAddress.getByName("127.0.0.1");
        ServerSocket s;
        try {
            s = new ServerSocket(PORT, 20, lo);
        } catch (BindException e) {
            s = new ServerSocket(0, 20, lo);
        }
        server = s;
        Thread t = new Thread(this::accept, "player-server");
        t.setDaemon(true);
        t.start();
    }

    /** Datei freigeben; prüft vorher, ob sie vorhanden ist. Rückgabe: Adresse für den Player. */
    public String add(SftpConfig cfg, String name) throws Exception {
        Entry e = new Entry();
        e.cfg = cfg;
        e.path = cfg.path(name);
        e.mime = mime(name);
        e.size = statSize(cfg, e.path);
        if (e.size < 0) throw new FatalException("Die Datei liegt nicht mehr auf dem Netzlaufwerk:\n" + e.path);
        return publish(e, cfg.host + ":" + cfg.port + e.path, name);
    }

    /** Lokale Datei freigeben. */
    public String addLocal(java.io.File f) throws Exception {
        if (!f.isFile()) throw new FatalException("Die Datei gibt es nicht mehr:\n" + f.getAbsolutePath());
        Entry e = new Entry();
        e.file = f;
        e.path = f.getAbsolutePath();
        e.mime = mime(f.getName());
        e.size = f.length();
        return publish(e, "local:" + e.path, f.getName());
    }

    static String mime(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        if (l.endsWith(".ts") || l.endsWith(".m2ts") || l.endsWith(".mts")) return "video/mp2t";
        if (l.endsWith(".mkv")) return "video/x-matroska";
        if (l.endsWith(".webm")) return "video/webm";
        if (l.endsWith(".avi")) return "video/x-msvideo";
        if (l.endsWith(".mov")) return "video/quicktime";
        if (l.endsWith(".mpg") || l.endsWith(".mpeg") || l.endsWith(".vob")) return "video/mpeg";
        if (l.endsWith(".wmv")) return "video/x-ms-wmv";
        if (l.endsWith(".flv")) return "video/x-flv";
        if (l.endsWith(".3gp")) return "video/3gpp";
        if (l.endsWith(".mp3") || l.endsWith(".mp2")) return "audio/mpeg";
        if (l.endsWith(".m4a") || l.endsWith(".m4b")) return "audio/mp4";
        if (l.endsWith(".aac")) return "audio/aac";
        if (l.endsWith(".flac")) return "audio/flac";
        if (l.endsWith(".ogg") || l.endsWith(".oga") || l.endsWith(".opus")) return "audio/ogg";
        if (l.endsWith(".wav")) return "audio/wav";
        if (l.endsWith(".ac3")) return "audio/ac3";
        if (l.endsWith(".amr")) return "audio/amr";
        if (l.endsWith(".mka")) return "audio/x-matroska";
        return "video/mp4";
    }

    // ------------------------------------------------------------------ SSH-Verbindungen

    /** Eine SSH-Verbindung je Server bleibt offen; jede Anfrage (jedes Spulen) bekommt nur einen neuen SFTP-Kanal. */
    private final Map<String, Sftp> sessions = new ConcurrentHashMap<>();

    private static String key(SftpConfig c) { return c.user + "@" + c.host + ":" + c.port; }

    private synchronized Sftp session(SftpConfig cfg) throws Exception {
        String k = key(cfg);
        Sftp s = sessions.get(k);
        if (s != null && s.session.isConnected()) return s;
        if (s != null) s.close();
        s = Sftp.open(cfg);
        sessions.put(k, s);
        return s;
    }

    private synchronized void drop(SftpConfig cfg, Sftp s) {
        s.close();
        sessions.remove(key(cfg), s);
    }

    private long statSize(SftpConfig cfg, String path) throws Exception {
        for (int attempt = 0; ; attempt++) {
            Sftp s = session(cfg);
            try {
                synchronized (s) { return s.size(path); }
            } catch (Exception x) {
                drop(cfg, s);
                if (attempt > 0) throw x;
            }
        }
    }

    /** Lesestrom ab Position; schließt beim Schließen den Kanal. */
    private InputStream openNet(Entry e, long from) throws Exception {
        for (int attempt = 0; ; attempt++) {
            Sftp s = session(e.cfg);
            com.jcraft.jsch.ChannelSftp ch;
            try {
                ch = (com.jcraft.jsch.ChannelSftp) s.session.openChannel("sftp");
                ch.connect(15000);
            } catch (Exception x) {
                drop(e.cfg, s); // Verbindung war tot (z. B. nach langer Pause) -> einmal neu aufbauen
                if (attempt > 0) throw x;
                continue;
            }
            try {
                InputStream in = ch.get(Sftp.esc(e.path), null, from);
                return new java.io.FilterInputStream(in) {
                    @Override public void close() throws IOException {
                        try { super.close(); } finally { ch.disconnect(); }
                    }
                };
            } catch (Exception x) {
                ch.disconnect();
                throw x;
            }
        }
    }

    private String publish(Entry e, String id, String name) throws Exception {
        // Nicht erratbar, aber für dieselbe Datei immer gleich
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        byte[] r = mac.doFinal(id.getBytes(StandardCharsets.UTF_8));
        StringBuilder token = new StringBuilder();
        for (int i = 0; i < 16; i++) token.append(String.format("%02x", r[i]));
        entries.put(token.toString(), e);
        touch();
        return "http://127.0.0.1:" + server.getLocalPort() + "/" + token + "/"
                + URLEncoder.encode(name, "UTF-8").replace("+", "%20");
    }

    /** Zeit in ms, seit der letzte Player die Verbindung geschlossen hat; 0 = wird gerade benutzt. */
    public long idleMillis() { return active.get() > 0 ? 0 : System.currentTimeMillis() - lastUse; }

    public void touch() { lastUse = System.currentTimeMillis(); }

    public void close() {
        try { server.close(); } catch (IOException ignored) { }
        synchronized (this) {
            for (Sftp s : sessions.values()) s.close();
            sessions.clear();
        }
    }

    private void accept() {
        while (!server.isClosed()) {
            try {
                Socket s = server.accept();
                Thread t = new Thread(() -> serve(s), "player");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (server.isClosed()) return;
            }
        }
    }

    private void serve(Socket s) {
        active.incrementAndGet();
        try (Socket c = s) {
            c.setSoTimeout(15000);
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.ISO_8859_1));
            String req = in.readLine(), range = null, l;
            if (req == null) return;
            while ((l = in.readLine()) != null && !l.isEmpty()) {
                if (l.toLowerCase(Locale.ROOT).startsWith("range:")) range = l.substring(6).trim();
            }
            OutputStream out = c.getOutputStream();
            String[] p = req.split(" ");
            String[] u = p.length > 1 ? p[1].split("/") : new String[0];
            Entry e = u.length > 1 ? entries.get(u[1]) : null;
            boolean head = p[0].equals("HEAD");
            if (e == null || !(head || p[0].equals("GET"))) {
                header(out, "404 Not Found", "Content-Length: 0\r\n");
                return;
            }
            long from = 0, to = e.size - 1;
            if (range != null && range.startsWith("bytes=")) {
                try {
                    String[] a = range.substring(6).split(",")[0].split("-", -1);
                    if (a[0].isEmpty()) from = Math.max(0, e.size - Long.parseLong(a[1].trim()));
                    else {
                        from = Long.parseLong(a[0].trim());
                        if (!a[1].trim().isEmpty()) to = Math.min(to, Long.parseLong(a[1].trim()));
                    }
                } catch (RuntimeException x) { range = null; from = 0; to = e.size - 1; }
                if (from > to) {
                    header(out, "416 Range Not Satisfiable", "Content-Range: bytes */" + e.size + "\r\nContent-Length: 0\r\n");
                    return;
                }
            } else range = null;
            String h = "Content-Type: " + e.mime + "\r\nAccept-Ranges: bytes\r\nContent-Length: " + (to - from + 1) + "\r\n"
                    + (range != null ? "Content-Range: bytes " + from + "-" + to + "/" + e.size + "\r\n" : "");
            if (head) {
                header(out, "200 OK", h);
                return;
            }
            InputStream open;
            try {
                open = e.file != null ? new Store.Local(e.file.getParentFile()).read(e.file.getName(), from) : openNet(e, from);
            } catch (Exception x) {
                header(out, "503 Service Unavailable", "Content-Length: 0\r\n");
                return;
            }
            try (InputStream f = open) {
                header(out, range != null ? "206 Partial Content" : "200 OK", h);
                byte[] buf = new byte[64 * 1024];
                long left = to - from + 1;
                int n;
                while (left > 0 && (n = f.read(buf, 0, (int) Math.min(buf.length, left))) > 0) {
                    out.write(buf, 0, n);
                    left -= n;
                }
                out.flush();
            }
        } catch (Exception ignored) {
            // Player hat gespult oder wurde beendet
        } finally {
            lastUse = System.currentTimeMillis();
            active.decrementAndGet();
        }
    }

    private static void header(OutputStream o, String status, String h) throws IOException {
        o.write(("HTTP/1.1 " + status + "\r\n" + h + "Connection: close\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        o.flush();
    }
}
