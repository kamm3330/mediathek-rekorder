package de.mediathek.rekorder;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import de.mediathek.rekorder.core.SftpConfig;
import de.mediathek.rekorder.core.Store;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Einstellungen; das Passwort liegt mit dem Android-Keystore verschlüsselt. */
final class Prefs {
    private static final String ALIAS = "sftp";
    /** Beispielsuchen für den Verlauf. */
    private static final String[] DEFAULTS = {"Spielfilm-Highlights", "Spielfilm", "Fernsehfilm", "Krimi", "Tatort",
            "Komödie", "Western", "!ARTE.DE >80 Film", "!3Sat >80"};

    private Prefs() {}

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("app", Context.MODE_PRIVATE); }

    static SftpConfig config(Context c) {
        SharedPreferences p = sp(c);
        SftpConfig s = new SftpConfig();
        s.host = p.getString("host", "192.168.0.100");
        s.port = p.getInt("port", 22);
        s.user = p.getString("user", "");
        s.dir = p.getString("dir", "/mnt/hd/KINO/");
        s.hostKey = p.getString("hostKey", "");
        s.pass = decrypt(p.getString("pass", ""));
        return s;
    }

    static void save(Context c, SftpConfig s) {
        sp(c).edit().putString("host", s.host).putInt("port", s.port).putString("user", s.user)
                .putString("dir", s.dir).putString("hostKey", s.hostKey).putString("pass", encrypt(s.pass)).apply();
    }

    // ------------------------------------------------------------------ Netzlaufwerk 2 (nur Abspielen und Löschen)

    /** Zweites Netzlaufwerk; host leer = nicht eingerichtet. */
    static SftpConfig config2(Context c) { return drive(c, "d2_"); }

    static void save2(Context c, SftpConfig s) { saveDrive(c, "d2_", s); }

    static void remove2(Context c) { removeDrive(c, "d2_"); }

    static boolean has2(Context c) { return config2(c).isComplete(); }

    // ------------------------------------------------------------------ Bilder (Menü „Bilder“, Diashow bei Radio/Podcast)

    static SftpConfig configPics(Context c) { return drive(c, "d3_"); }

    static void savePics(Context c, SftpConfig s) { saveDrive(c, "d3_", s); }

    static void removePics(Context c) { removeDrive(c, "d3_"); }

    static boolean hasPics(Context c) { return configPics(c).isComplete(); }

    /** Diashow-Wechsel in Sekunden; 0 = keine Diashow bei Radio/Podcast. */
    static int slideSeconds(Context c) { return sp(c).getInt("slideSec", 10); }

    static void setSlideSeconds(Context c, int s) { sp(c).edit().putInt("slideSec", s).apply(); }

    private static SftpConfig drive(Context c, String k) {
        SharedPreferences p = sp(c);
        SftpConfig s = new SftpConfig();
        s.host = p.getString(k + "host", "");
        s.port = p.getInt(k + "port", 22);
        s.user = p.getString(k + "user", "");
        s.dir = p.getString(k + "dir", "");
        s.hostKey = p.getString(k + "hostKey", "");
        s.pass = decrypt(p.getString(k + "pass", ""));
        return s;
    }

    private static void saveDrive(Context c, String k, SftpConfig s) {
        sp(c).edit().putString(k + "host", s.host).putInt(k + "port", s.port).putString(k + "user", s.user)
                .putString(k + "dir", s.dir).putString(k + "hostKey", s.hostKey).putString(k + "pass", encrypt(s.pass)).apply();
    }

    private static void removeDrive(Context c, String k) {
        sp(c).edit().remove(k + "host").remove(k + "port").remove(k + "user").remove(k + "dir").remove(k + "hostKey")
                .remove(k + "pass").apply();
    }

    /** Ordner bzw. Pfad für Anzeigen, z. B. „Filme“ aus /mnt/data/Filme. */
    static String name2(SftpConfig s) {
        String d = s.cleanDir();
        int i = d.lastIndexOf('/');
        String n = i >= 0 && i < d.length() - 1 ? d.substring(i + 1) : d;
        return n.isEmpty() || n.equals("/") ? s.host : n;
    }

    // ------------------------------------------------------------------ Player

    /** Eigener Player (true, Vorgabe) oder VLC. */
    static boolean internalPlayer(Context c) { return sp(c).getBoolean("internalPlayer", true); }

    static void setInternalPlayer(Context c, boolean on) { sp(c).edit().putBoolean("internalPlayer", on).apply(); }

    /** Gemerkte Wiedergabe-Position in ms (0 = keine). */
    static long resume(Context c, String key) {
        if (key == null || key.isEmpty()) return 0;
        try {
            org.json.JSONObject o = new org.json.JSONObject(sp(c).getString("resume", "{}"));
            org.json.JSONArray e = o.optJSONArray(key);
            return e == null ? 0 : e.optLong(0);
        } catch (JSONException e) {
            return 0;
        }
    }

    /** Position merken (pos <= 0 = vergessen); höchstens 60 Filme, die ältesten fallen heraus. */
    static void setResume(Context c, String key, long pos) {
        if (key == null || key.isEmpty()) return;
        org.json.JSONObject o;
        try { o = new org.json.JSONObject(sp(c).getString("resume", "{}")); } catch (JSONException e) { o = new org.json.JSONObject(); }
        o.remove(key);
        try {
            if (pos > 0) o.put(key, new JSONArray().put(pos).put(System.currentTimeMillis()));
            while (o.length() > 60) {
                String oldest = null;
                long t = Long.MAX_VALUE;
                for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                    String k = it.next();
                    long w = o.getJSONArray(k).optLong(1);
                    if (w < t) { t = w; oldest = k; }
                }
                o.remove(oldest);
            }
        } catch (JSONException ignored) { }
        sp(c).edit().putString("resume", o.toString()).apply();
    }

    // ------------------------------------------------------------------ Speicherort

    /** Lokaler Aufnahme-Ordner im Download-Verzeichnis. */
    static File localDir() {
        return new File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                "Mediathek");
    }

    /** Neue Aufnahmen lokal statt auf dem Netzlaufwerk speichern? */
    static boolean local(Context c) { return sp(c).getBoolean("local", false); }

    static void setLocal(Context c, boolean on) { sp(c).edit().putBoolean("local", on).apply(); }

    /** Ist das aktuelle Ziel benutzbar (Netzlaufwerk eingerichtet oder lokal)? */
    static boolean targetReady(Context c) { return local(c) || config(c).isComplete(); }

    /** Kennung des Ziels, für den Abgleich der Textdateien. */
    static String targetId(Context c) {
        if (local(c)) return "local";
        SftpConfig s = config(c);
        return "net:" + s.host + ":" + s.port + ":" + s.cleanDir();
    }

    static Store.Opener store(Context c, boolean local) {
        if (local) return () -> new Store.Local(localDir());
        SftpConfig s = config(c);
        return () -> new Store.Net(s);
    }

    static Store.Opener store(Context c) { return store(c, local(c)); }

    static boolean hideAd(Context c) { return sp(c).getBoolean("hideAd", true); }

    // ------------------------------------------------------------------ Enigma2-Receiver (Knopf „E2“)

    /** {Adresse, Benutzer, Passwort, Stream-Port}. */
    static String[] e2(Context c) {
        SharedPreferences p = sp(c);
        return new String[]{p.getString("e2Host", ""), p.getString("e2User", "root"), decrypt(p.getString("e2Pass", "")),
                String.valueOf(p.getInt("e2Port", 8001))};
    }

    static void saveE2(Context c, String host, String user, String pass, int port) {
        sp(c).edit().putString("e2Host", host).putString("e2User", user).putString("e2Pass", encrypt(pass)).putInt("e2Port", port).apply();
        applyE2(c);
    }

    /** Gespeicherte Werte an die Enigma2-Schnittstelle geben. */
    static void applyE2(Context c) {
        String[] e = e2(c);
        de.mediathek.rekorder.mdk.E2.configure(e[0], e[1], e[2], Integer.parseInt(e[3]));
    }

    // ------------------------------------------------------------------ Darstellung (neues Design)

    /** Farbschema: Name einer Estuary-Farbdatei (Vorgabe „defaults“) oder „classic“. */
    static String scheme(Context c) {
        SharedPreferences p = sp(c);
        return p.getString("scheme", p.getBoolean("kodiTheme", true) ? "defaults" : "classic");
    }

    static void setScheme(Context c, String s) { sp(c).edit().putString("scheme", s).apply(); }

    /** Schriftgröße der ganzen App in Prozent (Vorgabe 90 = etwas kleiner als früher). */
    static int fontPercent(Context c) { return sp(c).getInt("fontPercent", 90); }

    static void setFontPercent(Context c, int p) { sp(c).edit().putInt("fontPercent", Math.max(60, Math.min(160, p))).apply(); }

    /** HBV: Vorschaubilder laden? */
    static boolean hbvImages(Context c) { return sp(c).getBoolean("hbvImages", true); }

    static void setHbvImages(Context c, boolean on) { sp(c).edit().putBoolean("hbvImages", on).apply(); }

    /** Schriftgröße (sp) des RSS-Lesebereichs, unabhängig von der allgemeinen Schriftgröße. */
    static int rssFont(Context c) { return sp(c).getInt("rssFont", 18); }

    static void setRssFont(Context c, int sp) { sp(c).edit().putInt("rssFont", Math.max(10, Math.min(40, sp))).apply(); }

    /** Sender-Filter der Mediathek-Suche ("" = alle). */
    static String channel(Context c) { return sp(c).getString("channel", ""); }

    // ------------------------------------------------------------------ Zuletzt gesehene Receiver-Sender

    /** {Name, Service-Referenz}, neueste zuerst. */
    static List<String[]> recentE2(Context c) {
        List<String[]> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("recentE2", "[]"));
            for (int i = 0; i < a.length(); i++) r.add(new String[]{a.getJSONArray(i).getString(0), a.getJSONArray(i).getString(1)});
        } catch (JSONException ignored) { }
        return r;
    }

    static void addRecentE2(Context c, String name, String ref) {
        JSONArray n = new JSONArray().put(new JSONArray().put(name).put(ref));
        for (String[] x : recentE2(c)) if (!x[1].equals(ref) && n.length() < 12) n.put(new JSONArray().put(x[0]).put(x[1]));
        sp(c).edit().putString("recentE2", n.toString()).apply();
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static String encrypt(String s) {
        if (s.isEmpty()) return "";
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] d = c.doFinal(s.getBytes(StandardCharsets.UTF_8)), iv = c.getIV();
            byte[] o = new byte[1 + iv.length + d.length];
            o[0] = (byte) iv.length;
            System.arraycopy(iv, 0, o, 1, iv.length);
            System.arraycopy(d, 0, o, 1 + iv.length, d.length);
            return Base64.encodeToString(o, Base64.NO_WRAP);
        } catch (Exception e) {
            throw new IllegalStateException("Passwort konnte nicht verschlüsselt werden", e);
        }
    }

    private static String decrypt(String s) {
        if (s.isEmpty()) return "";
        try {
            byte[] o = Base64.decode(s, Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, o, 1, o[0]));
            return new String(c.doFinal(o, 1 + o[0], o.length - 1 - o[0]), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** Geheimnis für die Adressen des Wiedergabe-Servers. */
    static synchronized byte[] playSecret(Context c) {
        String s = sp(c).getString("playSecret", "");
        if (!s.isEmpty()) return Base64.decode(s, Base64.NO_WRAP);
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        sp(c).edit().putString("playSecret", Base64.encodeToString(b, Base64.NO_WRAP)).apply();
        return b;
    }

    static boolean hasHistory(Context c) { return sp(c).getString("history", "[]").length() > 2; }

    /** Eigene Suchen vergessen; die Vorschläge bleiben. */
    static void clearHistory(Context c) {
        sp(c).edit().remove("history").apply();
        TxtSync.changed(c, TxtSync.HISTORY);
    }

    /** Nur die eigenen Suchen (ohne Vorschläge), neueste zuerst. */
    static List<String> ownHistory(Context c) {
        List<String> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) r.add(a.getString(i));
        } catch (JSONException ignored) { }
        return r;
    }

    /** Vom Abgleich mit der Textdatei. */
    static void setHistory(Context c, List<String> h) {
        JSONArray a = new JSONArray();
        for (String q : h) if (!q.trim().isEmpty() && a.length() < 20) a.put(q.trim());
        sp(c).edit().putString("history", a.toString()).apply();
    }

    static List<String> history(Context c) {
        List<String> r = ownHistory(c);
        for (String d : DEFAULTS) if (!r.contains(d)) r.add(d);
        return r;
    }

    static void addHistory(Context c, String q) {
        if (q.isEmpty()) return;
        List<String> own = ownHistory(c);
        if (!own.isEmpty() && own.get(0).equalsIgnoreCase(q)) return; // unverändert
        JSONArray n = new JSONArray().put(q);
        try {
            JSONArray a = new JSONArray(sp(c).getString("history", "[]"));
            for (int i = 0; i < a.length() && n.length() < 20; i++) if (!a.getString(i).equalsIgnoreCase(q)) n.put(a.getString(i));
        } catch (JSONException ignored) { }
        sp(c).edit().putString("history", n.toString()).apply();
        TxtSync.changed(c, TxtSync.HISTORY);
    }
}
