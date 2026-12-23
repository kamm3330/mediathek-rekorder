package de.mediathek.rekorder;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import de.mediathek.rekorder.core.FatalException;
import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

/** Wiedergabe im eigenen Player (PlayerActivity) oder in VLC – je nach Einstellung. */
final class Player {
    private static boolean busy; // nur im Haupt-Thread

    private Player() {}

    /** Ermittelt die Adresse; läuft im Hintergrund. */
    private interface Source { String url() throws Exception; }

    /** Treffer direkt aus der Mediathek, in der besten abrufbaren Qualität. */
    static void play(Activity a, Film f) {
        if (isAudio(f)) { listen(a, f); return; }
        playFull(a, f);
    }

    /** Immer im Vollbild-Player (spulen, Diashow). */
    static void playFull(Activity a, Film f) {
        prepare(a, f.title, false, true, () -> firstWorking(f.urlHd, f.urlStd, f.urlLow));
    }

    /** Audio (DLF, Podcast) im Hintergrund, die App bleibt bedienbar. */
    static void listen(Activity a, Film f) {
        prepare(a, f.title, false, true, true, null, () -> firstWorking(f.urlHd, f.urlStd, f.urlLow));
    }

    /** Radio-Livestream im Hintergrund. */
    static void listenLive(Activity a, String name, String url) {
        prepare(a, name + " live", false, false, true, null, () -> firstWorking(url));
    }

    /** Gemerkte Podcast-Folge o. Ä. (an der Dateiendung erkannt)? */
    private static boolean isAudio(Film f) {
        return f.urlHd.isEmpty() && f.urlStd.split("[?#]")[0].matches("(?i).*\\.(mp3|m4a|aac|ogg|opus)");
    }

    /** Live-Stream eines Senders. */
    static void live(Activity a, String name, String url) {
        prepare(a, name + " live", false, false, () -> firstWorking(url));
    }

    /** Radiosender: im Player wahlweise Diashow oder Sender-Logo (logo darf leer sein). */
    static void radio(Activity a, String name, String url, String logo) {
        prepare(a, name + " live", false, false, logo == null ? "" : logo, () -> firstWorking(url));
    }

    /** Stream mit gemerkter Position (z. B. Aufnahme auf dem Receiver, Podcast-Folge). */
    static void stream(Activity a, String title, String url) {
        prepare(a, title, false, true, () -> firstWorking(url));
    }

    /** Beliebige Datei im Aufnahme-Ordner. */
    static void playFile(Activity a, String name, boolean local) {
        SftpConfig c = Prefs.config(a);
        byte[] secret = Prefs.playSecret(a);
        String title = name.replaceAll("\\.(mp4|ts|mp3)$", "");
        if (local) prepare(a, title, true, true, () -> PlayService.urlLocal(new java.io.File(Prefs.localDir(), name), secret));
        else prepare(a, title, true, true, () -> PlayService.url(c, name, secret));
    }

    /** Datei auf Netzlaufwerk 2; path relativ zum dort eingestellten Ordner (darf Unterordner enthalten). */
    static void playFile2(Activity a, String path) {
        SftpConfig c = Prefs.config2(a);
        byte[] secret = Prefs.playSecret(a);
        String name = path.substring(path.lastIndexOf('/') + 1);
        String title = name.replaceAll("\\.[A-Za-z0-9]{2,4}$", "");
        prepare(a, title, true, true, () -> PlayService.url(c, path, secret));
    }

    /** Bei getrennter Tonspur (ARTE) gibt es vor dem Fertigstellen keinen abspielbaren Stream mit Ton. */
    static boolean canPlay(Job j) { return j.state == Job.DONE || j.audioUrl.isEmpty(); }

    /** Fertige Aufnahme vom Netzlaufwerk, sonst der Stream aus der Mediathek. */
    static void play(Activity a, Job j) {
        if (!canPlay(j)) {
            Ui.message(a, "Noch nicht möglich", "Dieser Film kann abgespielt werden, sobald die Aufnahme fertig ist.");
            return;
        }
        if (j.state == Job.DONE) {
            playFile(a, j.remoteName, j.local);
        } else {
            prepare(a, j.title, false, true, () -> firstWorking(j.url));
        }
    }

    /** Erste Adresse, die der Server wirklich ausliefert (manche Einträge sind abgelaufen). */
    private static String firstWorking(String... urls) throws Exception {
        Exception last = null;
        for (String u : urls) {
            if (u.isEmpty()) continue;
            try {
                Http.open("GET", u, 0, 1).disconnect();
                return u;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new FatalException("Für diesen Film ist kein Stream angegeben.");
    }

    /** local: Datei über den eigenen Wiedergabe-Server; resume: Position merken (nicht bei Live). */
    private static void prepare(Activity a, String title, boolean local, boolean resume, Source s) {
        prepare(a, title, local, resume, null, s);
    }

    /** logo: nur bei Radio, sonst null. */
    private static void prepare(Activity a, String title, boolean local, boolean resume, String logo, Source s) {
        prepare(a, title, local, resume, false, logo, s);
    }

    /** background: nur Ton über AudioService statt eines Players im Vollbild. */
    private static void prepare(Activity a, String title, boolean local, boolean resume, boolean background, String logo, Source s) {
        if (busy) return; // zweiter Tastendruck während der Prüfung
        busy = true;
        Toast.makeText(a, "Wiedergabe wird vorbereitet …", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String u = null, e = null;
            try {
                u = s.url();
            } catch (Exception x) {
                e = Sftp.explain(x);
            }
            final String url = u, err = e;
            a.runOnUiThread(() -> {
                busy = false;
                if (!Ui.alive(a)) return;
                if (err != null) {
                    Ui.message(a, "Wiedergabe nicht möglich", err);
                    return;
                }
                try {
                    if (local) PlayService.start(a);
                    if (background) { AudioService.start(a, url, title, resume ? title : ""); return; }
                } catch (RuntimeException x) {
                    Ui.message(a, "Wiedergabe nicht möglich", Sftp.explain(x));
                    return;
                }
                launch(a, url, title, resume ? title : "", logo);
            });
        }).start();
    }

    /**
     * NEW_TASK ist nötig: Sonst landet der Player von VLC in unserem Task. Auf Fernsehern ruft VLC ihn gleich
     * danach noch einmal im eigenen Task auf (PlaylistManager, "PiP TV") – es entstehen zwei Player, der erste
     * hält beim Verdecktwerden die Wiedergabe an, und es läuft nichts oder der zuletzt gesehene Film.
     */
    static Intent intent(String url, String title) {
        return new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*")
                .putExtra("title", title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private static void launch(Activity a, String url, String title, String key, String logo) {
        if (Prefs.internalPlayer(a)) {
            PlayerActivity.start(a, url, title, key, logo);
            return;
        }
        vlc(a, url, title, key, logo);
    }

    /** In VLC öffnen; fehlt VLC, im eigenen Player. */
    static void vlc(Activity a, String url, String title, String key, String logo) {
        AudioService.stop();
        try {
            a.startActivity(new Intent(intent(url, title)).setPackage("org.videolan.vlc"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "VLC ist nicht installiert – eigener Player", Toast.LENGTH_LONG).show();
            PlayerActivity.start(a, url, title, key, logo);
        }
    }
}
