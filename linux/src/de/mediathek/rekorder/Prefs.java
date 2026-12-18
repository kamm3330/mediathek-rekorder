package de.mediathek.rekorder;

import de.mediathek.rekorder.core.SftpConfig;
import de.mediathek.rekorder.core.Store;

import org.json.JSONArray;
import org.json.JSONException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;

/**
 * Einstellungen in ~/.config/mediathek-rekorder/app.properties. Passwörter liegen AES-verschlüsselt darin, der Schlüssel
 * in einer eigenen Datei, die nur der Benutzer lesen darf.
 */
final class Prefs {
    /** Beispielsuchen für den Verlauf. */
    private static final String[] DEFAULTS = {"Spielfilm-Highlights", "Spielfilm", "Fernsehfilm", "Krimi", "Tatort",
            "Komödie", "Western", "!ARTE.DE >80 Film", "!3Sat >80"};

    private static final Properties p = new Properties();
    private static File file;

    private Prefs() {}

    /** Home-Verzeichnis ($HOME, sonst aus der Benutzerdatenbank). */
    static String home() {
        String h = System.getenv("HOME");
        return h != null && !h.isEmpty() ? h : System.getProperty("user.home");
    }

    static File dir() {
        String x = System.getenv("XDG_CONFIG_HOME");
        File base = x != null && !x.isEmpty() ? new File(x) : new File(Prefs.home(), ".config");
        File d = new File(base, "mediathek-rekorder");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    static synchronized void load() {
        file = new File(dir(), "app.properties");
        if (!file.isFile()) return;
        try (InputStream in = new FileInputStream(file)) {
            p.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }

    private static synchronized void save() {
        File tmp = new File(file.getPath() + ".tmp");
        try (OutputStream o = new FileOutputStream(tmp)) {
            p.store(new java.io.OutputStreamWriter(o, StandardCharsets.UTF_8), "Mediathek Rekorder");
        } catch (Exception e) {
            return;
        }
        try {
            restrict(tmp);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            tmp.renameTo(file);
        }
    }

    private static void restrict(File f) {
        try { Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString("rw-------")); } catch (Exception ignored) { }
    }

    static synchronized String str(String k, String def) { return p.getProperty(k, def); }

    static synchronized int integer(String k, int def) {
        try { return Integer.parseInt(p.getProperty(k)); } catch (Exception e) { return def; }
    }

    static synchronized long lng(String k, long def) {
        try { return Long.parseLong(p.getProperty(k)); } catch (Exception e) { return def; }
    }

    static synchronized boolean bool(String k, boolean def) {
        String v = p.getProperty(k);
        return v == null ? def : Boolean.parseBoolean(v);
    }

    /** Mehrere Werte setzen: set("a", 1, "b", "x"); null = entfernen. */
    static synchronized void set(Object... kv) {
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i + 1] == null) p.remove(kv[i].toString());
            else p.setProperty(kv[i].toString(), kv[i + 1].toString());
        }
        save();
    }

    static synchronized void remove(String... keys) {
        for (String k : keys) p.remove(k);
        save();
    }

    // ------------------------------------------------------------------ Netzlaufwerk

    static SftpConfig config() {
        SftpConfig s = new SftpConfig();
        s.host = str("host", "192.168.0.100");
        s.port = integer("port", 22);
        s.user = str("user", "");
        s.dir = str("dir", "/mnt/hd/KINO/");
        s.hostKey = str("hostKey", "");
        s.pass = decrypt(str("pass", ""));
        return s;
    }

    static void save(SftpConfig s) {
        set("host", s.host, "port", s.port, "user", s.user, "dir", s.dir, "hostKey", s.hostKey, "pass", encrypt(s.pass));
    }

    /** Zweites Netzlaufwerk; host leer = nicht eingerichtet. */
    static SftpConfig config2() {
        SftpConfig s = new SftpConfig();
        s.host = str("d2_host", "");
        s.port = integer("d2_port", 22);
        s.user = str("d2_user", "");
        s.dir = str("d2_dir", "");
        s.hostKey = str("d2_hostKey", "");
        s.pass = decrypt(str("d2_pass", ""));
        return s;
    }

    static void save2(SftpConfig s) {
        set("d2_host", s.host, "d2_port", s.port, "d2_user", s.user, "d2_dir", s.dir, "d2_hostKey", s.hostKey, "d2_pass", encrypt(s.pass));
    }

    static void remove2() { remove("d2_host", "d2_port", "d2_user", "d2_dir", "d2_hostKey", "d2_pass"); }

    static boolean has2() { return config2().isComplete(); }

    /** Ordner bzw. Pfad für Anzeigen, z. B. „Filme“ aus /mnt/data/Filme. */
    static String name2(SftpConfig s) {
        String d = s.cleanDir();
        int i = d.lastIndexOf('/');
        String n = i >= 0 && i < d.length() - 1 ? d.substring(i + 1) : d;
        return n.isEmpty() || n.equals("/") ? s.host : n;
    }

    // ------------------------------------------------------------------ Player

    /** "mpv" (Vorgabe) oder "vlc". */
    static String player() { return str("player", "mpv"); }

    /** Hardware-Dekodierung im Player (mpv --hwdec). */
    static String hwdec() { return str("hwdec", arm() ? "no" : "auto-safe"); }

    /** ARM-Boxen (z. B. GT-King): Hardware-Decoder der Kernel-Treiber hängt sich teils auf, Software + schnelle Ausgabe läuft flüssig. */
    static boolean arm() {
        String a = System.getProperty("os.arch", "");
        return a.equals("aarch64") || a.startsWith("arm");
    }

    /** mpv-Profil „fast“ (schnellere Bildausgabe; auf schwachen Geräten flüssiger). */
    static boolean fastOutput() { return bool("mpvFast", arm()); }

    // ------------------------------------------------------------------ Speicherort

    /** Lokaler Aufnahme-Ordner: ~/Videos/Mediathek (bzw. der XDG-Videoordner). */
    static File localDir() {
        String custom = str("localDir", "");
        if (!custom.isEmpty()) return new File(custom);
        File home = new File(Prefs.home());
        File videos = new File(home, "Videos");
        File dirs = new File(home, ".config/user-dirs.dirs");
        if (dirs.isFile()) {
            try {
                for (String l : Files.readAllLines(dirs.toPath())) {
                    if (l.startsWith("XDG_VIDEOS_DIR=")) {
                        String v = l.substring(15).replace("\"", "").replace("$HOME", home.getPath());
                        if (!v.isEmpty() && !v.equals(home.getPath()) && !v.equals(home.getPath() + "/")) videos = new File(v);
                    }
                }
            } catch (Exception ignored) { }
        }
        return new File(videos, "Mediathek");
    }

    static boolean local() { return bool("local", false); }

    static void setLocal(boolean on) { set("local", on); }

    static boolean targetReady() { return local() || config().isComplete(); }

    /** Kennung des Ziels, für den Abgleich der Textdateien. */
    static String targetId() {
        if (local()) return "local";
        SftpConfig s = config();
        return "net:" + s.host + ":" + s.port + ":" + s.cleanDir();
    }

    static Store.Opener store(boolean local) {
        if (local) {
            File d = localDir();
            return () -> new Store.Local(d);
        }
        SftpConfig s = config();
        return () -> new Store.Net(s);
    }

    static Store.Opener store() { return store(local()); }

    static boolean hideAd() { return bool("hideAd", true); }

    // ------------------------------------------------------------------ Enigma2-Receiver (Knopf „E2“)

    /** {Adresse, Benutzer, Passwort, Stream-Port}. */
    static String[] e2() {
        return new String[]{str("e2Host", ""), str("e2User", "root"), decrypt(str("e2Pass", "")), String.valueOf(integer("e2Port", 8001))};
    }

    static void saveE2(String host, String user, String pass, int port) {
        set("e2Host", host, "e2User", user, "e2Pass", encrypt(pass), "e2Port", port);
        applyE2();
    }

    static void applyE2() {
        String[] e = e2();
        de.mediathek.rekorder.mdk.E2.configure(e[0], e[1], e[2], Integer.parseInt(e[3]));
    }

    // ------------------------------------------------------------------ Verschlüsselung

    private static byte[] key;

    private static synchronized byte[] key() throws Exception {
        if (key != null) return key;
        File f = new File(dir(), ".key");
        if (f.isFile() && f.length() == 32) {
            key = Files.readAllBytes(f.toPath());
            return key;
        }
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        Files.write(f.toPath(), k);
        restrict(f);
        key = k;
        return k;
    }

    private static String encrypt(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
            byte[] d = c.doFinal(s.getBytes(StandardCharsets.UTF_8));
            byte[] o = new byte[1 + iv.length + d.length];
            o[0] = (byte) iv.length;
            System.arraycopy(iv, 0, o, 1, iv.length);
            System.arraycopy(d, 0, o, 1 + iv.length, d.length);
            return Base64.getEncoder().encodeToString(o);
        } catch (Exception e) {
            throw new IllegalStateException("Passwort konnte nicht verschlüsselt werden", e);
        }
    }

    private static String decrypt(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            byte[] o = Base64.getDecoder().decode(s);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, o, 1, o[0]));
            return new String(c.doFinal(o, 1 + o[0], o.length - 1 - o[0]), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** Geheimnis für die Adressen des Wiedergabe-Servers. */
    static synchronized byte[] playSecret() {
        String s = str("playSecret", "");
        if (!s.isEmpty()) return Base64.getDecoder().decode(s);
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        set("playSecret", Base64.getEncoder().encodeToString(b));
        return b;
    }

    // ------------------------------------------------------------------ Suchverlauf

    static boolean hasHistory() { return str("history", "[]").length() > 2; }

    static void clearHistory() {
        remove("history");
        TxtSync.changed(TxtSync.HISTORY);
    }

    static List<String> ownHistory() {
        List<String> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(str("history", "[]"));
            for (int i = 0; i < a.length(); i++) r.add(a.getString(i));
        } catch (JSONException ignored) { }
        return r;
    }

    static void setHistory(List<String> h) {
        JSONArray a = new JSONArray();
        for (String q : h) if (!q.trim().isEmpty() && a.length() < 20) a.put(q.trim());
        set("history", a.toString());
    }

    static List<String> history() {
        List<String> r = ownHistory();
        for (String d : DEFAULTS) if (!r.contains(d)) r.add(d);
        return r;
    }

    static void addHistory(String q) {
        if (q.isEmpty()) return;
        List<String> own = ownHistory();
        if (!own.isEmpty() && own.get(0).equalsIgnoreCase(q)) return;
        JSONArray n = new JSONArray().put(q);
        for (String x : own) if (n.length() < 20 && !x.equalsIgnoreCase(q)) n.put(x);
        set("history", n.toString());
        TxtSync.changed(TxtSync.HISTORY);
    }
}
