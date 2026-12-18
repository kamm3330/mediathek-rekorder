package de.mediathek.rekorder;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;

import de.mediathek.rekorder.core.Job;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Auftragsliste. Gespeichert wird nur diese kleine Liste, niemals Filmdaten. */
final class Jobs {
    private static Jobs instance;
    private final Context ctx;
    private final List<Job> list = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());

    static synchronized Jobs get(Context c) {
        if (instance == null) instance = new Jobs(c.getApplicationContext());
        return instance;
    }

    private Jobs(Context c) {
        ctx = c;
        try {
            JSONArray a = new JSONArray(new String(file().readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                Job j = Job.fromJson(a.getJSONObject(i));
                if (j.state == Job.RUNNING) j.state = Job.WAITING;
                list.add(j);
            }
        } catch (Exception ignored) { /* noch keine Liste */ }
    }

    private AtomicFile file() { return new AtomicFile(new File(ctx.getFilesDir(), "jobs.json")); }

    synchronized void save() {
        AtomicFile f = file();
        FileOutputStream o = null;
        try {
            JSONArray a = new JSONArray();
            for (Job j : list) a.put(j.toJson());
            o = f.startWrite();
            o.write(a.toString().getBytes(StandardCharsets.UTF_8));
            f.finishWrite(o);
        } catch (Exception e) {
            if (o != null) f.failWrite(o);
        }
    }

    synchronized List<Job> all() { return new ArrayList<>(list); }

    synchronized void add(Job j) {
        long id = System.currentTimeMillis();
        for (Job x : list) id = Math.max(id, x.id + 1);
        j.id = id;
        list.add(j);
    }

    synchronized void remove(Job j) { list.remove(j); }

    /** Nächsten wartenden Auftrag als laufend markieren. */
    synchronized Job takeNext() {
        for (Job j : list) if (j.state == Job.WAITING) { j.state = Job.RUNNING; return j; }
        return null;
    }

    synchronized boolean hasWaiting() {
        for (Job j : list) if (j.state == Job.WAITING) return true;
        return false;
    }

    synchronized int open() {
        int n = 0;
        for (Job j : list) if (j.state == Job.WAITING || j.state == Job.RUNNING) n++;
        return n;
    }

    void listen(Runnable r) { listeners.add(r); }

    void unlisten(Runnable r) { listeners.remove(r); }

    void notifyChanged() { ui.post(() -> { for (Runnable r : new ArrayList<>(listeners)) r.run(); }); }
}
