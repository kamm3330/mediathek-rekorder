package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Secret;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.Store;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Alles speichern und laden (Datei Einstellungen_….json im Ordner config): Einstellungen, Passwörter, API-Schlüssel, E-Mail-PIN,
 * Notizen, Spielstände, Verlauf, Abspielstellen und alle Dateien aus dem Ordner config. Der ganze Inhalt ist mit einem eigenen Passwort verschlüsselt, denn der
 * Geräteschlüssel gilt nur auf diesem Gerät. Dateien bis Version 3.7 (nur Passwörter verschlüsselt) lassen sich weiter laden.
 */
final class Backup {
    private Backup() {}

    static final String PREFIX = "Einstellungen_", SUFFIX = ".json";
    /** Verschlüsselt gespeicherte Werte. */
    private static final List<String> SECRET = Arrays.asList("pass", "d2_pass", "d3_pass", "d4_pass", "d5_pass", "d6_pass", "e2Pass", "instapaper", "youtubeKey", "mailPass", "tmdbKey", "thunderforestKey", "haosToken", "mailPin");
    /** Gehört nur zu diesem Gerät bzw. ist ein laufender Vorgang und keine Einstellung. */
    private static final Set<String> SKIP = new HashSet<>(Arrays.asList("playSecret", "askedNotify", "sleepOn", "sleepAt", "sleepEnd", "mailPinBad", "mailPinWait"));
    /** Gleicht TxtSync mit den Textdateien ab: nur laden, wenn auf dem Gerät noch nichts steht. */
    private static final Set<String> SYNCED = new HashSet<>(Arrays.asList("merkliste", "history"));
    /** Zugang: Server, Benutzer, Passwort. Ein altes Passwort darf nicht an einen anderen Server gehen. */
    private static final String[][] LOGIN = {{"host", "user", "pass"}, {"d2_host", "d2_user", "d2_pass"}, {"d3_host", "d3_user", "d3_pass"}, {"d4_host", "d4_user", "d4_pass"},
            {"d5_host", "d5_user", "d5_pass"}, {"d6_host", "d6_user", "d6_pass"}, {"e2Host", "e2User", "e2Pass"}, {"mailHost", "mailUser", "mailPass"}, {"haosUrl", "haosUrl", "haosToken"}};

    private static boolean skip(String k) { return SKIP.contains(k) || k.startsWith("mtime.") || k.startsWith("dirty."); }

    // ------------------------------------------------------------------ Inhalt

    private static JSONObject prefs(SharedPreferences sp, JSONObject secrets) throws JSONException {
        JSONObject p = new JSONObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (v == null) continue;
            if (secrets != null && skip(k)) continue;
            if (secrets != null && SECRET.contains(k)) {
                String x = Prefs.decrypt((String) v);
                if (!x.isEmpty()) secrets.put(k, x);
            } else if (v instanceof Set) {
                p.put(k, new JSONArray().put("set").put(new JSONArray((Set<?>) v)));
            } else {
                p.put(k, new JSONArray().put(v instanceof String ? "s" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : "b").put(v));
            }
        }
        return p;
    }

    /** Dateien im privaten Speicher, die der Nutzer selbst angelegt hat: Notizen und geprüfte HBV/EPG-Adressen. */
    private static List<File> files(Context c) {
        List<File> l = new ArrayList<>();
        File[] n = NoteStore.dir(c).listFiles((d, name) -> name.matches(NoteStore.NAME));
        if (n != null) l.addAll(Arrays.asList(n));
        File u = new File(c.getFilesDir(), URLS);
        if (u.isFile()) l.add(u);
        return l;
    }

    private static final String URLS = "mdk-urls.txt", NOTES = "notes/";

    static String write(Context c, String pass) throws Exception {
        NoteStore.migrate(c);
        JSONObject s = new JSONObject(), all = new JSONObject().put("einstellungen", prefs(Prefs.sp(c), s)).put("passwoerter", s)
                .put("spiele", prefs(c.getSharedPreferences("games", Context.MODE_PRIVATE), null));
        JSONObject f = new JSONObject(), t = new JSONObject();
        for (File x : files(c)) try (InputStream in = new java.io.FileInputStream(x)) {
            String k = x.getName().equals(URLS) ? URLS : NOTES + x.getName();
            t.put(k, x.lastModified());
            f.put(k, new String(Http.readAll(in, 8 * 1024 * 1024), StandardCharsets.UTF_8));
        }
        JSONObject pics = new JSONObject();
        File[] l = NoteStore.dir(c).listFiles((d, name) -> name.matches(NoteStore.PIC_NAME));
        if (l != null) for (File x : l) try (InputStream in = new java.io.FileInputStream(x)) { pics.put(x.getName(), b64(Http.readAll(in, 16 * 1024 * 1024))); }
        all.put("dateien", f).put("zeiten", t).put("bilder", pics).put("config", lists(c));
        return new JSONObject().put("app", "Mediathek-Rekorder").put("format", 3).put("geraet", Build.MODEL)
                .put("erstellt", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date())).put("daten", Secret.lock(all.toString(), pass)).toString(2);
    }

    private static String b64(byte[] b) { return java.util.Base64.getEncoder().encodeToString(b); }

    /** Alle Dateien aus dem Ordner config (Radio.txt, RSS.txt, Podcasts.opml, web.txt, Kalender …), ohne ältere Sicherungen. */
    private static JSONObject lists(Context c) throws Exception {
        TxtSync.flush(c); // Merkliste und Suchverlauf auf den neuesten Stand
        JSONObject r = new JSONObject();
        try (Store s = Prefs.configStore(c).open()) {
            for (String n : s.names("")) {
                if (n.startsWith(".") || n.endsWith(OLD) || n.startsWith(PREFIX) && n.endsWith(SUFFIX)) continue;
                try (InputStream in = s.read(n, 0)) { r.put(n, b64(Http.readAll(in, 32 * 1024 * 1024))); }
            }
        }
        return r;
    }

    private static final String OLD = ".alt";

    /** Dateien in den Ordner config zurückspielen; steht dort schon eine andere Fassung, bleibt sie als „Name.alt“ erhalten. Rückgabe: Anzahl. */
    private static int restoreLists(Context c, JSONObject l) throws Exception {
        int count = 0;
        try (Store s = Prefs.configStore(c).open()) {
            for (Iterator<String> it = l.keys(); it.hasNext(); ) {
                String n = it.next();
                if (n.isEmpty() || n.startsWith(".") || n.matches("(?s).*[/\\\\\\x00-\\x1f].*")) continue; // nur Dateien direkt in config
                byte[] neu = java.util.Base64.getDecoder().decode(l.getString(n));
                if (s.size(n) >= 0) {
                    if (n.equals("Merkliste.txt") || n.equals("Suchverlauf.txt")) continue; // gehören allen Geräten; der jetzige Stand gilt
                    byte[] da;
                    try (InputStream in = s.read(n, 0)) { da = Http.readAll(in, 32 * 1024 * 1024); }
                    if (Arrays.equals(da, neu)) continue;
                    try (OutputStream o = s.write(n + OLD, 0)) { o.write(da); }
                }
                try (OutputStream o = s.write(n, 0)) { o.write(neu); }
                if (s.size(n) != neu.length) throw new java.io.IOException(n + " wurde nicht vollständig geschrieben");
                count++;
            }
        }
        return count;
    }

    static JSONObject parse(String text) throws Exception {
        JSONObject o;
        try { o = new JSONObject(text); } catch (JSONException e) { throw new java.io.IOException("Das ist keine Einstellungen-Datei"); }
        if (!o.optString("app").equals("Mediathek-Rekorder") || o.optJSONObject("einstellungen") == null && !o.has("daten")) throw new java.io.IOException("Das ist keine Einstellungen-Datei dieser App");
        if (o.optInt("format") > 3) throw new java.io.IOException("Die Datei stammt aus einer neueren App-Version");
        return o;
    }

    /** Rückgabe: Hinweis, falls etwas nicht zurückgespielt werden konnte, sonst null. pass null = Passwörter nicht übernehmen (nur bei Dateien bis Version 3.7). */
    static String apply(Context c, JSONObject file, String pass) throws Exception {
        JSONObject o = file, s;
        if (file.has("daten")) {
            o = new JSONObject(Secret.open(file.getString("daten"), pass));
            s = o.getJSONObject("passwoerter");
        } else {
            s = pass == null ? new JSONObject() : new JSONObject(Secret.open(file.getString("passwoerter"), pass));
        }
        SharedPreferences sp = Prefs.sp(c);
        String[] before = new String[LOGIN.length];
        for (int i = 0; i < LOGIN.length; i++) before[i] = login(sp, LOGIN[i]);
        SharedPreferences.Editor e = sp.edit();
        JSONObject p = o.getJSONObject("einstellungen");
        for (Iterator<String> it = p.keys(); it.hasNext(); ) {
            String k = it.next();
            if (skip(k) || SECRET.contains(k) || SYNCED.contains(k) && sp.getString(k, "[]").length() > 2) continue;
            // Lokal speichern braucht bis Android 10 eine Erlaubnis, die auf diesem Gerät fehlen kann
            if (k.equals("local") && Build.VERSION.SDK_INT < 30 && c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) continue;
            put(e, k, p.getJSONArray(k));
        }
        for (Iterator<String> it = s.keys(); it.hasNext(); ) {
            String k = it.next();
            if (SECRET.contains(k)) e.putString(k, Prefs.encrypt(s.getString(k)));
        }
        if (!e.commit()) throw new java.io.IOException("Einstellungen konnten nicht gespeichert werden");
        e = sp.edit();
        for (int i = 0; i < LOGIN.length; i++) if (!s.has(LOGIN[i][2]) && !login(sp, LOGIN[i]).equals(before[i])) e.remove(LOGIN[i][2]);
        e.commit();
        JSONObject g = o.optJSONObject("spiele"), f = o.optJSONObject("dateien"), t = o.optJSONObject("zeiten");
        if (g != null) {
            SharedPreferences.Editor ge = c.getSharedPreferences("games", Context.MODE_PRIVATE).edit();
            for (Iterator<String> it = g.keys(); it.hasNext(); ) { String k = it.next(); put(ge, k, g.getJSONArray(k)); }
            ge.commit();
        }
        if (f != null) for (Iterator<String> it = f.keys(); it.hasNext(); ) {
            String k = it.next();
            // Nur bekannte Namen, damit eine Datei nichts an andere Stellen schreiben kann
            File to = k.equals(URLS) ? new File(c.getFilesDir(), URLS) : k.startsWith(NOTES) && k.substring(NOTES.length()).matches(NoteStore.NAME) ? new File(NoteStore.dir(c), k.substring(NOTES.length())) : null;
            if (to == null) continue;
            android.util.AtomicFile a = new android.util.AtomicFile(to);
            java.io.FileOutputStream out = a.startWrite();
            try { out.write(f.getString(k).getBytes(StandardCharsets.UTF_8)); a.finishWrite(out); } catch (java.io.IOException x) { a.failWrite(out); throw x; }
            if (t != null && t.optLong(k) > 0) //noinspection ResultOfMethodCallIgnored
                to.setLastModified(t.optLong(k)); // Datum der Notiz behalten
        }
        JSONObject pics = o.optJSONObject("bilder"), cfg = o.optJSONObject("config");
        if (pics != null) for (Iterator<String> it = pics.keys(); it.hasNext(); ) {
            String k = it.next();
            if (!k.matches(NoteStore.PIC_NAME)) continue;
            try (OutputStream out = new java.io.FileOutputStream(new File(NoteStore.dir(c), k))) { out.write(java.util.Base64.getDecoder().decode(pics.getString(k))); }
        }
        Prefs.applyE2(c);
        if (cfg == null || cfg.length() == 0) return null;
        try { restoreLists(c, cfg); } catch (Exception x) {
            return "Einstellungen und Notizen sind geladen. Die Listen (Radio, RSS, Podcasts, WEB, Kalender …) ließen sich aber nicht in den Ordner config schreiben:\n\n" + Sftp.explain(x)
                    + "\n\nBitte Speicherort prüfen und die Datei noch einmal laden.";
        }
        return null;
    }

    private static void put(SharedPreferences.Editor e, String k, JSONArray v) throws JSONException {
        switch (v.getString(0)) {
            case "s": e.putString(k, v.getString(1)); break;
            case "i": e.putInt(k, v.getInt(1)); break;
            case "l": e.putLong(k, v.getLong(1)); break;
            case "f": e.putFloat(k, (float) v.getDouble(1)); break;
            case "b": e.putBoolean(k, v.getBoolean(1)); break;
            case "set": {
                Set<String> set = new HashSet<>();
                for (int i = 0; i < v.getJSONArray(1).length(); i++) set.add(v.getJSONArray(1).getString(i));
                e.putStringSet(k, set);
                break;
            }
            default: break;
        }
    }

    private static String login(SharedPreferences sp, String[] l) { return sp.getString(l[0], "") + "\n" + sp.getString(l[1], ""); }

    // ------------------------------------------------------------------ Bedienung

    /** Größte Sicherungsdatei, die sich auch auf Geräten mit wenig Speicher wieder laden lässt. */
    private static final int MAX = 40 << 20;

    private interface Work { String run() throws Exception; }

    /** Im Hintergrund ausführen, danach Meldung bzw. Fehler. */
    private static void work(Activity a, String title, Work w, Runnable then) {
        AlertDialog wait = new AlertDialog.Builder(a).setTitle(title).setMessage("Bitte warten …").setCancelable(false).create();
        wait.show();
        new Thread(() -> {
            String m = null, err = null;
            try { m = w.run(); } catch (Exception e) { err = Sftp.explain(e); } catch (OutOfMemoryError e) { err = "Zu wenig Speicher auf diesem Gerät."; }
            final String msg = m, error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                wait.dismiss();
                if (error != null) Ui.message(a, "Nicht möglich", error);
                else if (msg != null) Ui.message(a, title, msg);
                if (error == null && then != null) then.run();
            });
        }, "einstellungen").start();
    }

    private static boolean ready(Activity a) {
        if (Prefs.targetReady(a)) return true;
        Ui.message(a, "Netzlaufwerk fehlt", "Die Datei liegt im Ordner config auf dem Netzlaufwerk. Bitte zuerst Server, Benutzer, Passwort und Zielordner eintragen und speichern.");
        return false;
    }

    static void export(Activity a) {
        if (!ready(a)) return;
        password(a, "Passwort für die Datei festlegen", "Mindestens 8 Zeichen. In die eine Datei kommt alles: Einstellungen, Passwörter, API-Schlüssel, E-Mail-PIN, Notizen mit Bildern, Spielstände, "
                + "Verlauf, Abspielstellen und alle Listen (Radio, RSS, Podcasts, WEB, Kalender, Favoriten). Die Datei ist damit verschlüsselt; ohne das Passwort lässt sie sich nicht mehr laden.", 8,
                p -> password(a, "Passwort wiederholen", "Zur Sicherheit noch einmal dasselbe Passwort eingeben.", 1, q -> {
                    if (p.equals(q)) save(a, p);
                    else Ui.message(a, "Nicht gespeichert", "Die beiden Passwörter sind verschieden.");
                }));
    }

    private static void save(Activity a, String pass) {
        String name = PREFIX + Build.MODEL.replaceAll("[^A-Za-z0-9-]+", "-") + "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date()) + SUFFIX;
        work(a, "Alles speichern", () -> {
            byte[] b = write(a, pass).getBytes(StandardCharsets.UTF_8);
            if (b.length > MAX) throw new java.io.IOException("Die Sicherung wäre mit " + (b.length >> 20) + " MB zu groß. Bitte in Note einige Bilder löschen.");
            try (Store s = Prefs.configStore(a).open()) {
                try (OutputStream o = s.write(name, 0)) { o.write(b); }
                if (s.size(name) != b.length) throw new java.io.IOException("Datei wurde nicht vollständig geschrieben");
                return "Gespeichert als\n" + s.where() + "/" + name + "\n\nDie Datei enthält alles, auch die Listen (Radio, RSS, Podcasts, WEB, Kalender, Favoriten), und ist mit deinem Passwort verschlüsselt.";
            }
        }, null);
    }

    static void restore(Activity a) {
        if (!ready(a)) return;
        String[][] names = new String[1][];
        work(a, "Alles laden", () -> {
            try (Store s = Prefs.configStore(a).open()) {
                names[0] = s.names("").stream().filter(n -> n.startsWith(PREFIX) && n.endsWith(SUFFIX))
                        .sorted((x, y) -> stamp(y).compareTo(stamp(x))).toArray(String[]::new);
            }
            return names[0].length == 0 ? "Im Ordner config liegt keine Datei „" + PREFIX + "…" + SUFFIX + "“." : null;
        }, () -> {
            if (names[0].length > 0) Ui.menu(a, "Welche Datei? (neueste zuerst)", names[0], i -> load(a, names[0][i]));
        });
    }

    /** Datum am Ende des Namens, damit die Geräte gemischt nach Zeit sortiert sind. */
    private static String stamp(String n) { return n.substring(n.lastIndexOf('_', Math.max(0, n.lastIndexOf('_') - 1)) + 1); }

    private static void load(Activity a, String name) {
        JSONObject[] o = new JSONObject[1];
        work(a, "Alles laden", () -> {
            try (Store s = Prefs.configStore(a).open(); InputStream in = s.read(name, 0)) {
                o[0] = parse(new String(Http.readAll(in, MAX), StandardCharsets.UTF_8));
            }
            return null;
        }, () -> {
            String from = "Von „" + o[0].optString("geraet") + "“, " + o[0].optString("erstellt") + ".\n\nGleiche Einstellungen auf diesem Gerät werden überschrieben, danach startet die App neu. Enthaltene Listen (Radio.txt, web.txt …) ersetzen die im Ordner config; "
                    + "eine andere Fassung dort bleibt als „Name.alt“ erhalten.";
            if (o[0].has("daten")) {
                password(a, "Passwort der Datei eingeben", from, 1, p -> put(a, o[0], p));
                return;
            }
            if (!o[0].has("passwoerter")) {
                Ui.confirm(a, "Einstellungen importieren?", from + "\n\nDie Datei enthält keine Passwörter; vorhandene bleiben, solange Server und Benutzer gleich sind.", "Importieren", () -> put(a, o[0], null));
                return;
            }
            Ui.menu(a, "Einstellungen vom " + o[0].optString("erstellt") + " (" + o[0].optString("geraet") + ") übernehmen?",
                    new String[]{"Abbrechen", "Mit Passwörtern importieren …", "Ohne Passwörter importieren"}, i -> {
                        if (i == 1) password(a, "Export-Passwort eingeben", from, 1, p -> put(a, o[0], p));
                        else if (i == 2) put(a, o[0], null);
                    });
        });
    }

    private static void put(Activity a, JSONObject o, String pass) {
        String[] note = new String[1];
        work(a, "Alles laden", () -> { note[0] = apply(a, o, pass); return null; }, () -> {
            Runnable again = () -> a.startActivity(new Intent(a, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            if (note[0] != null) {
                Ui.show(new AlertDialog.Builder(a).setTitle("Fast alles geladen").setMessage(note[0]).setCancelable(false).setPositiveButton("OK", (x, w) -> again.run()));
                return;
            }
            android.widget.Toast.makeText(a, "Einstellungen übernommen", android.widget.Toast.LENGTH_LONG).show();
            again.run();
        });
    }

    private static void password(Activity a, String title, String text, int min, java.util.function.Consumer<String> ok) {
        EditText e = Ui.edit(a, "Passwort", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(Ui.text(a, text, 14, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));
        box.addView(e);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(box).setPositiveButton("Weiter", null).setNegativeButton("Abbrechen", null).create();
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String p = e.getText().toString();
            if (p.length() < min) { Ui.message(a, "Passwort zu kurz", "Bitte mindestens " + min + " Zeichen eingeben."); return; }
            Ui.hideKeyboard(e);
            d.dismiss();
            ok.accept(p);
        });
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_DONE);
        e.setOnEditorActionListener((v, act, ev) -> { // Eingabetaste = Weiter
            if (ev == null || ev.getAction() == android.view.KeyEvent.ACTION_DOWN) d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        e.requestFocus();
    }
}
