package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Job;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Auftragsliste (~/.config/mediathek-rekorder/jobs.json). Gespeichert wird nur diese kleine Liste, niemals Filmdaten. */
final class Jobs {
    private static final List<Job> list = new ArrayList<>();
    private static final List<Runnable> listeners = new ArrayList<>();
    private static File file;

    private Jobs() {}

    static synchronized void load() {
        file = new File(Prefs.dir(), "jobs.json");
        try {
            JSONArray a = new JSONArray(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                Job j = Job.fromJson(a.getJSONObject(i));
                if (j.state == Job.RUNNING) j.state = Job.WAITING;
                list.add(j);
            }
        } catch (Exception ignored) { /* noch keine Liste */ }
    }

    static synchronized void save() {
        File tmp = new File(file.getPath() + ".tmp");
        try {
            JSONArray a = new JSONArray();
            for (Job j : list) a.put(j.toJson());
            try (FileOutputStream o = new FileOutputStream(tmp)) {
                o.write(a.toString().getBytes(StandardCharsets.UTF_8));
                o.getFD().sync();
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception ignored) { }
    }

    static synchronized List<Job> all() { return new ArrayList<>(list); }

    static synchronized void add(Job j) {
        long id = System.currentTimeMillis();
        for (Job x : list) id = Math.max(id, x.id + 1);
        j.id = id;
        list.add(j);
    }

    static synchronized void remove(Job j) { list.remove(j); }

    static synchronized Job takeNext() {
        for (Job j : list) if (j.state == Job.WAITING) { j.state = Job.RUNNING; return j; }
        return null;
    }

    static synchronized boolean hasWaiting() {
        for (Job j : list) if (j.state == Job.WAITING) return true;
        return false;
    }

    static synchronized int open() {
        int n = 0;
        for (Job j : list) if (j.state == Job.WAITING || j.state == Job.RUNNING) n++;
        return n;
    }

    static void listen(Runnable r) { listeners.add(r); }

    static void unlisten(Runnable r) { listeners.remove(r); }

    /** Oberfläche benachrichtigen (höchstens alle 300 ms, sonst ruckelt die Liste bei schneller Übertragung). */
    private static volatile long lastNotify;
    private static volatile boolean pending;

    static void notifyChanged() {
        long now = System.currentTimeMillis();
        if (now - lastNotify < 300) {
            if (!pending) {
                pending = true;
                Ui.later(() -> Ui.after(300, () -> { pending = false; fire(); }));
            }
            return;
        }
        fire();
    }

    private static void fire() {
        lastNotify = System.currentTimeMillis();
        Ui.later(() -> { for (Runnable r : new ArrayList<>(listeners)) r.run(); });
    }
}
