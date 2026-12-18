package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Uploader;

/** Arbeitet die Aufträge nacheinander im Hintergrund ab, solange das Programm läuft. */
final class Recorder {
    private static final Object LOCK = new Object();
    private static Thread worker;
    private static Uploader current;
    private static Job currentJob;

    private Recorder() {}

    static boolean busy() {
        synchronized (LOCK) { return current != null; }
    }

    static void kick() {
        if (!Jobs.hasWaiting()) return;
        synchronized (LOCK) {
            if (worker != null) return;
            worker = new Thread(Recorder::work, "rekorder");
            worker.setDaemon(true);
            worker.start();
        }
    }

    static void pause(Job j) {
        synchronized (LOCK) {
            if (j == currentJob && current != null) { current.stop(); return; }
        }
        if (j.state == Job.WAITING) {
            j.state = Job.PAUSED;
            Jobs.save();
            Jobs.notifyChanged();
        }
    }

    /** Auftrag anhalten, aus der Liste nehmen und die Teildatei löschen. */
    static void discard(Job j) {
        boolean finished = j.state == Job.DONE;
        pause(j);
        Jobs.remove(j);
        Jobs.save();
        Jobs.notifyChanged();
        if (finished) return;
        new Thread(() -> {
            try {
                for (int i = 0; i < 60; i++) {
                    synchronized (LOCK) { if (currentJob != j) break; }
                    Thread.sleep(500);
                }
                Uploader.deletePart(j, Prefs.store(j.local));
            } catch (Exception ignored) { /* Server gerade nicht erreichbar */ }
        }).start();
    }

    /** Beim Beenden: laufende Übertragung anhalten, sie wird beim nächsten Start fortgesetzt. */
    static void shutdown() {
        Uploader u;
        Job j;
        synchronized (LOCK) { u = current; j = currentJob; }
        if (u == null) return;
        u.stop();
        for (int i = 0; i < 40 && busy(); i++) {
            try { Thread.sleep(100); } catch (InterruptedException e) { break; }
        }
        if (j != null && j.state == Job.PAUSED) j.state = Job.WAITING;
        Jobs.save();
    }

    private static void work() {
        try {
            while (true) {
                Job j;
                synchronized (LOCK) {
                    j = Jobs.takeNext();
                    if (j == null) { worker = null; break; }
                    currentJob = j;
                    current = new Uploader(j, Prefs.store(j.local), (x, persist) -> {
                        if (persist) Jobs.save();
                        Jobs.notifyChanged();
                    });
                }
                Jobs.notifyChanged();
                try {
                    current.run();
                } finally {
                    synchronized (LOCK) { current = null; currentJob = null; }
                }
                Jobs.save();
                Jobs.notifyChanged();
            }
        } finally {
            synchronized (LOCK) { if (worker == Thread.currentThread()) worker = null; }
        }
    }
}
