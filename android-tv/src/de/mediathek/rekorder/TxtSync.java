package de.mediathek.rekorder;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.Store;
import de.mediathek.rekorder.core.TxtLists;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Hält Merkliste und Suchverlauf mit Merkliste.txt / Suchverlauf.txt im Ordner config des Aufnahme-Ordners gleich.
 * Die App arbeitet immer mit ihrer eigenen Kopie; ist der Ordner nicht erreichbar, wird später nachgeholt.
 * Wurde eine Datei von außen geändert (z. B. am PC), übernimmt die App diese Fassung.
 */
final class TxtSync {
    static final String WATCH = TxtLists.WATCH_FILE, HISTORY = TxtLists.HISTORY_FILE;

    private static final ExecutorService RUN = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean queued = new AtomicBoolean();
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final List<Runnable> listeners = new ArrayList<>();
    /** Letzter Fehler oder "" (nur zur Anzeige). */
    static volatile String lastError = "";

    private TxtSync() {}

    /** Eigene Kopie wurde geändert: als „muss geschrieben werden“ merken und abgleichen. */
    static void changed(Context c, String file) {
        synchronized (TxtSync.class) {
            SharedPreferences sp = Prefs.sp(c);
            sp.edit().putLong("dirty." + file, sp.getLong("dirty." + file, 0) + 1).apply();
        }
        if (file.equals(WATCH)) fire();
        schedule(c, WRITE_DELAY);
    }

    /** Erst schreiben, wenn eine Weile Ruhe ist – nicht mitten ins Scrollen hinein. */
    private static final long WRITE_DELAY = 8000;
    /** Datei im Ordner höchstens so oft auf fremde Änderungen prüfen. */
    private static final long CHECK_EVERY = 10 * 60 * 1000L;
    private static volatile long lastCheck;
    private static Runnable pending;

    /** Beim Öffnen einer Seite: nur abgleichen, wenn länger nicht geprüft (spart Verbindungen zum Netzlaufwerk). */
    static void syncIfDue(Context c) {
        if (System.currentTimeMillis() - lastCheck >= CHECK_EVERY) schedule(c, 3000);
    }

    /** Sofort (bald) abgleichen, z. B. nach Wechsel des Speicherorts. */
    static void sync(Context c) { schedule(c, 500); }

    /** Vor dem Sichern: ausstehende Änderungen sofort schreiben (nicht im UI-Thread aufrufen). */
    static void flush(Context c) throws Exception { RUN.submit(() -> run(c.getApplicationContext())).get(); }

    /** Verzögert im Hintergrund abgleichen; weitere Aufrufe verschieben den Termin (zusammengefasst). */
    private static void schedule(Context ctx, long delay) {
        Context c = ctx.getApplicationContext();
        UI.post(() -> {
            if (pending != null) UI.removeCallbacks(pending);
            pending = () -> {
                pending = null;
                if (!queued.compareAndSet(false, true)) return;
                RUN.execute(() -> {
                    queued.set(false);
                    // Niedrige Priorität: die Bedienung hat immer Vorrang
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    run(c);
                });
            };
            UI.postDelayed(pending, delay);
        });
    }

    /** Wird im Haupt-Thread aufgerufen, wenn sich die Merkliste geändert hat. */
    static void listen(Runnable r) { listeners.add(r); }

    static void unlisten(Runnable r) { listeners.remove(r); }

    private static void fire() { UI.post(() -> { for (Runnable r : new ArrayList<>(listeners)) r.run(); }); }

    private static void run(Context c) {
        if (!Prefs.targetReady(c)) return;
        lastCheck = System.currentTimeMillis();
        String target = Prefs.targetId(c) + "/config";
        try (Store s = Prefs.configStore(c).open()) {
            if (!s.dirOk()) throw new IllegalStateException("Aufnahme-Ordner fehlt: " + s.where());
            if (one(c, s, target, WATCH)) fire();
            one(c, s, target, HISTORY);
            lastError = "";
        } catch (Exception e) {
            lastError = Sftp.explain(e);
        }
    }

    /** Eine Datei abgleichen. Rückgabe: eigene Kopie wurde aus der Datei geändert. */
    private static boolean one(Context c, Store s, String target, String file) throws Exception {
        SharedPreferences sp = Prefs.sp(c);
        String mKey = "mtime." + file + "." + target;
        long known = sp.getLong(mKey, -2);
        long version;
        synchronized (TxtSync.class) { version = sp.getLong("dirty." + file, 0); }
        boolean dirty = version != 0;
        long remote = s.mtime(file);
        boolean changedLocal = false;

        if (remote >= 0 && remote != known) {
            String text;
            try (InputStream in = s.read(file, 0)) {
                text = new String(Http.readAll(in, 4 * 1024 * 1024), StandardCharsets.UTF_8);
            }
            boolean first = known == -2; // diesen Ordner kennen wir noch nicht -> zusammenführen, nichts verlieren
            if (file.equals(WATCH)) {
                List<Film> mine = Merkliste.all(c), theirs = TxtLists.parseWatch(text);
                List<Film> result = first || dirty ? mergeWatch(mine, theirs) : theirs;
                changedLocal = !sameWatch(mine, result);
                if (changedLocal) Merkliste.setAll(c, result);
                dirty = !sameWatch(theirs, result);
            } else {
                List<String> mine = Prefs.ownHistory(c), theirs = TxtLists.parseHistory(text);
                List<String> result = new ArrayList<>(first || dirty ? mine : theirs);
                if (first || dirty) for (String q : theirs) if (!containsIgnoreCase(result, q)) result.add(q);
                if (result.size() > 20) result = result.subList(0, 20);
                changedLocal = !mine.equals(result);
                if (changedLocal) Prefs.setHistory(c, result);
                dirty = !theirs.equals(result);
            }
            known = remote;
        }

        if (dirty || remote < 0) {
            String text = file.equals(WATCH) ? TxtLists.formatWatch(Merkliste.all(c))
                    : TxtLists.formatHistory(Prefs.ownHistory(c));
            try (OutputStream o = s.write(file, 0)) {
                o.write(text.getBytes(StandardCharsets.UTF_8));
            }
            known = s.mtime(file);
        }
        synchronized (TxtSync.class) {
            SharedPreferences.Editor e = sp.edit().putLong(mKey, known);
            // Nur zurücksetzen, wenn inzwischen nichts Neues dazugekommen ist
            if (sp.getLong("dirty." + file, 0) == version) e.putLong("dirty." + file, 0);
            e.apply();
        }
        return changedLocal;
    }

    private static boolean containsIgnoreCase(List<String> l, String q) {
        for (String x : l) if (x.equalsIgnoreCase(q)) return true;
        return false;
    }

    private static List<Film> mergeWatch(List<Film> mine, List<Film> theirs) {
        Map<String, Film> m = new LinkedHashMap<>();
        for (Film f : mine) m.put(Merkliste.key(f), f);
        for (Film f : theirs) m.putIfAbsent(Merkliste.key(f), f);
        return new ArrayList<>(m.values());
    }

    private static boolean sameWatch(List<Film> a, List<Film> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!Merkliste.key(a.get(i)).equals(Merkliste.key(b.get(i)))) return false;
        return true;
    }
}
