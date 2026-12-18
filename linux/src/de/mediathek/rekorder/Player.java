package de.mediathek.rekorder;

import de.mediathek.rekorder.core.FatalException;
import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.PlayServer;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Wiedergabe mit mpv (Vorgabe, mit Hardware-Dekodierung) oder VLC. Filme vom Netzlaufwerk liefert der eigene
 * Wiedergabe-Server (SFTP -> HTTP auf 127.0.0.1), damit der Player spulen kann.
 */
final class Player {
    private static boolean busy; // nur im Swing-Thread
    private static Process proc;
    private static PlayServer server;

    private Player() {}

    private interface Source { String url() throws Exception; }

    /** Tastenbelegung für mpv (zusätzlich zu den mpv-Vorgaben). */
    private static final String INPUT_CONF = String.join("\n",
            "# Mediathek Rekorder – Bedienung mit der Fernbedienung",
            "ENTER cycle pause",
            "KP_ENTER cycle pause",
            "SPACE cycle pause",
            "LEFT seek -10",
            "RIGHT seek 30",
            "Shift+LEFT seek -60",
            "Shift+RIGHT seek 120",
            "PGUP seek -600",
            "PGDWN seek 600",
            "REWIND seek -60",
            "FORWARD seek 60",
            "F5 cycle pause",
            "PLAYPAUSE cycle pause",
            "F10 quit",
            "UP show-text \"${media-title}\\n${time-pos} / ${duration}  (${percent-pos} %)\\nTon: ${current-tracks/audio/lang:-} ${current-tracks/audio/codec:-}   Untertitel: ${sub-visibility}\" 5000",
            "DOWN cycle audio",
            "s cycle sub-visibility",
            "v cycle sub-visibility",
            "a cycle audio",
            "z cycle-values video-aspect-override \"-1\" \"16:9\" \"4:3\" \"2.35:1\"",
            "0 seek 0 absolute-percent",
            "1 seek 10 absolute-percent",
            "2 seek 20 absolute-percent",
            "3 seek 30 absolute-percent",
            "4 seek 40 absolute-percent",
            "5 seek 50 absolute-percent",
            "6 seek 60 absolute-percent",
            "7 seek 70 absolute-percent",
            "8 seek 80 absolute-percent",
            "9 seek 90 absolute-percent",
            "ESC quit",
            "BS quit",
            "STOP quit",
            "MBTN_LEFT cycle pause",
            "MBTN_LEFT_DBL cycle fullscreen",
            "") + "\n";

    // ------------------------------------------------------------------ Einstiege

    /** Treffer direkt aus der Mediathek, in der besten abrufbaren Qualität. */
    static void play(Film f) { prepare(f.title, true, () -> firstWorking(f.urlHd, f.urlStd, f.urlLow)); }

    static void live(String name, String url) { prepare(name + " live", false, () -> firstWorking(url)); }

    /** Datei im Aufnahme-Ordner (Netzlaufwerk oder lokal). */
    static void playFile(String name, boolean local) {
        String title = name.replaceAll("\\.(mp4|ts|mp3)$", "");
        if (local) {
            File f = new File(Prefs.localDir(), name);
            prepare(title, true, () -> {
                if (!f.isFile()) throw new FatalException("Die Datei gibt es nicht mehr:\n" + f.getAbsolutePath());
                return f.getAbsolutePath();
            });
        } else {
            SftpConfig c = Prefs.config();
            prepare(title, true, () -> server().add(c, name));
        }
    }

    /** Datei auf Netzlaufwerk 2; path relativ zum dort eingestellten Ordner. */
    static void playFile2(String path) {
        SftpConfig c = Prefs.config2();
        String name = path.substring(path.lastIndexOf('/') + 1);
        prepare(name.replaceAll("\\.[A-Za-z0-9]{2,4}$", ""), true, () -> server().add(c, path));
    }

    /** Bei getrennter Tonspur (ARTE) gibt es vor dem Fertigstellen keinen abspielbaren Stream mit Ton. */
    static boolean canPlay(Job j) { return j.state == Job.DONE || j.audioUrl.isEmpty(); }

    static void play(Job j) {
        if (!canPlay(j)) {
            Dialogs.message("Noch nicht möglich", "Dieser Film kann abgespielt werden, sobald die Aufnahme fertig ist.");
            return;
        }
        if (j.state == Job.DONE) playFile(j.remoteName, j.local);
        else prepare(j.title, true, () -> firstWorking(j.url));
    }

    private static synchronized PlayServer server() throws Exception {
        if (server == null) server = new PlayServer(Prefs.playSecret());
        server.touch();
        return server;
    }

    /** Erste Adresse, die der Server wirklich ausliefert (manche Einträge sind abgelaufen). */
    private static String firstWorking(String... urls) throws Exception {
        Exception last = null;
        for (String u : urls) {
            if (u == null || u.isEmpty()) continue;
            try {
                Http.open("GET", u, 0, 1).disconnect();
                return u;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new FatalException("Für diesen Film ist kein Stream angegeben.");
    }

    private static void prepare(String title, boolean resume, Source s) {
        if (busy) return;
        busy = true;
        App.toast("Wiedergabe wird vorbereitet …");
        new Thread(() -> {
            String u = null, e = null;
            try {
                u = s.url();
            } catch (Exception x) {
                e = Sftp.explain(x);
            }
            final String url = u, err = e;
            Ui.later(() -> {
                busy = false;
                if (err != null) {
                    Dialogs.message("Wiedergabe nicht möglich", err);
                    return;
                }
                launch(url, title, resume);
            });
        }).start();
    }

    // ------------------------------------------------------------------ Player starten

    static boolean has(String cmd) {
        String path = System.getenv("PATH");
        if (path == null) path = "/usr/bin:/bin";
        for (String d : path.split(":")) if (new File(d, cmd).canExecute()) return true;
        return false;
    }

    static synchronized void stop() {
        if (proc != null && proc.isAlive()) proc.destroy();
        proc = null;
    }

    private static List<String> mpvArgs(String url, String title, boolean resume) throws Exception {
        File dir = Prefs.dir();
        File conf = new File(dir, "mpv-input.conf");
        if (!conf.isFile() || !new String(Files.readAllBytes(conf.toPath()), StandardCharsets.UTF_8).equals(INPUT_CONF)) {
            Files.write(conf.toPath(), INPUT_CONF.getBytes(StandardCharsets.UTF_8));
        }
        List<String> a = new ArrayList<>();
        a.add("mpv");
        a.add("--fs");
        a.add("--ontop");
        a.add("--force-window=immediate");
        a.add("--keep-open=no");
        a.add("--title=" + title + " – Mediathek Rekorder");
        a.add("--force-media-title=" + title);
        a.add("--input-conf=" + conf.getAbsolutePath());
        a.add("--hwdec=" + Prefs.hwdec());
        if (Prefs.fastOutput()) a.add("--profile=fast");
        a.add("--sub-visibility=no"); // Untertitel zu Beginn aus (wie in der TV-App)
        a.add("--osd-duration=2500");
        a.add("--osd-font-size=40");
        a.add("--ytdl=no");
        a.add("--cache=yes");
        a.add("--demuxer-max-bytes=96MiB");
        a.add("--demuxer-max-back-bytes=32MiB");
        a.add("--network-timeout=30");
        a.add("--msg-level=all=error");
        a.add("--term-osd=no");
        a.add("--watch-later-dir=" + new File(dir, "watch_later").getAbsolutePath());
        if (resume) a.add("--save-position-on-quit");
        else a.add("--no-resume-playback");
        String extra = Prefs.str("mpvOptions", "").trim();
        if (!extra.isEmpty()) for (String x : extra.split("\\s+")) a.add(x);
        a.add("--");
        a.add(url);
        return a;
    }

    /**
     * Sobald das Player-Fenster da ist: Rekorder minimieren und dem Player ausdrücklich den Tastatur-Fokus geben.
     * XFCE verhindert sonst manchmal, dass ein neues Fenster den Fokus bekommt (Fernbedienung ging dann ins Leere).
     */
    private static void focusPlayer(Process p) {
        Thread t = new Thread(() -> {
            String win = null;
            for (int i = 0; i < 50 && p.isAlive() && win == null; i++) {
                win = xdotool("search", "--onlyvisible", "--pid", String.valueOf(p.pid()));
                if (win == null) sleep(300);
            }
            Ui.later(() -> { if (p.isAlive()) App.hideForExternal(); });
            if (win == null) return;
            String id = win.split("\\s+")[0];
            for (int i = 0; i < 3 && p.isAlive(); i++) { // mehrmals: Minimieren des Rekorders kann den Fokus verschieben
                sleep(i == 0 ? 400 : 1200);
                xdotool("windowactivate", id);
                xdotool("windowfocus", id);
            }
        }, "player-focus");
        t.setDaemon(true);
        t.start();
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { }
    }

    /** xdotool aufrufen; Ausgabe (getrimmt) oder null bei Fehler/leer. */
    private static String xdotool(String... args) {
        try {
            List<String> a = new ArrayList<>();
            a.add("xdotool");
            a.addAll(List.of(args));
            Process x = new ProcessBuilder(a).redirectErrorStream(true).start();
            String out = new String(x.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            return x.waitFor() == 0 && !out.isEmpty() ? out : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static void launch(String url, String title, boolean resume) {
        stop();
        boolean vlc = Prefs.player().equals("vlc") && has("vlc");
        if (!vlc && !has("mpv")) {
            if (has("vlc")) vlc = true;
            else {
                Dialogs.message("Kein Player", "Weder mpv noch VLC ist installiert.\n\nsudo apt install mpv");
                return;
            }
        }
        List<String> args;
        try {
            if (vlc) {
                args = new ArrayList<>(List.of("vlc", "--fullscreen", "--video-on-top", "--play-and-exit", "--no-video-title-show",
                        "--meta-title=" + title, url));
            } else {
                args = mpvArgs(url, title, resume);
            }
        } catch (Exception e) {
            Dialogs.message("Wiedergabe nicht möglich", Sftp.explain(e));
            return;
        }
        Process p;
        try {
            ProcessBuilder b = new ProcessBuilder(args).redirectErrorStream(true);
            p = b.start();
        } catch (Exception e) {
            Dialogs.message("Player startet nicht", Sftp.explain(e));
            return;
        }
        synchronized (Player.class) { proc = p; }
        focusPlayer(p);
        long started = System.currentTimeMillis();
        boolean isVlc = vlc;
        new Thread(() -> {
            Deque<String> tail = new ArrayDeque<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) {
                    if (l.isBlank()) continue;
                    tail.addLast(l);
                    if (tail.size() > 12) tail.removeFirst();
                }
            } catch (Exception ignored) { }
            int code;
            try { code = p.waitFor(); } catch (InterruptedException e) { return; }
            boolean failed = !isVlc && code != 0 && code != 4 && System.currentTimeMillis() - started < 60_000;
            String msg = String.join("\n", tail);
            Ui.later(() -> {
                synchronized (Player.class) { if (proc == p) proc = null; }
                App.toFront();
                if (failed) Dialogs.message("Wiedergabe fehlgeschlagen", msg.isEmpty() ? "mpv wurde mit Fehler " + code + " beendet." : msg);
            });
        }, "player-wait").start();
    }
}
