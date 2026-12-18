package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.Store;
import de.mediathek.rekorder.core.TxtLists;

import javax.swing.Timer;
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
 * Hält Merkliste und Suchverlauf mit Merkliste.txt / Suchverlauf.txt im Aufnahme-Ordner gleich (wie in der TV-App).
 * Wurde eine Datei von außen geändert (z. B. am PC), übernimmt das Programm diese Fassung.
 */
final class TxtSync {
    static final String WATCH = TxtLists.WATCH_FILE, HISTORY = TxtLists.HISTORY_FILE;

    private static final ExecutorService RUN = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "txtsync");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final AtomicBoolean queued = new AtomicBoolean();
    private static final List<Runnable> listeners = new ArrayList<>();
    static volatile String lastError = "";
    private static final long WRITE_DELAY = 8000;
    private static final long CHECK_EVERY = 10 * 60 * 1000L;
    private static volatile long lastCheck;
    private static Timer pending;

    private TxtSync() {}

    static void changed(String file) {
        synchronized (TxtSync.class) {
            Prefs.set("dirty." + file, Prefs.lng("dirty." + file, 0) + 1);
        }
        if (file.equals(WATCH)) fire();
        schedule(WRITE_DELAY);
    }

    static void syncIfDue() {
        if (System.currentTimeMillis() - lastCheck >= CHECK_EVERY) schedule(3000);
    }

    static void sync() { schedule(500); }

    private static void schedule(long delay) {
        Ui.later(() -> {
            if (pending != null) pending.stop();
            pending = new Timer((int) delay, e -> {
                pending = null;
                if (!queued.compareAndSet(false, true)) return;
                RUN.execute(() -> {
                    queued.set(false);
                    run();
                });
            });
            pending.setRepeats(false);
            pending.start();
        });
    }

    static void listen(Runnable r) { listeners.add(r); }

    static void unlisten(Runnable r) { listeners.remove(r); }

    private static void fire() { Ui.later(() -> { for (Runnable r : new ArrayList<>(listeners)) r.run(); }); }

    private static void run() {
        if (!Prefs.targetReady()) return;
        lastCheck = System.currentTimeMillis();
        String target = Prefs.targetId();
        try (Store s = Prefs.store().open()) {
            if (!s.dirOk()) throw new IllegalStateException("Aufnahme-Ordner fehlt: " + s.where());
            if (one(s, target, WATCH)) fire();
            one(s, target, HISTORY);
            lastError = "";
        } catch (Exception e) {
            lastError = Sftp.explain(e);
        }
    }

    private static boolean one(Store s, String target, String file) throws Exception {
        String mKey = "mtime." + file + "." + target;
        long known = Prefs.lng(mKey, -2);
        long version;
        synchronized (TxtSync.class) { version = Prefs.lng("dirty." + file, 0); }
        boolean dirty = version != 0;
        long remote = s.mtime(file);
        boolean changedLocal = false;

        if (remote >= 0 && remote != known) {
            String text;
            try (InputStream in = s.read(file, 0)) {
                text = new String(Http.readAll(in, 4 * 1024 * 1024), StandardCharsets.UTF_8);
            }
            boolean first = known == -2;
            if (file.equals(WATCH)) {
                List<Film> mine = Merkliste.all(), theirs = TxtLists.parseWatch(text);
                List<Film> result = first || dirty ? mergeWatch(mine, theirs) : theirs;
                changedLocal = !sameWatch(mine, result);
                if (changedLocal) Merkliste.setAll(result);
                dirty = !sameWatch(theirs, result);
            } else {
                List<String> mine = Prefs.ownHistory(), theirs = TxtLists.parseHistory(text);
                List<String> result = new ArrayList<>(first || dirty ? mine : theirs);
                if (first || dirty) for (String q : theirs) if (!containsIgnoreCase(result, q)) result.add(q);
                if (result.size() > 20) result = result.subList(0, 20);
                changedLocal = !mine.equals(result);
                if (changedLocal) Prefs.setHistory(result);
                dirty = !theirs.equals(result);
            }
            known = remote;
        }

        if (dirty || remote < 0) {
            String text = file.equals(WATCH) ? TxtLists.formatWatch(Merkliste.all()) : TxtLists.formatHistory(Prefs.ownHistory());
            try (OutputStream o = s.write(file, 0)) {
                o.write(text.getBytes(StandardCharsets.UTF_8));
            }
            known = s.mtime(file);
        }
        synchronized (TxtSync.class) {
            if (Prefs.lng("dirty." + file, 0) == version) Prefs.set(mKey, known, "dirty." + file, 0);
            else Prefs.set(mKey, known);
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
