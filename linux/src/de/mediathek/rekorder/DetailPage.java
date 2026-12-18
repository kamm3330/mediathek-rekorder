package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Hls;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.awt.Component;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Filmdetails und Auswahl der Qualität. */
final class DetailPage extends App.Page {
    private static class Option {
        String label, url, audioUrl = "", info = "", error;
        boolean hls;
    }

    private final Film film;
    private final Lin options = Lin.col();
    private final Ui.Label target;
    private final Ui.Field name;
    private final Ui.Button back, watch;
    private final Ui.TextBox desc;

    DetailPage(Film f) {
        film = f;
        Lin body = Lin.row();
        Lin left = Lin.col();
        left.add(new Ui.Label(film.title, 26, Ui.TEXT, true).lines(2), -1, 76);
        left.add(new Ui.Label(FilmList.meta(film, " · "), 15, Ui.ACCENT, false), -1, -2, 0, 0, 8, 0, 12);
        desc = new Ui.TextBox(17, Ui.MUTED);
        desc.setText(film.description.isEmpty() ? "(keine Beschreibung)" : film.description);
        left.add(desc, -1, 0, 1, 0, 0, 0, 10);
        left.add(new Ui.Label(Prefs.local() ? "Dateiname (lokal)" : "Dateiname auf dem Netzlaufwerk", 14, Ui.MUTED, false), -1, -2);
        name = new Ui.Field("Dateiname", false);
        name.title = "Dateiname";
        name.setValue(Fmt.fileName(film.title));
        left.add(name, -1, -2, 0, 0, 2, 0, 8);
        target = new Ui.Label("", 14, Ui.MUTED, false);
        left.add(target, -1, -2);
        body.add(left, 0, -1, 1.25f, 0, 0, 28, 0);

        Lin right = Lin.col();
        right.add(new Ui.Label("Qualität wählen und speichern", 18, Ui.TEXT, true), -1, -2, 0, 4, 0, 0, 10);
        right.add(options, -1, 0, 1, 6, 0, 6, 0);
        Lin bottom = Lin.row();
        watch = new Ui.Button("", this::toggleWatch);
        bottom.add(watch, 0, -2, 1, 0, 0, 10, 0);
        back = new Ui.Button("Zurück zur Liste", () -> App.pop(this));
        bottom.add(back, 0, -2, 1, 0, 0, 0, 0);
        right.add(bottom, -1, -2, 0, 6, 10, 6, 0);
        body.add(right, 0, -1, 1, 0, 0, 0, 0);
        add(body, -1, 0, 1, 0, 0, 0, 0);
        add(new Ui.Label("OK auf einer Qualität: Speichern      Bild↑ / Bild↓: Beschreibung blättern      Zurück: zur Liste", 13, Ui.MUTED, false),
                -1, -2, 0, 0, 6, 0, 0);
        showWatch();
        options.add(new Ui.Label("Verfügbare Streams werden geprüft …", 16, Ui.MUTED, false), -1, -2);
        new Thread(() -> {
            List<Option> o = probe();
            Ui.later(() -> { if (alive) show(o); });
        }).start();
    }

    @Override Component firstFocus() { return back; }

    private void showWatch() { watch.setText(Merkliste.contains(film) ? "★ Gemerkt – entfernen" : "☆ Merken"); }

    private void toggleWatch() {
        boolean on = Merkliste.toggle(film);
        App.toast(on ? "★ Auf die Merkliste gesetzt" : "Von der Merkliste entfernt");
        showWatch();
    }

    @Override boolean key(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_PAGE_DOWN) { desc.scrollBy(4); return true; }
        if (e.getKeyCode() == KeyEvent.VK_PAGE_UP) { desc.scrollBy(-4); return true; }
        return false;
    }

    @Override void shown() {
        if (Prefs.local()) {
            File dir = Prefs.localDir();
            dir.mkdirs();
            long free = dir.getUsableSpace();
            target.setText("Ziel: Lokal " + dir.getAbsolutePath() + (free > 0 ? "  –  " + Fmt.bytes(free) + " frei" : ""));
            return;
        }
        SftpConfig c = Prefs.config();
        target.setText(c.isComplete() ? "Ziel: " + c.display() : "Ziel: noch nicht eingerichtet");
        if (!c.isComplete()) return;
        new Thread(() -> {
            String x;
            try (Sftp s = Sftp.open(c)) {
                long f = s.free(c.cleanDir());
                x = !s.isDir(c.cleanDir()) ? "  –  Ordner nicht vorhanden!" : f < 0 ? "" : "  –  " + Fmt.bytes(f) + " frei";
            } catch (Exception e) {
                x = "  –  " + Sftp.explain(e);
            }
            String y = x;
            Ui.later(() -> target.setText("Ziel: " + c.display() + y));
        }).start();
    }

    private List<Option> probe() {
        List<Option> r = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        probe(r, seen, "HD", film.urlHd);
        probe(r, seen, "Standard (vorgegeben)", film.urlStd);
        probe(r, seen, "Niedrig", film.urlLow);
        return r;
    }

    private void probe(List<Option> r, Set<String> seen, String label, String url) {
        if (url == null || url.isEmpty() || !seen.add(url)) return;
        Option o = new Option();
        o.label = label;
        o.url = url;
        o.hls = url.split("[?#]")[0].toLowerCase(Locale.ROOT).endsWith(".m3u8");
        try {
            if (!o.hls) {
                long s = Http.size(url);
                String path = url.split("[?#]")[0].toLowerCase(Locale.ROOT);
                o.info = (path.endsWith(".mp3") ? "MP3" : path.endsWith(".m4a") || path.endsWith(".aac") ? "Audio" : "MP4")
                        + (s > 0 ? " · " + Fmt.bytes(s) : "");
                r.add(o);
                return;
            }
            Hls.Playlist p = Hls.load(url);
            if (p.media != null) {
                o.info = "HLS-Stream";
                r.add(o);
                return;
            }
            for (Hls.Variant v : p.variants) {
                if (!seen.add(v.url)) continue;
                Option x = new Option();
                x.hls = true;
                x.url = v.url;
                x.audioUrl = v.audioUrl;
                String q = v.height >= 720 ? "HD" : v.height >= 432 ? "Standard" : "Niedrig";
                x.label = v.height > 0 ? q + " " + v.height + "p" + (v.isHevc() ? " (H.265)" : "") : label;
                long est = v.bandwidth * film.duration / 8;
                x.info = "HLS-Stream" + (est > 0 ? " · ca. " + Fmt.bytes(est) : "");
                r.add(x);
            }
        } catch (Exception e) {
            o.error = Sftp.explain(e);
            r.add(o);
        }
    }

    private void show(List<Option> list) {
        options.removeAll();
        Ui.Button first = null;
        for (Option o : list) {
            Ui.Button b = new Ui.Button(o.label + "\n" + (o.error != null ? o.error : o.info), () -> start(o));
            b.multiLine = true;
            b.leftAlign = true;
            b.setEnabled(o.error == null);
            options.add(b, -1, -2, 0, 0, 3, 0, 5);
            if (first == null && o.error == null) first = b;
        }
        if (list.isEmpty()) options.add(new Ui.Label("Kein Stream verfügbar.", 16, Ui.BAD, false), -1, -2);
        options.revalidate();
        options.repaint();
        if (first != null && back.isFocusOwner()) first.requestFocusInWindow();
    }

    private void start(Option o) {
        if (!Prefs.targetReady()) {
            Dialogs.ask("Netzlaufwerk fehlt", "Bitte zuerst das SFTP-Netzlaufwerk einrichten.", new String[]{"Einrichten", "Abbrechen"},
                    new Runnable[]{() -> App.push(new ConfigPage(false)), null}, 0);
            return;
        }
        for (Job x : Jobs.all()) {
            if (x.url.equals(o.url) && x.state != Job.DONE) {
                Dialogs.message("Schon in der Liste", "Dieser Film ist bereits unter „Aufnahmen“ eingetragen.");
                return;
            }
        }
        Job j = new Job();
        j.title = film.title;
        j.channel = film.channel;
        j.quality = o.label;
        j.url = o.url;
        j.audioUrl = o.audioUrl;
        j.hls = o.hls;
        j.local = Prefs.local();
        j.baseName = Fmt.fileName(name.value());
        Jobs.add(j);
        Jobs.save();
        Recorder.kick();
        Dialogs.Overlay d = Dialogs.ask("Aufnahme gestartet", "„" + film.title + "“ wird " + (j.local ? "lokal in " + Prefs.localDir() : "direkt auf dem Netzlaufwerk")
                        + " gespeichert.\nDu kannst weitersuchen – die Übertragung läuft im Hintergrund weiter.",
                new String[]{"Weitersuchen", "Aufnahmen anzeigen"},
                new Runnable[]{() -> App.pop(this), () -> {
                    App.pop(this);
                    App.push(new DownloadsPage());
                }}, 0);
        d.onCancel = () -> App.pop(this);
    }
}
