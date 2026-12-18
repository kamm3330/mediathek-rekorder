package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;
import de.mediathek.rekorder.core.Store;

import java.awt.Color;
import java.awt.Component;
import java.awt.FontMetrics;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Oben laufende/wartende Aufnahmen, darunter alle Filme im Aufnahme-Ordner – Netzlaufwerk und lokal (neueste zuerst).
 * Ist Netzlaufwerk 2 eingerichtet, kann ganz oben darauf umgeschaltet werden (Ordner durchsuchen, abspielen, löschen).
 */
final class DownloadsPage extends App.Page {
    private static final String HINT_REC = "OK: Abspielen / Löschen · bei laufender Aufnahme: Pause / Fortsetzen / Abbrechen      ► dann OK (oder P): Abspielen      Zurück: zur Suche";
    private static final String HINT_TWO = "OK: Ordner öffnen bzw. Abspielen / Löschen      OK lang: Löschen      ► dann OK: Abspielen      Zurück: Ordner höher";

    private List<Job> jobs = new ArrayList<>();
    private List<Sftp.Video> files = new ArrayList<>();
    private List<Sftp.Video> files2 = new ArrayList<>();
    private final Runnable listener = this::refresh;
    private final Ui.Label info, hint;
    private final Ui.TvList<Object> list;
    private final Lin tabs;
    private final Ui.Button tabRec, tabTwo;
    private int doneCount = -1, generation;
    private boolean reading, showTwo;
    private String sub = "";

    DownloadsPage() {
        title("Aufnahmen");
        tabs = Lin.row();
        tabRec = new Ui.Button("", () -> setMode(false));
        tabs.add(tabRec, -2, -2, 0, 0, 0, 10, 0);
        tabTwo = new Ui.Button("", () -> setMode(true));
        tabs.add(tabTwo, -2, -2);
        add(tabs, -1, -2, 0, 0, 0, 0, 8);
        info = new Ui.Label("", 15, Ui.MUTED, false);
        add(info, -1, -2, 0, 0, 0, 0, 6);
        list = new Ui.TvList<>(70, 4, this::paintRow);
        list.playColumn = true;
        list.onOk = i -> {
            Object o = list.items.get(i);
            if (o instanceof Sftp.Video && ((Sftp.Video) o).dir) open((Sftp.Video) o);
            else if (o instanceof Sftp.Video) menu((Sftp.Video) o);
            else menu((Job) o);
        };
        list.onPlay = this::play;
        list.onLong = i -> {
            Object o = list.items.get(i);
            if (o instanceof Sftp.Video) { if (!((Sftp.Video) o).dir) askDelete((Sftp.Video) o); }
            else askDiscard((Job) o);
        };
        add(list, -1, 0, 1, 0, 0, 0, 0);
        hint = new Ui.Label(HINT_REC, 14, Ui.MUTED, false);
        add(hint, -1, -2, 0, 0, 8, 0, 0);
    }

    @Override Component firstFocus() { return list; }

    private void paintRow(java.awt.Graphics2D g, Object o, int i, int w, int h, boolean sel, boolean foc) {
        int x = Ui.dp(16), right = w - list.reserved() - Ui.dp(12);
        if (o instanceof Sftp.Video) {
            Sftp.Video f = (Sftp.Video) o;
            if (f.dir) {
                boolean up = f.name.equals("..");
                Ui.draw(g, up ? "↑  Übergeordneter Ordner" : "▸  " + f.name + "/", 18, true, Ui.TEXT, x, Ui.dp(10), right - x);
                Ui.draw(g, up ? "zurück nach " + (sub.contains("/") ? sub.substring(0, sub.lastIndexOf('/')) : "oben") : "Ordner",
                        14, false, Ui.MUTED, x, Ui.dp(40), right - x);
                return;
            }
            String t = showTwo ? f.name.replaceAll("\\.[A-Za-z0-9]{2,4}$", "") : f.name.replaceAll("\\.(mp4|ts|mp3|MP4|TS|MP3)$", "");
            Ui.draw(g, t, 18, true, Ui.TEXT, x, Ui.dp(10), right - x);
            Ui.draw(g, (showTwo ? "Netz 2 · " : f.local ? "Lokal · " : "Netz · ") + Fmt.date(f.mtime) + " · " + Fmt.bytes(f.size) + " · " + f.name,
                    14, false, Ui.MUTED, x, Ui.dp(40), right - x);
            return;
        }
        Job j = (Job) o;
        Color col = j.state == Job.ERROR ? Ui.BAD : Ui.ACCENT;
        String pct = j.percent() + " %";
        g.setFont(Ui.font(18, true));
        FontMetrics fm = g.getFontMetrics();
        int pw = fm.stringWidth(pct);
        Ui.draw(g, pct, 18, true, col, right - pw, Ui.dp(6), pw + 2);
        Ui.draw(g, j.title + "  ·  " + j.channel + "  ·  " + j.quality, 18, true, Ui.TEXT, x, Ui.dp(6), right - pw - x - Ui.dp(12));
        int bw = right - x, by = Ui.dp(36);
        Ui.round(g, new Color(0x33FFFFFF, true), x, by, bw, Ui.dp(6), 3);
        Ui.round(g, col, x, by, bw * Math.max(0, Math.min(100, j.percent())) / 100, Ui.dp(6), 3);
        Ui.draw(g, describe(j), 14, false, j.state == Job.ERROR ? Ui.BAD : Ui.MUTED, x, Ui.dp(46), right - x);
    }

    // ------------------------------------------------------------------ Netzlaufwerk 2

    private void showTabs() {
        boolean has = Prefs.has2();
        if (!has) showTwo = false;
        tabs.setVisible(has);
        tabRec.setText((showTwo ? "" : "● ") + "Aufnahmen");
        tabTwo.setText((showTwo ? "● " : "") + "Netzlaufwerk 2 · " + Prefs.name2(Prefs.config2()));
        hint.setText(showTwo ? HINT_TWO : HINT_REC);
        revalidate();
    }

    private void setMode(boolean two) {
        if (two == showTwo) { list.requestFocusInWindow(); return; }
        showTwo = two;
        sub = "";
        files2 = new ArrayList<>();
        showTabs();
        if (two) readFolder2();
        else { doneCount = -1; refresh(); }
        rebuild(0);
        list.requestFocusInWindow();
    }

    private String rel(String name) { return sub.isEmpty() ? name : sub + "/" + name; }

    private void open(Sftp.Video d) {
        if (d.name.equals("..")) up();
        else {
            sub = rel(d.name);
            files2 = new ArrayList<>();
            readFolder2();
            rebuild(0);
        }
    }

    private void up() {
        int i = sub.lastIndexOf('/');
        sub = i < 0 ? "" : sub.substring(0, i);
        files2 = new ArrayList<>();
        readFolder2();
        rebuild(0);
    }

    @Override boolean back() {
        if (showTwo && !sub.isEmpty()) { up(); return true; }
        return false;
    }

    private void readFolder2() {
        SftpConfig c = Prefs.config2();
        if (!c.isComplete()) return;
        final int gen = ++generation;
        final String folder = sub;
        String path = folder.isEmpty() ? c.cleanDir() : c.path(folder);
        reading = true;
        info.setText("Lese " + path + " …");
        new Thread(() -> {
            List<Sftp.Video> r = new ArrayList<>();
            String text;
            try (Sftp s = Sftp.open(c)) {
                List<Sftp.Video> all = s.media(path);
                int dirs = 0;
                for (Sftp.Video v : all) if (v.dir) dirs++;
                if (!folder.isEmpty()) {
                    Sftp.Video upv = new Sftp.Video();
                    upv.name = "..";
                    upv.dir = true;
                    r.add(upv);
                }
                r.addAll(all);
                text = c.host + ":" + path + "   ·   " + count(all.size() - dirs) + (dirs > 0 ? ", " + dirs + " Ordner" : "");
            } catch (Exception e) {
                text = "Netzlaufwerk 2 nicht lesbar: " + Sftp.explain(e);
            }
            final String t = text;
            Ui.later(() -> {
                if (gen != generation || !alive || !showTwo) return;
                reading = false;
                files2 = r;
                info.setText(t);
                rebuild(0);
            });
        }).start();
    }

    @Override void shown() {
        Jobs.listen(listener);
        showTabs();
        doneCount = -1;
        refresh();
        if (showTwo) readFolder2();
        Recorder.kick();
    }

    @Override void hidden() { Jobs.unlisten(listener); }

    private void play(int i) {
        if (i < 0 || i >= list.items.size()) return;
        Object o = list.items.get(i);
        if (o instanceof Job) Player.play((Job) o);
        else if (((Sftp.Video) o).dir) open((Sftp.Video) o);
        else if (showTwo) Player.playFile2(rel(((Sftp.Video) o).name));
        else Player.playFile(((Sftp.Video) o).name, ((Sftp.Video) o).local);
    }

    private void refresh() {
        List<Job> open = new ArrayList<>();
        int done = 0;
        for (Job j : Jobs.all()) {
            if (j.state == Job.DONE) done++;
            else open.add(0, j);
        }
        jobs = open;
        if (done != doneCount && !showTwo) {
            doneCount = done;
            readFolder();
        }
        rebuild(-1);
    }

    /** Liste neu füllen; sel < 0 = Auswahl behalten. */
    private void rebuild(int sel) {
        Object keep = list.sel();
        List<Object> items = new ArrayList<>();
        if (showTwo) items.addAll(files2);
        else {
            items.addAll(jobs);
            items.addAll(files);
        }
        int s = sel >= 0 ? sel : Math.max(0, list.selected);
        if (sel < 0 && keep != null) {
            for (int i = 0; i < items.size(); i++) {
                Object o = items.get(i);
                if (o == keep || (o instanceof Sftp.Video && keep instanceof Sftp.Video
                        && ((Sftp.Video) o).name.equals(((Sftp.Video) keep).name) && ((Sftp.Video) o).local == ((Sftp.Video) keep).local)) {
                    s = i;
                    break;
                }
            }
        }
        int first = list.first;
        list.setItems(items, s);
        if (sel < 0) { list.first = first; list.changed(); }
        list.empty = reading ? "Ordner wird gelesen …" : showTwo ? "Keine Filme in diesem Ordner."
                : "Keine Filme im Ordner. Suche einen Film, wähle ihn mit OK aus und bestimme die Qualität.";
        list.repaint();
    }

    private void readFolder() {
        SftpConfig c = Prefs.config();
        boolean net = c.isComplete();
        File localDir = Prefs.localDir();
        boolean local = Prefs.local() || localDir.isDirectory();
        if (!net && !local) {
            info.setText("Netzlaufwerk ist noch nicht eingerichtet (Einstellungen).");
            return;
        }
        final int gen = ++generation;
        reading = true;
        info.setText("Lese " + (net ? c.cleanDir() : "") + (net && local ? " und " : "") + (local ? localDir.getAbsolutePath() : "") + " …");
        new Thread(() -> {
            List<Sftp.Video> all = new ArrayList<>();
            List<String> parts = new ArrayList<>();
            if (net) {
                try (Sftp s = Sftp.open(c)) {
                    List<Sftp.Video> r = s.videos(c.cleanDir());
                    all.addAll(r);
                    parts.add("Netz " + c.cleanDir() + ": " + count(r.size()));
                } catch (Exception e) {
                    parts.add("Netz nicht lesbar: " + Sftp.explain(e));
                }
            }
            if (local) {
                try {
                    List<Sftp.Video> r = new Store.Local(localDir).videos();
                    all.addAll(r);
                    parts.add("Lokal " + localDir.getAbsolutePath() + ": " + count(r.size()));
                } catch (Exception e) {
                    parts.add("Lokal nicht lesbar: " + Sftp.explain(e));
                }
            }
            all.sort((x, y) -> Long.compare(y.mtime, x.mtime));
            final String text = String.join("   ·   ", parts);
            Ui.later(() -> {
                if (gen != generation || !alive || showTwo) return;
                reading = false;
                files = all;
                info.setText(text);
                rebuild(-1);
            });
        }).start();
    }

    private static String count(int n) { return n + (n == 1 ? " Film" : " Filme"); }

    private void menu(Sftp.Video v) {
        boolean two = showTwo;
        String path = rel(v.name);
        Dialogs.menu(v.name, new String[]{"Abspielen", "Löschen …", "Schließen"}, i -> {
            if (i == 0) { if (two) Player.playFile2(path); else Player.playFile(v.name, v.local); }
            else if (i == 1) askDelete(v);
        });
    }

    private void askDelete(Sftp.Video v) {
        Dialogs.confirm("Film löschen?", "„" + v.name + "“ (" + Fmt.bytes(v.size) + ") wird endgültig "
                        + (showTwo ? "von Netzlaufwerk 2" : v.local ? "aus dem lokalen Ordner" : "vom Netzlaufwerk") + " gelöscht.",
                "Endgültig löschen", () -> delete(v));
    }

    private void delete(Sftp.Video v) {
        boolean two = showTwo;
        SftpConfig c2 = Prefs.config2();
        Store.Opener o = two ? () -> new Store.Net(c2) : Prefs.store(v.local);
        String name = two ? rel(v.name) : v.name;
        new Thread(() -> {
            String err = null;
            try (Store s = o.open()) {
                s.delete(name);
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final String error = err;
            Ui.later(() -> {
                if (!alive) return;
                if (error != null) {
                    Dialogs.message("Löschen nicht möglich", error);
                    return;
                }
                App.toast("Gelöscht: " + v.name);
                if (two != showTwo) return;
                if (two) {
                    files2 = new ArrayList<>(files2);
                    files2.remove(v);
                    rebuild(-1);
                    return;
                }
                files = new ArrayList<>(files);
                files.remove(v);
                rebuild(-1);
                readFolder();
            });
        }).start();
    }

    private void askDiscard(Job j) {
        Dialogs.confirm("Aufnahme abbrechen?", "„" + j.title + "“ wird abgebrochen und die Teildatei gelöscht.",
                "Abbrechen und löschen", () -> Recorder.discard(j));
    }

    private void menu(Job j) {
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (j.state == Job.RUNNING || j.state == Job.WAITING) {
            names.add("Pausieren");
            acts.add(() -> Recorder.pause(j));
        }
        if (j.state == Job.PAUSED || j.state == Job.ERROR) {
            names.add("Fortsetzen");
            acts.add(() -> {
                j.message = "";
                j.state = Job.WAITING;
                Jobs.save();
                Jobs.notifyChanged();
                Recorder.kick();
            });
        }
        if (Player.canPlay(j)) {
            names.add("Abspielen");
            acts.add(() -> Player.play(j));
        }
        names.add("Abbrechen und Teildatei löschen …");
        acts.add(() -> askDiscard(j));
        names.add("Schließen");
        acts.add(() -> { });
        Dialogs.actions(j.title, names, acts);
    }

    static String describe(Job j) {
        String size = j.total > 0 ? Fmt.bytes(j.done) + " von " + (j.hls ? "ca. " : "") + Fmt.bytes(j.total) : Fmt.bytes(j.done);
        switch (j.state) {
            case Job.WAITING: return "Wartet" + (j.done > 0 ? " · " + size : "");
            case Job.PAUSED: return "Pausiert · " + size;
            case Job.DONE: return "Fertig · " + Fmt.bytes(j.done) + " · " + j.remoteName + (j.message.isEmpty() ? "" : " · " + j.message);
            case Job.ERROR: return "Fehler: " + j.message;
            default:
                if (!j.message.isEmpty()) return j.message;
                if (j.speed <= 0) return "Verbinde … " + (j.done > 0 ? size : "");
                return size + " · " + String.format(Locale.GERMAN, "%.1f MB/s", j.speed / 1e6)
                        + (j.total > j.done ? " · noch " + Fmt.eta((j.total - j.done) / j.speed) : "");
        }
    }
}
