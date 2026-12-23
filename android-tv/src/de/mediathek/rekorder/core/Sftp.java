package de.mediathek.rekorder.core;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpATTRS;
import com.jcraft.jsch.SftpException;
import com.jcraft.jsch.UIKeyboardInteractive;
import com.jcraft.jsch.UserInfo;

import java.io.Closeable;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** SFTP-Verbindung (dasselbe Protokoll, das auch SSHFS benutzt). */
public final class Sftp implements Closeable {
    private static final int TIMEOUT = 20000;

    public static class HostKeyChanged extends FatalException {
        public final String fingerprint;
        HostKeyChanged(String fp) {
            super("Der Server-Schlüssel hat sich geändert! Bitte in den Einstellungen TEST ausführen.");
            fingerprint = fp;
        }
    }

    public static class DirMissing extends FatalException {
        DirMissing(String d) { super("Zielordner existiert nicht: " + d); }
    }

    public final Session session;
    public final ChannelSftp ch;
    public final String fingerprint;

    private Sftp(Session s, ChannelSftp c, String fp) { session = s; ch = c; fingerprint = fp; }

    /** JSch behandelt * ? \ in Pfaden als Platzhalter. */
    public static String esc(String p) {
        return p.replace("\\", "\\\\").replace("*", "\\*").replace("?", "\\?");
    }

    public static Sftp open(SftpConfig cfg) throws Exception {
        Keys keys = new Keys(cfg.hostKey);
        JSch jsch = new JSch();
        jsch.setHostKeyRepository(keys);
        Session s = jsch.getSession(cfg.user, cfg.host, cfg.port);
        s.setPassword(cfg.pass);
        s.setUserInfo(new Info(cfg.pass));
        s.setConfig("StrictHostKeyChecking", "yes");
        s.setConfig("PreferredAuthentications", "password,keyboard-interactive");
        s.setConfig("MaxAuthTries", "2");
        s.setConfig("compression.s2c", "none");
        s.setConfig("compression.c2s", "none");
        // Nur Verfahren, die jedes Android ab Version 8 selbst mitbringt
        s.setConfig("kex", "ecdh-sha2-nistp256,ecdh-sha2-nistp384,ecdh-sha2-nistp521,"
                + "diffie-hellman-group16-sha512,diffie-hellman-group14-sha256");
        s.setConfig("server_host_key", "ecdsa-sha2-nistp256,ecdsa-sha2-nistp384,ecdsa-sha2-nistp521,"
                + "rsa-sha2-512,rsa-sha2-256");
        s.setServerAliveInterval(15000);
        s.setServerAliveCountMax(3);
        ChannelSftp c = null;
        try {
            s.connect(TIMEOUT);
            c = (ChannelSftp) s.openChannel("sftp");
            c.connect(TIMEOUT);
            return new Sftp(s, c, keys.seen);
        } catch (JSchException e) {
            s.disconnect();
            if (keys.changed) throw new HostKeyChanged(keys.seen);
            throw e;
        } catch (Exception e) {
            s.disconnect();
            throw e;
        }
    }

    @Override public void close() {
        try { ch.disconnect(); } catch (Exception ignored) { }
        try { session.disconnect(); } catch (Exception ignored) { }
    }

    /** Dateigröße oder -1, wenn nicht vorhanden. */
    public long size(String path) throws SftpException {
        try {
            return ch.stat(esc(path)).getSize();
        } catch (SftpException e) {
            if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return -1;
            throw e;
        }
    }

    /** Änderungszeit in Sekunden oder -1, wenn nicht vorhanden. */
    public long mtime(String path) throws SftpException {
        try {
            return ch.stat(esc(path)).getMTime() & 0xFFFFFFFFL;
        } catch (SftpException e) {
            if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return -1;
            throw e;
        }
    }

    public boolean isDir(String path) throws SftpException {
        try {
            return ch.stat(esc(path)).isDir();
        } catch (SftpException e) {
            if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return false;
            throw e;
        }
    }

    /** Freier Platz in Bytes oder -1, falls der Server das nicht verrät. */
    public long free(String dir) {
        try {
            return ch.statVFS(esc(dir)).getAvailForNonRoot() * 1024L;
        } catch (Exception e) {
            return -1;
        }
    }

    public void mkdirs(String dir) throws SftpException {
        StringBuilder p = new StringBuilder(dir.startsWith("/") ? "/" : "");
        for (String part : dir.split("/")) {
            if (part.isEmpty()) continue;
            if (p.length() > 0 && p.charAt(p.length() - 1) != '/') p.append('/');
            p.append(part);
            if (!isDir(p.toString())) ch.mkdir(esc(p.toString()));
        }
    }

    public void rename(String from, String to) throws SftpException { ch.rename(esc(from), esc(to)); }

    public void delete(String path) throws SftpException {
        try {
            ch.rm(esc(path));
        } catch (SftpException e) {
            if (e.id != ChannelSftp.SSH_FX_NO_SUCH_FILE) throw e;
        }
    }

    /** Schreibstrom ab Position pos (0 = Datei neu anlegen). */
    public OutputStream write(String path, long pos) throws SftpException {
        if (pos <= 0) return ch.put(esc(path), (com.jcraft.jsch.SftpProgressMonitor) null, ChannelSftp.OVERWRITE);
        long have = size(path);
        // JSch addiert die vorhandene Größe selbst -> Differenz angeben
        return ch.put(esc(path), null, ChannelSftp.RESUME, pos - Math.max(0, have));
    }

    /** Unterordner, sortiert. */
    public List<String> dirs(String path) throws SftpException {
        List<String> r = new ArrayList<>();
        for (ChannelSftp.LsEntry e : ch.ls(esc(path))) {
            String n = e.getFilename();
            if (n.startsWith(".")) continue;
            SftpATTRS a = e.getAttrs();
            if (a.isDir() || (a.isLink() && safeIsDir(path, n))) r.add(n);
        }
        r.sort(String.CASE_INSENSITIVE_ORDER);
        return r;
    }

    /** Eine Videodatei im Ordner. */
    public static class Video {
        public String name;
        public long size, mtime; // mtime in Sekunden
        /** Liegt im lokalen Download-Ordner statt auf dem Netzlaufwerk. */
        public boolean local;
        /** Unterordner (nur Netzlaufwerk 2). */
        public boolean dir;
    }

    /** Endungen, die auf Netzlaufwerk 2 als Film gelten. */
    private static final String[] MEDIA = {".mp4", ".m4v", ".mkv", ".ts", ".m2ts", ".mts", ".avi", ".mov", ".webm",
            ".mpg", ".mpeg", ".vob", ".wmv", ".flv", ".3gp"};

    public static boolean isMedia(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        for (String e : MEDIA) if (l.endsWith(e)) return true;
        return false;
    }

    /** Unterordner (A–Z) und Filme (neueste zuerst) eines Ordners, ohne versteckte Einträge. */
    public List<Video> media(String path) throws SftpException {
        List<Video> dirs = new ArrayList<>(), files = new ArrayList<>();
        for (ChannelSftp.LsEntry e : ch.ls(esc(path))) {
            String n = e.getFilename();
            if (n.startsWith(".")) continue;
            SftpATTRS a = e.getAttrs();
            boolean d = a.isDir() || (a.isLink() && safeIsDir(path, n));
            if (!d && !isMedia(n)) continue;
            Video v = new Video();
            v.name = n;
            v.dir = d;
            v.size = d ? 0 : a.getSize();
            v.mtime = a.getMTime() & 0xFFFFFFFFL;
            (d ? dirs : files).add(v);
        }
        dirs.sort((x, y) -> String.CASE_INSENSITIVE_ORDER.compare(x.name, y.name));
        files.sort((x, y) -> Long.compare(y.mtime, x.mtime));
        dirs.addAll(files);
        return dirs;
    }

    /** Alle .mp4- und .ts-Dateien des Ordners, neueste zuerst (laufende .part-Dateien nicht). */
    public List<Video> videos(String path) throws SftpException {
        List<Video> r = new ArrayList<>();
        for (ChannelSftp.LsEntry e : ch.ls(esc(path))) {
            String n = e.getFilename(), l = n.toLowerCase(java.util.Locale.ROOT);
            SftpATTRS a = e.getAttrs();
            if (n.startsWith(".") || a.isDir() || !(l.endsWith(".mp4") || l.endsWith(".ts") || l.endsWith(".mp3"))) continue;
            Video v = new Video();
            v.name = n;
            v.size = a.getSize();
            v.mtime = a.getMTime() & 0xFFFFFFFFL;
            r.add(v);
        }
        r.sort((x, y) -> Long.compare(y.mtime, x.mtime));
        return r;
    }

    boolean isDirSafe(String path) {
        try { return isDir(path); } catch (SftpException e) { return false; }
    }

    private boolean safeIsDir(String path, String n) {
        try { return isDir(path.endsWith("/") ? path + n : path + "/" + n); } catch (SftpException e) { return false; }
    }

    // ------------------------------------------------------------------ Verbindungstest

    public interface Log { void line(boolean ok, String text); }

    /** Test ohne Schreiben (Netzlaufwerk 2): Erreichbarkeit, Anmeldung, Ordner, Inhalt. Gibt den Fingerabdruck zurück. */
    public static String testRead(SftpConfig cfg, Log log) throws Exception { return testRead(cfg, false, log); }

    /** lists: statt der Filme die Playlisten zählen. */
    public static String testRead(SftpConfig cfg, boolean lists, Log log) throws Exception {
        long t0 = System.nanoTime();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(cfg.host, cfg.port), 8000);
        }
        log.line(true, "Server erreichbar (" + (System.nanoTime() - t0) / 1000000 + " ms)");
        try (Sftp f = open(cfg)) {
            log.line(true, "Anmeldung als „" + cfg.user + "“ erfolgreich");
            log.line(true, "Server-Schlüssel " + f.fingerprint.substring(0, Math.min(23, f.fingerprint.length())) + "…");
            String dir = cfg.cleanDir();
            if (!f.isDir(dir)) throw new FatalException("Ordner gibt es nicht: " + dir);
            if (lists) {
                Playlist.Listing l = Playlist.list(f, dir);
                log.line(true, "Ordner lesbar: " + l.lists.size() + " Playlisten, " + l.media.size() + " Musik-/Videodateien, "
                        + l.dirs.size() + " Unterordner");
            } else {
                List<Video> all = f.media(dir);
                int d = 0;
                for (Video v : all) if (v.dir) d++;
                log.line(true, "Ordner lesbar: " + (all.size() - d) + " Filme, " + d + " Unterordner");
            }
            long free = f.free(dir);
            if (free >= 0) log.line(true, "Freier Speicher: " + Fmt.bytes(free));
            return f.fingerprint;
        }
    }

    /** Kompletter Test der Konfiguration. Gibt den Fingerabdruck des Servers zurück. */
    public static String test(SftpConfig cfg, boolean createDir, Log log) throws Exception {
        long t0 = System.nanoTime();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(cfg.host, cfg.port), 8000);
        }
        log.line(true, "Server erreichbar (" + (System.nanoTime() - t0) / 1000000 + " ms)");
        try (Sftp f = open(cfg)) {
            log.line(true, "Anmeldung als „" + cfg.user + "“ erfolgreich");
            log.line(true, "Server-Schlüssel " + f.fingerprint.substring(0, Math.min(23, f.fingerprint.length())) + "…");
            String dir = cfg.cleanDir();
            if (!f.isDir(dir)) {
                if (f.size(dir) >= 0) throw new FatalException("„" + dir + "“ ist kein Ordner");
                if (!createDir) throw new DirMissing(dir);
                f.mkdirs(dir);
                log.line(true, "Zielordner angelegt: " + dir);
            } else {
                log.line(true, "Zielordner vorhanden: " + dir);
            }
            String a = cfg.path(".mediathek-test-" + System.currentTimeMillis() + ".part");
            String b = a.substring(0, a.length() - 5) + ".tmp";
            byte[] data = new byte[4 * 1024 * 1024];
            new Random().nextBytes(data);
            boolean okA = false, okB = false;
            try {
                long t = System.nanoTime();
                OutputStream o = f.write(a, 0);
                okA = true;
                o.write(data);
                o.close();
                double sec = (System.nanoTime() - t) / 1e9;
                log.line(true, String.format(Locale.GERMAN, "Schreiben: 4 MB mit %.0f MBit/s", 4 * 8.388608 / sec));
                byte[] back;
                try (InputStream in = f.ch.get(esc(a))) { back = Http.readAll(in, data.length + 1); }
                if (!Arrays.equals(data, back)) throw new FatalException("Zurückgelesene Daten stimmen nicht überein");
                log.line(true, "Zurücklesen: Daten stimmen überein");
                o = f.write(a, 1000);
                o.write(data, 1000, 5000);
                o.close();
                if (f.size(a) != data.length) throw new FatalException("Fortsetzen einer Datei funktioniert nicht");
                log.line(true, "Fortsetzen nach Abbruch möglich");
                f.rename(a, b);
                okA = false;
                okB = true;
                f.delete(b);
                okB = false;
                log.line(true, "Umbenennen und Löschen funktioniert");
            } finally {
                try { if (okA) f.delete(a); if (okB) f.delete(b); } catch (Exception ignored) { }
            }
            long free = f.free(dir);
            if (free >= 0) log.line(free > 2000000000L, "Freier Speicher: " + Fmt.bytes(free));
            return f.fingerprint;
        }
    }

    /** Verständliche deutsche Fehlermeldung. */
    public static String explain(Throwable e) {
        if (e instanceof FatalException) return e.getMessage();
        Throwable c = e;
        for (Throwable x = e; x != null; x = x.getCause()) {
            c = x;
            if (x instanceof UnknownHostException) return "Servername nicht gefunden – Adresse prüfen";
            if (x instanceof NoRouteToHostException) return "Server nicht erreichbar – ist er eingeschaltet und im selben Netz?";
            if (x instanceof SocketTimeoutException) return "Zeitüberschreitung – Server antwortet nicht";
            if (x instanceof ConnectException) return "Verbindung abgelehnt – Adresse/Port prüfen, läuft dort SSH?";
        }
        if (e instanceof SftpException) {
            int id = ((SftpException) e).id;
            if (id == ChannelSftp.SSH_FX_PERMISSION_DENIED) return "Keine Schreibrechte im Zielordner";
            if (id == ChannelSftp.SSH_FX_NO_SUCH_FILE) return "Datei oder Ordner nicht gefunden";
            if (id == ChannelSftp.SSH_FX_FAILURE) return "Server meldet Schreibfehler (Platte voll oder schreibgeschützt?)";
        }
        String m = String.valueOf(e.getMessage());
        String l = m.toLowerCase(Locale.ROOT);
        if (l.contains("auth fail") || l.contains("auth cancel") || l.contains("too many authentication"))
            return "Anmeldung abgelehnt – Benutzername oder Passwort falsch";
        if (l.contains("algorithm negotiation")) return "Server und App haben kein gemeinsames Verschlüsselungsverfahren";
        if (l.contains("timeout")) return "Zeitüberschreitung – Server antwortet nicht";
        if (l.contains("session is down") || l.contains("is not opened") || l.contains("pipe closed") || l.contains("broken pipe"))
            return "SFTP-Verbindung unterbrochen";
        String cm = c.getMessage();
        return cm == null || cm.isEmpty() ? c.getClass().getSimpleName() : cm;
    }

    /** Fehler, bei denen Wiederholen nichts bringt. */
    public static boolean isFatal(Throwable e) {
        if (e instanceof FatalException) return true;
        if (e instanceof SftpException) return ((SftpException) e).id == ChannelSftp.SSH_FX_PERMISSION_DENIED;
        return e instanceof JSchException && explain(e).startsWith("Anmeldung abgelehnt");
    }

    private static class Info implements UserInfo, UIKeyboardInteractive {
        private final String pass;
        Info(String p) { pass = p; }
        @Override public String getPassphrase() { return null; }
        @Override public String getPassword() { return pass; }
        @Override public boolean promptPassword(String m) { return true; }
        @Override public boolean promptPassphrase(String m) { return false; }
        @Override public boolean promptYesNo(String m) { return false; }
        @Override public void showMessage(String m) { }
        @Override public String[] promptKeyboardInteractive(String d, String n, String i, String[] prompt, boolean[] echo) {
            String[] r = new String[prompt.length];
            Arrays.fill(r, pass);
            return r;
        }
    }

    /** Beim ersten Kontakt wird der Schlüssel übernommen, danach muss er gleich bleiben. */
    private static class Keys implements HostKeyRepository {
        private final String expected;
        String seen = "";
        boolean changed;
        Keys(String e) { expected = e == null ? "" : e; }
        @Override public int check(String host, byte[] key) {
            try {
                seen = "SHA256:" + Base64.getEncoder().withoutPadding()
                        .encodeToString(MessageDigest.getInstance("SHA-256").digest(key));
            } catch (Exception e) {
                return NOT_INCLUDED;
            }
            changed = !expected.isEmpty() && !expected.equals(seen);
            return changed ? CHANGED : OK;
        }
        @Override public void add(HostKey k, UserInfo u) { }
        @Override public void remove(String h, String t) { }
        @Override public void remove(String h, String t, byte[] k) { }
        @Override public String getKnownHostsRepositoryID() { return "app"; }
        @Override public HostKey[] getHostKey() { return new HostKey[0]; }
        @Override public HostKey[] getHostKey(String h, String t) { return new HostKey[0]; }
    }
}
