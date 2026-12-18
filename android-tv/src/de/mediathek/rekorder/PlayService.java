package de.mediathek.rekorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import de.mediathek.rekorder.core.PlayServer;
import de.mediathek.rekorder.core.SftpConfig;

/** Hält die App aktiv, solange VLC einen Film vom Netzlaufwerk abspielt. */
public class PlayService extends Service {
    private static final long IDLE = 60 * 60 * 1000L; // solange darf der Player pausieren
    private static PlayServer server;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** Nicht im Haupt-Thread aufrufen. */
    static String url(SftpConfig c, String name, byte[] secret) throws Exception {
        PlayServer s;
        synchronized (PlayService.class) {
            if (server == null) server = new PlayServer(secret);
            s = server;
            s.touch();
        }
        return s.add(c, name); // dauert: prüft die Datei auf dem Netzlaufwerk
    }

    /** Lokale Datei; nicht im Haupt-Thread aufrufen. */
    static String urlLocal(java.io.File f, byte[] secret) throws Exception {
        PlayServer s;
        synchronized (PlayService.class) {
            if (server == null) server = new PlayServer(secret);
            s = server;
            s.touch();
        }
        return s.addLocal(f);
    }

    private static synchronized boolean closeIfIdle() {
        if (server != null && server.idleMillis() < IDLE) return false;
        if (server != null) server.close();
        server = null;
        return true;
    }

    static void start(Context c) { c.startForegroundService(new Intent(c, PlayService.class)); }

    private final Runnable check = new Runnable() {
        @Override public void run() {
            if (closeIfIdle()) stopSelf();
            else handler.postDelayed(this, 60000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("play", "Wiedergabe", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "play").setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Mediathek Rekorder").setContentText("Wiedergabe einer Aufnahme").setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(2, n);
        handler.removeCallbacks(check);
        handler.postDelayed(check, 60000);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(check);
        super.onDestroy();
    }
}
