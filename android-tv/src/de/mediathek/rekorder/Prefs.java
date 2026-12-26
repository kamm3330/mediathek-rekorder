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

    // ------------------------------------------------------------------ Playlist-Ordner (Menü „Playlist“)

    static SftpConfig configLists(Context c) { return drive(c, "d4_"); }

    static void saveLists(Context c, SftpConfig s) { saveDrive(c, "d4_", s); }

    static void removeLists(Context c) { removeDrive(c, "d4_"); }

    static boolean hasLists(Context c) { return configLists(c).isComplete(); }

    static boolean listShuffle(Context c) { return sp(c).getBoolean("listShuffle", false); }

    static void setListShuffle(Context c, boolean on) { sp(c).edit().putBoolean("listShuffle", on).apply(); }

    /** 0 = aus, 1 = ganze Playlist, 2 = dieser Titel. */
    static int listRepeat(Context c) { return sp(c).getInt("listRepeat", 0); }

    static void setListRepeat(Context c, int r) { sp(c).edit().putInt("listRepeat", r).apply(); }

    /** Diashow-Wechsel in Sekunden; 0 = keine Diashow bei Radio/Podcast. */
    static int slideSeconds(Context c) { return sp(c).getInt("slideSec", 10); }

    /** Radio: Sender-Logo statt Diashow zeigen. */
    static boolean radioLogo(Context c) { return sp(c).getBoolean("radioLogo", false); }

    static void setRadioLogo(Context c, boolean on) { sp(c).edit().putBoolean("radioLogo", on).apply(); }

    static void setSlideSeconds(Context c, int s) { sp(c).edit().putInt("slideSec", s).apply(); }

    // ------------------------------------------------------------------ Dokumente (Menü „PDF“): zwei Ordner

    /** n = 1 oder 2. */
    static SftpConfig configDocs(Context c, int n) { return drive(c, n == 2 ? "d6_" : "d5_"); }

    static void saveDocs(Context c, int n, SftpConfig s) { saveDrive(c, n == 2 ? "d6_" : "d5_", s); }

    static void removeDocs(Context c, int n) { removeDrive(c, n == 2 ? "d6_" : "d5_"); }

    static boolean hasDocs(Context c, int n) { return configDocs(c, n).isComplete(); }

    // ------------------------------------------------------------------ Wetter (Menü „Wetter“): vier Bild-Adressen

    static final String[] WEATHER_DEFAULTS = {
            "https://www.dwd.de/DWD/wetter/wv_allg/deutschland/bilder/vhs_hes_morgenfrueh.jpg",
            "https://www.dwd.de/DWD/wetter/wv_allg/deutschland/bilder/vhs_hes_uebermorgenfrueh.jpg",
            "https://www.dwd.de/DWD/wetter/wv_allg/deutschland/bilder/vhs_hes_uebermorgenspaet.jpg",
            "https://www.wettergefahren.de/DWD/wetter/radar/Radarfilm_WEB_DL.gif"};

    static String[] weather(Context c) {
        String[] r = new String[4];
        for (int i = 0; i < 4; i++) r[i] = sp(c).getString("weather" + i, WEATHER_DEFAULTS[i]).trim();
        return r;
    }

    static void setWeather(Context c, String[] urls) {
        SharedPreferences.Editor e = sp(c).edit();
        for (int i = 0; i < 4; i++) e.putString("weather" + i, urls[i] == null ? "" : urls[i].trim());
        e.apply();
    }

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

    /** Ordner „config“ im Aufnahme-Ordner: Merkliste.txt, Radio.txt, RSS.txt, exportierte Einstellungen … */
    static Store.Opener configStore(Context c) {
        Store.Opener o = store(c);
        return () -> new Store.Config(o.open());
    }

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

    /** Instapaper: persönlicher Zugangsschlüssel (verschlüsselt gespeichert). */
    static String instapaper(Context c) { return decrypt(sp(c).getString("instapaper", "")); }

    static void saveInstapaper(Context c, String token) { sp(c).edit().putString("instapaper", encrypt(token)).apply(); }

    /** YouTube-API-Schlüssel (verschlüsselt gespeichert). */
    static String youtube(Context c) { return decrypt(sp(c).getString("youtubeKey", "")); }

    static void saveYoutube(Context c, String key) { sp(c).edit().putString("youtubeKey", encrypt(key)).apply(); }

    /** YouTube mit Untertiteln? Vorgabe: ohne. */
    static boolean captions(Context c) { return sp(c).getBoolean("ytCaptions", false); }

    /** Weitere Zugangsschlüssel, verschlüsselt: „tmdbKey“ (KINO), „thunderforestKey“ (MAPS). */
    static String key(Context c, String name) { return decrypt(sp(c).getString(name, "")); }

    static void saveKey(Context c, String name, String key) { sp(c).edit().putString(name, encrypt(key)).apply(); }

    // ------------------------------------------------------------------ E-Mail

    static de.mediathek.rekorder.core.MailBox.Config mail(Context c) {
        SharedPreferences p = sp(c);
        de.mediathek.rekorder.core.MailBox.Config m = new de.mediathek.rekorder.core.MailBox.Config();
        m.user = p.getString("mailUser", "");
        m.host = p.getString("mailHost", "");
        m.port = p.getInt("mailPort", 993);
        m.startTls = p.getBoolean("mailStartTls", false);
        m.pass = decrypt(p.getString("mailPass", ""));
        return m;
    }

    static void saveMail(Context c, de.mediathek.rekorder.core.MailBox.Config m) {
        sp(c).edit().putString("mailUser", m.user).putString("mailHost", m.host).putInt("mailPort", m.port)
                .putBoolean("mailStartTls", m.startTls).putString("mailPass", encrypt(m.pass)).apply();
    }

    /** Postfach samt PIN vergessen. */
    static void removeMail(Context c) {
        sp(c).edit().remove("mailUser").remove("mailHost").remove("mailPort").remove("mailStartTls").remove("mailPass")
                .remove("mailPin").remove("mailPinBad").remove("mailPinWait").apply();
    }

    static boolean hasPin(Context c) { return !sp(c).getString("mailPin", "").isEmpty(); }

    /** Die PIN wird nur als gesalzener Prüfwert gespeichert, zusätzlich mit dem Geräteschlüssel verschlüsselt. */
    static void savePin(Context c, String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String s = Base64.encodeToString(salt, Base64.NO_WRAP);
        sp(c).edit().putString("mailPin", encrypt(s + ":" + pinHash(pin, salt))).remove("mailPinBad").remove("mailPinWait").apply();
    }

    private static String pinHash(String pin, byte[] salt) {
        try {
            return Base64.encodeToString(javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 20000, 256)).getEncoded(), Base64.NO_WRAP);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sekunden, bis nach zu vielen falschen PINs wieder eine Eingabe möglich ist (0 = sofort). */
    static long pinWait(Context c) {
        long w = sp(c).getLong("mailPinWait", 0) - System.currentTimeMillis();
        return w <= 0 ? 0 : Math.min(w / 1000 + 1, 3600);
    }

    /** PIN prüfen; ab der 5. falschen Eingabe in Folge Wartezeit (1, 2, 4 … höchstens 60 Minuten). */
    static boolean checkPin(Context c, String pin) {
        if (pinWait(c) > 0) return false;
        String[] p = decrypt(sp(c).getString("mailPin", "")).split(":");
        boolean ok = p.length == 2 && java.security.MessageDigest.isEqual(pinHash(pin, Base64.decode(p[0], Base64.NO_WRAP))
                .getBytes(StandardCharsets.UTF_8), p[1].getBytes(StandardCharsets.UTF_8));
        if (ok) {
            sp(c).edit().remove("mailPinBad").remove("mailPinWait").apply();
        } else {
            int bad = sp(c).getInt("mailPinBad", 0) + 1;
            SharedPreferences.Editor e = sp(c).edit().putInt("mailPinBad", bad);
            if (bad >= 5) e.putLong("mailPinWait", System.currentTimeMillis() + Math.min(60, 1L << Math.min(6, bad - 5)) * 60_000);
            e.apply();
        }
        return ok;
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

    /** Wie {@link #scheme}, beim eigenen Schema mit den Farben (ändert sich also mit ihnen). */
    static String schemeKey(Context c) {
        String s = scheme(c);
        return s.equals(Ui.OWN) ? s + ":" + sp(c).getString("ownColors", "") : s;
    }

    /** Farben des eigenen Schemas in der Reihenfolge von Ui.OWN_NAMES; null = noch keine gewählt. */
    static int[] ownColors(Context c) {
        try {
            String[] p = sp(c).getString("ownColors", "").split(",");
            int[] r = new int[Ui.OWN_NAMES.length];
            for (int i = 0; i < r.length; i++) r[i] = 0xFF000000 | Integer.parseInt(p[i], 16);
            return r;
        } catch (RuntimeException e) { return new int[]{0xFF12283E, 0xFF1A3249, 0xFF2B4A66, 0xFF12B2E7, 0xFFFFFFFF, 0xFFA9BCCD}; }
    }

    static boolean hasOwnColors(Context c) { return !sp(c).getString("ownColors", "").isEmpty(); }

    static void setOwnColors(Context c, int[] v) {
        StringBuilder b = new StringBuilder();
        for (int x : v) b.append(b.length() == 0 ? "" : ",").append(String.format("%06X", x & 0xFFFFFF));
        sp(c).edit().putString("ownColors", b.toString()).putString("scheme", Ui.OWN).apply();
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

    static String encrypt(String s) {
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

    static String decrypt(String s) {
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
        java.util.Set<String> hidden = sp(c).getStringSet("historyHidden", java.util.Collections.emptySet());
        for (String d : DEFAULTS) if (!r.contains(d) && !hidden.contains(d)) r.add(d);
        return r;
    }

    /** Einen Eintrag löschen: eigene Suche vergessen, Vorschlag künftig ausblenden. */
    static void removeHistory(Context c, String q) {
        List<String> own = ownHistory(c);
        boolean mine = own.removeIf(x -> x.equalsIgnoreCase(q));
        java.util.Set<String> hidden = new java.util.HashSet<>(sp(c).getStringSet("historyHidden", java.util.Collections.emptySet()));
        for (String d : DEFAULTS) if (d.equalsIgnoreCase(q)) hidden.add(d);
        sp(c).edit().putStringSet("historyHidden", hidden).apply();
        if (!mine) return;
        setHistory(c, own);
        TxtSync.changed(c, TxtSync.HISTORY);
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
