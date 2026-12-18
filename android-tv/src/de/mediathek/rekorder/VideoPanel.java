package de.mediathek.rekorder;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;
import de.mediathek.rekorder.core.Store;

import java.util.ArrayList;
import java.util.List;

/**
 * Video1: laufende Aufnahmen und alle Filme im Aufnahme-Ordner (Netzlaufwerk und lokal, neueste zuerst).
 * Video2: Netzlaufwerk 2 mit Unterordnern (nur Abspielen und Löschen).
 */
final class VideoPanel extends Panel {
    private final boolean two;
    private final List<Object> items = new ArrayList<>();
    private List<Job> jobs = new ArrayList<>();
    private List<Sftp.Video> files = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private final Runnable listener = this::refresh;
    private TextView empty, info;
    private Button setup;
    private ListView list;
    private PlayColumn play;
    private int doneCount = -1, generation;
    private boolean reading;
    private String sub = "";

    VideoPanel(HomeActivity a, boolean two) {
        super(a);
        this.two = two;
    }

    @Override String title() { return two ? "Video2" : "Video1"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        p.setClipChildren(true);
        info = Ui.line(a, 13, Ui.MUTED, false);
        p.addView(info, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        empty = Ui.text(a, "", 16, Ui.MUTED, false);
        p.addView(empty);
        setup = Ui.button(a, two ? "Netzlaufwerk 2 einrichten …" : "Netzlaufwerk einrichten …",
                () -> a.startActivity(new Intent(a, ConfigActivity.class).putExtra(ConfigActivity.DRIVE, two ? 2 : 1)));
        p.addView(setup, Ui.lp(a, -2, -2, 0, 0, 10, 0, 0));
        list = new ListView(a);
        list.setId(View.generateViewId());
        list.setAdapter(adapter);
        list.setSelector(Ui.sel(a));
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(a, 3));
        list.setNextFocusRightId(list.getId());
        play = new PlayColumn(list, () -> play(list.getSelectedItemPosition()));
        list.setOnItemClickListener((l, v, i, id) -> {
            Object o = items.get(i);
            if (o instanceof Sftp.Video && ((Sftp.Video) o).dir) open((Sftp.Video) o);
            else if (play.active()) play(i);
            else if (o instanceof Sftp.Video) menu((Sftp.Video) o);
            else menu((Job) o);
        });
        list.setOnItemLongClickListener((l, v, i, id) -> {
            Object o = items.get(i);
            if (o instanceof Sftp.Video) { if (!((Sftp.Video) o).dir) askDelete((Sftp.Video) o); }
            else askDiscard((Job) o);
            return true;
        });
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) { play.update(); }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
        p.addView(list, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, two ? "OK: Ordner öffnen bzw. Abspielen / Löschen      OK lang: Löschen      ► dann OK: Abspielen      Zurück: Ordner höher"
                : "OK: Abspielen / Löschen · laufende Aufnahme: Pause / Fortsetzen / Abbrechen      ► dann OK: Abspielen", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() {
        if (!two) Jobs.get(a).listen(listener);
        doneCount = -1;
        if (two) { files = new ArrayList<>(); readFolder2(); } else refresh();
        rebuild();
        RecordService.kick(a);
    }

    @Override void hidden() { if (!two) Jobs.get(a).unlisten(listener); }

    @Override void resume() { shown(); }

    @Override void pause() { hidden(); }

    @Override void focus() {
        if (!items.isEmpty()) list.requestFocus();
        else if (setup.getVisibility() == View.VISIBLE) setup.requestFocus();
    }

    @Override boolean back() {
        if (two && !sub.isEmpty()) {
            up();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Netzlaufwerk 2

    private String rel(String name) { return sub.isEmpty() ? name : sub + "/" + name; }

    private void open(Sftp.Video d) {
        if (d.name.equals("..")) up();
        else {
            sub = rel(d.name);
            files = new ArrayList<>();
            readFolder2();
            rebuild();
        }
    }

    private void up() {
        int i = sub.lastIndexOf('/');
        sub = i < 0 ? "" : sub.substring(0, i);
        files = new ArrayList<>();
        readFolder2();
        rebuild();
    }

    private void readFolder2() {
        SftpConfig c = Prefs.config2(a);
        if (!c.isComplete()) {
            info.setText("");
            status("nicht eingerichtet");
            return;
        }
        final int gen = ++generation;
        final String folder = sub;
        String path = folder.isEmpty() ? c.cleanDir() : c.path(folder);
        reading = true;
        status("Lese " + path + " …");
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
            a.runOnUiThread(() -> {
                if (gen != generation || !Ui.alive(a)) return;
                reading = false;
                files = r;
                status(t);
                rebuild();
                list.setSelection(0);
                if (a.inContent() && !items.isEmpty()) list.requestFocus();
            });
        }).start();
    }

    // ------------------------------------------------------------------ Aufnahmen

    private void play(int i) {
        if (i < 0 || i >= items.size()) return;
        Object o = items.get(i);
        if (o instanceof Job) Player.play(a, (Job) o);
        else if (((Sftp.Video) o).dir) open((Sftp.Video) o);
        else if (two) Player.playFile2(a, rel(((Sftp.Video) o).name));
        else Player.playFile(a, ((Sftp.Video) o).name, ((Sftp.Video) o).local);
    }

    private void refresh() {
        List<Job> open = new ArrayList<>();
        int done = 0;
        for (Job j : Jobs.get(a).all()) {
            if (j.state == Job.DONE) done++;
            else open.add(0, j);
        }
        jobs = open;
        if (done != doneCount) {
            doneCount = done;
            readFolder();
        }
        rebuild();
    }

    private void rebuild() {
        if (list == null) return;
        items.clear();
        if (!two) items.addAll(jobs);
        items.addAll(files);
        adapter.notifyDataSetChanged();
        boolean ready = two ? Prefs.has2(a) : Prefs.targetReady(a) || Prefs.localDir().isDirectory();
        setup.setVisibility(ready ? View.GONE : View.VISIBLE);
        if (items.isEmpty()) {
            empty.setText(!ready ? (two ? "Netzlaufwerk 2 ist noch nicht eingerichtet (nur zum Abspielen und Löschen)."
                    : "Das Netzlaufwerk für Aufnahmen ist noch nicht eingerichtet.")
                    : reading ? "Ordner wird gelesen …" : two ? "Keine Filme in diesem Ordner."
                    : "Keine Filme im Ordner. In der Mediathek einen Film suchen, mit OK auswählen und die Qualität bestimmen.");
        }
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        info.setText(two && !sub.isEmpty() ? "Ordner: " + sub : "");
        info.setVisibility(info.length() > 0 ? View.VISIBLE : View.GONE);
    }

    private void readFolder() {
        SftpConfig c = Prefs.config(a);
        boolean net = c.isComplete();
        java.io.File localDir = Prefs.localDir();
        boolean local = Prefs.local(a) || localDir.isDirectory();
        if (!net && !local) {
            status("Netzlaufwerk ist noch nicht eingerichtet (Einstellungen).");
            return;
        }
        final int gen = ++generation;
        reading = true;
        status("Lese " + (net ? c.cleanDir() : "") + (net && local ? " und " : "") + (local ? localDir.getAbsolutePath() : "") + " …");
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
                    parts.add("Lokal: " + count(r.size()));
                } catch (Exception e) {
                    parts.add("Lokal nicht lesbar: " + Sftp.explain(e));
                }
            }
            all.sort((x, y) -> Long.compare(y.mtime, x.mtime));
            final String text = String.join("   ·   ", parts);
            a.runOnUiThread(() -> {
                if (gen != generation || !Ui.alive(a)) return;
                reading = false;
                files = all;
                status(text);
                rebuild();
                if (a.inContent() && !items.isEmpty() && !list.hasFocus()) list.requestFocus();
            });
        }).start();
    }

    private static String count(int n) { return n + (n == 1 ? " Film" : " Filme"); }

    private void menu(Sftp.Video v) {
        String path = rel(v.name);
        Ui.menu(a, v.name, new String[]{"Abspielen", "Löschen …", "Schließen"}, i -> {
            if (i == 0) { if (two) Player.playFile2(a, path); else Player.playFile(a, v.name, v.local); }
            else if (i == 1) askDelete(v);
        });
    }

    private void askDelete(Sftp.Video v) {
        Ui.confirm(a, "Film löschen?", "„" + v.name + "“ (" + Fmt.bytes(v.size) + ") wird endgültig "
                        + (two ? "von Netzlaufwerk 2" : v.local ? "aus dem lokalen Download-Ordner" : "vom Netzlaufwerk") + " gelöscht.",
                "Endgültig löschen", () -> delete(v));
    }

    private void delete(Sftp.Video v) {
        SftpConfig c2 = Prefs.config2(a);
        Store.Opener o = two ? () -> new Store.Net(c2) : Prefs.store(a, v.local);
        String name = two ? rel(v.name) : v.name;
        new Thread(() -> {
            String err = null;
            try (Store s = o.open()) {
                s.delete(name);
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) {
                    Ui.message(a, "Löschen nicht möglich", error);
                    return;
                }
                Toast.makeText(a, "Gelöscht: " + v.name, Toast.LENGTH_SHORT).show();
                List<Sftp.Video> rest = new ArrayList<>(files);
                rest.remove(v);
                files = rest;
                rebuild();
                if (!two) readFolder();
            });
        }).start();
    }

    private void askDiscard(Job j) {
        Ui.confirm(a, "Aufnahme abbrechen?", "„" + j.title + "“ wird abgebrochen und die Teildatei gelöscht.",
                "Abbrechen und löschen", () -> RecordService.discard(a, j));
    }

    private void menu(Job j) {
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (j.state == Job.RUNNING || j.state == Job.WAITING) {
            names.add("Pausieren");
            acts.add(() -> RecordService.pause(a, j));
        }
        if (j.state == Job.PAUSED || j.state == Job.ERROR) {
            names.add("Fortsetzen");
            acts.add(() -> {
                j.message = "";
                j.state = Job.WAITING;
                Jobs.get(a).save();
                Jobs.get(a).notifyChanged();
                RecordService.kick(a);
            });
        }
        if (Player.canPlay(j)) {
            names.add("Abspielen");
            acts.add(() -> Player.play(a, j));
        }
        names.add("Abbrechen und Teildatei löschen …");
        acts.add(() -> askDiscard(j));
        names.add("Schließen");
        acts.add(() -> { });
        Ui.menu(a, j.title, names.toArray(new String[0]), i -> acts.get(i).run());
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
                return size + " · " + String.format(java.util.Locale.GERMAN, "%.1f MB/s", j.speed / 1e6)
                        + (j.total > j.done ? " · noch " + Fmt.eta((j.total - j.done) / j.speed) : "");
        }
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) {
            Object o = items.get(i);
            if (o instanceof Job) return ((Job) o).id;
            Sftp.Video v = (Sftp.Video) o;
            return v.name.hashCode() * 31L + (v.dir ? 9 : v.local ? 8 : 7);
        }
        @Override public boolean hasStableIds() { return true; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = (LinearLayout) v;
            if (r == null) {
                r = Ui.col(a);
                r.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
                LinearLayout h = Ui.row(a);
                h.addView(Ui.line(a, 16, Ui.TEXT, true), Ui.lp(a, 0, -2, 1, 0, 0, 12, 0));
                h.addView(Ui.text(a, "", 16, Ui.ACCENT, true));
                h.addView(PlayColumn.chip(a), Ui.lp(a, 50, 32, 0, 14, 0, 0, 0));
                r.addView(h);
                ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100);
                r.addView(pb, Ui.lp(a, -1, 8, 0, 0, 4, 0, 4));
                r.addView(Ui.line(a, 12, Ui.MUTED, false));
            }
            LinearLayout h = (LinearLayout) r.getChildAt(0);
            TextView title = (TextView) h.getChildAt(0), pct = (TextView) h.getChildAt(1);
            ProgressBar pb = (ProgressBar) r.getChildAt(1);
            TextView s = (TextView) r.getChildAt(2);
            play.paint(r, i);
            Object o = items.get(i);
            if (o instanceof Sftp.Video) {
                Sftp.Video f = (Sftp.Video) o;
                pct.setText("");
                pb.setVisibility(View.GONE);
                if (f.dir) {
                    boolean upv = f.name.equals("..");
                    title.setText(upv ? "↑  Übergeordneter Ordner" : "📁  " + f.name);
                    h.getChildAt(2).setVisibility(View.INVISIBLE);
                    s.setText(upv ? "zurück nach " + (sub.contains("/") ? sub.substring(0, sub.lastIndexOf('/')) : "oben") : "Ordner");
                    s.setTextColor(Ui.MUTED);
                    return r;
                }
                title.setText(two ? f.name.replaceAll("\\.[A-Za-z0-9]{2,4}$", "") : f.name.replaceAll("\\.(mp4|ts|mp3|MP4|TS|MP3)$", ""));
                h.getChildAt(2).setVisibility(View.VISIBLE);
                s.setText((two ? "Netz 2 · " : f.local ? "Lokal · " : "Netz · ") + Fmt.date(f.mtime) + " · " + Fmt.bytes(f.size) + " · " + f.name);
                s.setTextColor(Ui.MUTED);
                return r;
            }
            Job j = (Job) o;
            title.setText(j.title + "  ·  " + j.channel + "  ·  " + j.quality);
            pct.setText(j.percent() + " %");
            h.getChildAt(2).setVisibility(Player.canPlay(j) ? View.VISIBLE : View.INVISIBLE);
            int col = j.state == Job.ERROR ? Ui.BAD : Ui.ACCENT;
            pct.setTextColor(col);
            pb.setVisibility(View.VISIBLE);
            pb.setProgress(j.percent());
            pb.setProgressTintList(ColorStateList.valueOf(col));
            s.setText(describe(j));
            s.setTextColor(j.state == Job.ERROR ? Ui.BAD : Ui.MUTED);
            return r;
        }
    }
}
