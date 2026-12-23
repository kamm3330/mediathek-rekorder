package de.mediathek.rekorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player.Listener;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Ton im Hintergrund (DLF, Podcasts): läuft weiter, während die App bedient wird. Gestoppt wird mit dem ■ neben der Uhr,
 * durch jede andere Wiedergabe, den Off-Timer, beim Beenden der App und wenn der Fernseher ausgeht.
 * Alle statischen Teile nur im Haupt-Thread benutzen.
 */
public class AudioService extends Service {
    private static final String STOP = "stop";
    private static final int MAX_RETRIES = 5;
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static final List<Runnable> listeners = new ArrayList<>();
    private static Context app;
    private static ExoPlayer player;
    private static String title = "", key = "";
    /** Livestream (bei Ende neu verbinden) – sonst Datei/Archiv (bei Ende stoppen). */
    private static boolean live;
    /** Aktuell gespieltes Lied aus den Stream-Metadaten (ICY/ID3), leer = unbekannt. */
    private static String song = "";
    /** Archiv (DLF-Zeitversatz): Uhrzeit des Anfangs in Sekunden, 0 = kein Archiv. */
    private static long archiveStart;
    private static int retries;
    private static long lastRetry;

    // ------------------------------------------------------------------ Steuerung

    /** key: Schlüssel für die gemerkte Stelle, leer = Livestream. */
    static void start(Context c, String url, String name, String resumeKey) {
        start(c, url, name, resumeKey, resumeKey.isEmpty(), 0);
    }

    /** DLF-Archiv: Sendung ab startSec (Unix-Zeit) abspielen, ohne Stelle zu merken. */
    static void startArchive(Context c, String url, String name, long startSec) {
        start(c, url, name, "", false, startSec);
    }

    private static void start(Context c, String url, String name, String resumeKey, boolean isLive, long archive) {
        release();
        live = isLive;
        archiveStart = archive;
        song = "";
        app = c.getApplicationContext();
        title = name;
        key = resumeKey;
        retries = 0;
        app.startService(new Intent(app, AudioService.class)); // App ist sichtbar, daher erlaubt
        long pos = Prefs.resume(app, key);
        if (pos > 0) Toast.makeText(app, "Fortgesetzt bei " + PlayerActivity.time(pos), Toast.LENGTH_SHORT).show();
        player = PlayerActivity.newPlayer(app);
        player.setWakeMode(C.WAKE_MODE_NETWORK);
        player.addListener(new Events(player));
        if (archive > 0) player.setMediaSource(PlayerActivity.source(url), 0); // Archiv: am Anfang beginnen, auch wenn die Liste noch wächst
        else if (pos > 0) player.setMediaSource(PlayerActivity.source(url), pos);
        else player.setMediaSource(PlayerActivity.source(url));
        player.prepare();
        player.setPlayWhenReady(true);
        h.postDelayed(save, 30_000);
        changed();
    }

    static boolean active() { return player != null; }

    static String title() { return title; }

    static String song() { return song; }

    static boolean live() { return live; }

    static long archiveStart() { return archiveStart; }

    static boolean playing() { return player != null && player.getPlayWhenReady(); }

    static void togglePause() {
        if (player == null) return;
        player.setPlayWhenReady(!player.getPlayWhenReady());
        changed();
    }

    /** Spulen (nicht bei reinen Livestreams). */
    static void seekBy(long ms) {
        if (player == null || !player.isCurrentMediaItemSeekable()) return;
        long d = player.getDuration();
        long to = Math.max(0, player.getCurrentPosition() + ms);
        if (d != C.TIME_UNSET && d > 0) to = Math.min(to, d - 1000);
        player.seekTo(to);
    }

    static long position() { return player == null ? 0 : player.getCurrentPosition(); }

    static long duration() {
        if (player == null) return 0;
        long d = player.getDuration();
        return d == C.TIME_UNSET ? 0 : d;
    }

    /** Beenden und Stelle merken; ohne laufende Wiedergabe wirkungslos. */
    static void stop() {
        if (player == null) return;
        release();
        app.stopService(new Intent(app, AudioService.class));
        changed();
    }

    private static void release() {
        h.removeCallbacks(save);
        h.removeCallbacks(retry);
        if (player == null) return;
        remember();
        ExoPlayer p = player;
        player = null; // zuerst, damit späte Rückrufe ins Leere gehen
        p.release();
    }

    private static void remember() {
        if (key.isEmpty() || player.getPlaybackState() == androidx.media3.common.Player.STATE_ENDED) return;
        long pos = player.getCurrentPosition(), dur = player.getDuration();
        if (dur != C.TIME_UNSET && dur > 0 && pos > dur - 120_000) Prefs.setResume(app, key, 0);
        else if (pos > 60_000) Prefs.setResume(app, key, pos);
    }

    /** Stelle regelmäßig merken, falls das System die App beendet. */
    private static final Runnable save = new Runnable() {
        @Override public void run() {
            if (player == null) return;
            remember();
            h.postDelayed(this, 30_000);
        }
    };

    private static final Runnable retry = () -> {
        if (player == null) return;
        if (live) player.seekToDefaultPosition();
        player.prepare();
    };

    /** Netzwerk-Aussetzer: neu verbinden; false = zu oft. */
    private static boolean tryAgain() {
        long now = System.currentTimeMillis();
        if (now - lastRetry > 120_000) retries = 0;
        if (retries >= MAX_RETRIES) return false;
        retries++;
        lastRetry = now;
        h.removeCallbacks(retry);
        h.postDelayed(retry, retries * 1500L);
        return true;
    }

    private static final class Events implements Listener {
        private final ExoPlayer mine;

        Events(ExoPlayer p) { mine = p; }

        @Override public void onPlaybackStateChanged(int st) {
            if (mine != player || st != androidx.media3.common.Player.STATE_ENDED) return;
            if (live && tryAgain()) return; // Livestream vom Server getrennt
            Prefs.setResume(app, key, 0);
            Context c = app;
            h.post(() -> {
                if (mine != player) return;
                AudioService.stop();
                SleepTimer.playbackEnded(c);
            });
        }

        /** Eine andere App oder Webseite spielt jetzt Ton. */
        @Override public void onPlayWhenReadyChanged(boolean play, int reason) {
            if (!play && reason == androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)
                h.post(() -> { if (mine == player) AudioService.stop(); });
        }

        /** Titel des laufenden Liedes (Internetradio: ICY „StreamTitle“, HLS: ID3-Rahmen). */
        @Override public void onMetadata(androidx.media3.common.Metadata m) {
            if (mine != player) return;
            String t = null, artist = null;
            for (int i = 0; i < m.length(); i++) {
                androidx.media3.common.Metadata.Entry e = m.get(i);
                if (e instanceof androidx.media3.extractor.metadata.icy.IcyInfo) {
                    String x = ((androidx.media3.extractor.metadata.icy.IcyInfo) e).title;
                    if (x != null) t = x;
                } else if (e instanceof androidx.media3.extractor.metadata.id3.TextInformationFrame) {
                    androidx.media3.extractor.metadata.id3.TextInformationFrame f = (androidx.media3.extractor.metadata.id3.TextInformationFrame) e;
                    String v = f.values.isEmpty() ? "" : f.values.get(0);
                    if ("TIT2".equals(f.id)) t = v;
                    else if ("TPE1".equals(f.id)) artist = v;
                }
            }
            if (t == null) return;
            String now = t.trim();
            if (artist != null && !artist.trim().isEmpty() && !now.contains(artist.trim())) now = artist.trim() + " – " + now;
            // Nur Sendername statt Lied (z. B. DLF-Streams) nicht anzeigen
            if (now.equalsIgnoreCase(title.replaceFirst(" live$", "")) || now.matches("(?i)-?|unknown|n/a|(deutschlandfunk|dlf)( kultur| nova)?")
                    || title.toLowerCase(java.util.Locale.ROOT).contains(now.toLowerCase(java.util.Locale.ROOT))) now = "";
            if (now.equals(song)) return;
            song = now;
            changed();
        }

        @Override public void onPlayerError(PlaybackException e) {
            if (mine != player) return;
            boolean io = e.errorCode >= 2000 && e.errorCode < 3000 || e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW;
            if (io && tryAgain()) return;
            Toast.makeText(app, "Wiedergabe beendet: " + PlayerActivity.explain(e), Toast.LENGTH_LONG).show();
            h.post(() -> { if (mine == player) AudioService.stop(); });
        }
    }

    // ------------------------------------------------------------------ Anzeige

    static void listen(Runnable r) { if (!listeners.contains(r)) listeners.add(r); }

    static void unlisten(Runnable r) { listeners.remove(r); }

    private static void changed() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }

    // ------------------------------------------------------------------ Dienst (hält die App aktiv)

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { AudioService.stop(); }
    };

    @Override public void onCreate() {
        super.onCreate();
        registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        if (in != null && STOP.equals(in.getAction())) AudioService.stop();
        if (!active()) { stopSelf(); return START_NOT_STICKY; }
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("audio", "Ton im Hintergrund", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, HomeActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent end = PendingIntent.getService(this, 1, new Intent(this, AudioService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "audio").setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Mediathek Rekorder").setContentText(title).setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stopp", end).build()).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(3, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(3, n);
        return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent i) { AudioService.stop(); }

    /** Den Player hier nicht anfassen: er kann schon zur nächsten Wiedergabe gehören. */
    @Override public void onDestroy() {
        unregisterReceiver(screenOff);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
