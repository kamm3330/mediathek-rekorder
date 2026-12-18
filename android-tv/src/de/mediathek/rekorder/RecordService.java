package de.mediathek.rekorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Uploader;

/** Arbeitet die Aufträge nacheinander ab, auch wenn die App nicht sichtbar ist. */
public class RecordService extends Service {
    private static final String CH = "rec";
    private static final Object LOCK = new Object();
    private static Thread worker;
    private static Uploader current;
    private static Job currentJob;
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;
    private long lastNote;
    private volatile int lastStart;

    static void kick(Context c) {
        if (!Jobs.get(c).hasWaiting()) return;
        try {
            c.startForegroundService(new Intent(c, RecordService.class));
        } catch (Exception ignored) { /* Start aus dem Hintergrund verboten: beim nächsten Öffnen der App */ }
    }

    static void pause(Context c, Job j) {
        synchronized (LOCK) {
            if (j == currentJob && current != null) { current.stop(); return; }
        }
        if (j.state == Job.WAITING) {
            j.state = Job.PAUSED;
            Jobs.get(c).save();
            Jobs.get(c).notifyChanged();
        }
    }

    /** Auftrag anhalten, aus der Liste nehmen und die Teildatei auf dem Server löschen. */
    static void discard(Context ctx, Job j) {
        Context c = ctx.getApplicationContext();
        boolean finished = j.state == Job.DONE;
        pause(c, j);
        Jobs.get(c).remove(j);
        Jobs.get(c).save();
        Jobs.get(c).notifyChanged();
        if (finished) return;
        new Thread(() -> {
            try {
                for (int i = 0; i < 60; i++) {
                    synchronized (LOCK) { if (currentJob != j) break; }
                    Thread.sleep(500);
                }
                Uploader.deletePart(j, Prefs.store(c, j.local));
            } catch (Exception ignored) { /* Server gerade nicht erreichbar */ }
        }).start();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CH, "Aufnahmen", NotificationManager.IMPORTANCE_LOW));
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mediathek:rec");
        wake.setReferenceCounted(false);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) {
            wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "mediathek:rec");
            wifi.setReferenceCounted(false);
        }
    }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        lastStart = id;
        Notification n = note("Aufnahme wird vorbereitet …", 0);
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(1, n);
        } catch (RuntimeException e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        synchronized (LOCK) {
            if (worker == null) {
                worker = new Thread(this::work, "rekorder");
                worker.start();
            }
        }
        return START_STICKY;
    }

    private void work() {
        Jobs jobs = Jobs.get(this);
        wake.acquire();
        if (wifi != null) wifi.acquire();
        try {
            while (true) {
                Job j;
                synchronized (LOCK) {
                    j = jobs.takeNext();
                    if (j == null) { worker = null; break; }
                    currentJob = j;
                    current = new Uploader(j, Prefs.store(this, j.local), (x, persist) -> {
                        if (persist) jobs.save();
                        jobs.notifyChanged();
                        update(x);
                    });
                }
                jobs.notifyChanged();
                try {
                    current.run();
                } finally {
                    synchronized (LOCK) { current = null; currentJob = null; }
                }
                jobs.save();
                jobs.notifyChanged();
            }
        } finally {
            synchronized (LOCK) {
                if (worker == Thread.currentThread()) worker = null;
                if (worker == null) {
                    wake.release();
                    if (wifi != null && wifi.isHeld()) wifi.release();
                    stopForeground(STOP_FOREGROUND_REMOVE);
                    stopSelfResult(lastStart); // nicht beenden, falls gerade ein neuer Start unterwegs ist
                }
            }
        }
    }

    private void update(Job j) {
        long now = System.currentTimeMillis();
        if (now - lastNote < 2000 || j.state != Job.RUNNING) return;
        lastNote = now;
        getSystemService(NotificationManager.class).notify(1,
                note(j.title + " – " + j.percent() + " % · " + Fmt.bytes(j.speed) + "/s", j.percent()));
    }

    private Notification note(String text, int pct) {
        return new Notification.Builder(this, CH).setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Mediathek Rekorder").setContentText(text).setProgress(100, pct, pct == 0)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, HomeActivity.class).putExtra(HomeActivity.SECTION, HomeActivity.VIDEO1),
                        PendingIntent.FLAG_IMMUTABLE)).build();
    }
}
