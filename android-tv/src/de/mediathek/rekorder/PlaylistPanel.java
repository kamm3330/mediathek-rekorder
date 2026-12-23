package de.mediathek.rekorder;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Playlist;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Playlist: links die Playlisten des eingestellten Ordners (1/3), rechts der Inhalt (2/3). */
final class PlaylistPanel extends Panel {
    /** Zeile links. */
    private static final class Row {
        final String name, path;
        final int kind;
        Row(String name, String path, int kind) { this.name = name; this.path = path; this.kind = kind; }
    }

    private static final int UP = 0, DIR = 1, FILES = 2, LIST = 3;

    private final List<Row> rows = new ArrayList<>();
    private final List<Playlist.Item> items = new ArrayList<>();
    private final Rows left = new Rows();
    private final Items right = new Items();
    private ListView lists, content;
    private TextView crumb, head, note;
    private Button setup;
    private LinearLayout body;

    /** Ein Thread, eine Verbindung: SFTP-Kanäle sind nicht für mehrere Threads gedacht. */
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> new Thread(r, "playlist"));
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Sftp conn;
    private String loadedFor = "", dir = "";
    private Playlist.Listing listing;
    private int dirGen;
    private volatile int itemGen;
    private Runnable pending;
    /** Quelle des rechts gezeigten Inhalts. */
    private String shown = "";
    private boolean jump;

    PlaylistPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Playlist"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        p.setClipChildren(true);
        crumb = Ui.line(a, 13, Ui.MUTED, false);
        crumb.setEllipsize(android.text.TextUtils.TruncateAt.START);
        p.addView(crumb, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        setup = Ui.button(a, "Playlist-Ordner einrichten …",
                () -> a.startActivity(new Intent(a, ConfigActivity.class).putExtra(ConfigActivity.DRIVE, 4)));
        p.addView(setup, Ui.lp(a, -2, -2, 0, 0, 10, 0, 0));

        body = Ui.row(a);
        body.setClipChildren(true);
        lists = list(left);
        lists.setOnItemClickListener((l, v, i, id) -> openRow(i));
        lists.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) { schedule(i); }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
        body.addView(lists, Ui.lp(a, 0, -1, 1, 0, 0, 14, 0));
        LinearLayout r = Ui.col(a);
        r.setBackground(Ui.shape(a, Ui.PANEL, 0));
        r.setClipChildren(true);
        r.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        head = Ui.line(a, 17, Ui.TEXT, true);
        r.addView(head, Ui.lp(a, -1, -2, 0, 4, 0, 0, 6));
        note = Ui.text(a, "", 15, Ui.MUTED, false);
        r.addView(note, Ui.lp(a, -1, -2, 0, 4, 0, 0, 0));
        content = list(right);
        content.setOnItemClickListener((l, v, i, id) -> play(i));
        r.addView(content, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        body.addView(r, Ui.lp(a, 0, -1, 2, 0, 0, 0, 0));
        lists.setNextFocusRightId(content.getId());
        content.setNextFocusLeftId(lists.getId());
        content.setNextFocusRightId(content.getId());
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK / ►: in die Playlist      Titel: OK spielt ab hier weiter      Zurück: Ordner höher      "
                + "Im Player: Kanal ▲▼ nächster / voriger Titel, ▼ Menü", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    private ListView list(BaseAdapter ad) {
        ListView l = new ListView(a);
        l.setId(View.generateViewId());
        l.setAdapter(ad);
        l.setSelector(Ui.sel(a));
        l.setDivider(null);
        l.setDividerHeight(Ui.dp(a, 2));
        l.setVerticalFadingEdgeEnabled(true);
        return l;
    }

    // ------------------------------------------------------------------ Ordner

    private static String id(SftpConfig c) { return c.user + "@" + c.host + ":" + c.port + c.cleanDir() + "|" + c.pass.hashCode(); }

    @Override void shown() {
        boolean ready = Prefs.hasLists(a), inside = a.inContent();
        if (ready && setup.hasFocus()) { // gerade eingerichtet: Fokus in die Liste mitnehmen, sonst springt er in die Leiste
            rows.clear();
            rows.add(new Row("Lädt …", Prefs.configLists(a).cleanDir(), DIR));
            left.notifyDataSetChanged();
            body.setVisibility(View.VISIBLE);
            lists.requestFocus();
        }
        setup.setVisibility(ready ? View.GONE : View.VISIBLE);
        body.setVisibility(ready ? View.VISIBLE : View.GONE);
        if (!ready) {
            if (inside) setup.requestFocus();
            loadedFor = "";
            crumb.setText("Noch kein Ordner mit Playlisten eingestellt (SFTP/SSHFS).");
            status("");
            return;
        }
        SftpConfig c = Prefs.configLists(a);
        if (!id(c).equals(loadedFor)) {
            loadedFor = id(c);
            io.execute(this::disconnect);
            load(c.cleanDir(), null);
        } else {
            PlayQueue q = PlayQueue.current; // zurück vom Player: auf dem zuletzt gespielten Titel stehen
            if (q != null && q.source.equals(shown) && q.pos < items.size()) content.setSelection(q.pos);
        }
    }

    @Override void resume() { shown(); }

    @Override void hidden() { io.execute(this::disconnect); }

    @Override void pause() { io.execute(this::disconnect); }

    @Override void focus() { if (body.getVisibility() == View.VISIBLE) lists.requestFocus(); else setup.requestFocus(); }

    private void disconnect() {
        if (conn != null) conn.close();
        conn = null;
    }

    private interface Job<T> { T run(Sftp s) throws Exception; }

    private <T> T with(Job<T> job) throws Exception {
        boolean reused = conn != null && conn.session.isConnected();
        if (!reused) {
            disconnect();
            conn = Sftp.open(Prefs.configLists(a));
        }
        try {
            return job.run(conn);
        } catch (Exception e) {
            if (!reused || Sftp.isFatal(e)) throw e;
            disconnect(); // Verbindung war abgelaufen
            conn = Sftp.open(Prefs.configLists(a));
            return job.run(conn);
        }
    }

    /** select: Pfad, der danach gewählt sein soll (beim Zurückgehen der Unterordner). */
    private void load(String path, String select) {
        final int my = ++dirGen;
        itemGen++;
        if (pending != null) ui.removeCallbacks(pending);
        status("Lädt …");
        crumb.setText(path);
        io.execute(() -> {
            Playlist.Listing l = null;
            String err = null;
            try { l = with(s -> Playlist.list(s, path)); } catch (Exception e) { err = Sftp.explain(e); }
            final Playlist.Listing res = l;
            final String error = err;
            ui.post(() -> {
                if (my != dirGen || !Ui.alive(a)) return;
                if (res == null) {
                    loadedFor = ""; // beim nächsten Öffnen erneut versuchen
                    rows.clear();
                    rows.add(new Row("↻ Erneut versuchen", path, DIR));
                    left.notifyDataSetChanged();
                    content("", "Ordner nicht lesbar", new ArrayList<>(), error);
                    status("Fehler");
                    return;
                }
                dir = path;
                listing = res;
                rows.clear();
                if (!path.equals(Prefs.configLists(a).cleanDir())) rows.add(new Row("Übergeordneter Ordner", parent(path), UP));
                for (Playlist.Entry e : res.lists) rows.add(new Row(e.name, e.path, LIST));
                if (!res.media.isEmpty()) rows.add(new Row("Alle Titel im Ordner", path, FILES));
                for (Playlist.Entry e : res.dirs) rows.add(new Row(e.name, e.path, DIR));
                boolean had = a.inContent() && visible();
                left.notifyDataSetChanged();
                int sel = 0;
                for (int i = 0; i < rows.size(); i++) if (rows.get(i).path.equals(select)) sel = i;
                if (select == null && rows.size() > 1 && rows.get(0).kind == UP) sel = 1;
                if (rows.isEmpty()) {
                    rows.add(new Row("↻ Neu laden", path, DIR));
                    content("", "Keine Playlisten", new ArrayList<>(), "In diesem Ordner liegen keine Playlisten (m3u, m3u8, pls, xspf, asx, wpl) und keine Musik oder Videos.");
                }
                lists.setSelection(sel);
                if (had) lists.requestFocus();
                int n = res.lists.size();
                status(n + (n == 1 ? " Playlist" : " Playlisten") + " · " + path);
                schedule(sel);
            });
        });
    }

    private static String parent(String d) {
        int i = d.lastIndexOf('/');
        return i <= 0 ? "/" : d.substring(0, i);
    }

    private void openRow(int i) {
        if (i < 0 || i >= rows.size()) return;
        Row r = rows.get(i);
        if (r.kind == DIR) load(r.path, null);
        else if (r.kind == UP) load(r.path, dir);
        else if (key(r).equals(shown) && !items.isEmpty()) content.requestFocus();
        else { jump = true; loadItems(i); }
    }

    // ------------------------------------------------------------------ Inhalt

    private static String key(Row r) { return (r.kind == FILES ? "*" : "") + r.path; }

    /** Erst laden, wenn die Auswahl kurz stehen bleibt. */
    private void schedule(int i) {
        if (pending != null) ui.removeCallbacks(pending);
        if (i < 0 || i >= rows.size()) return;
        jump = false;
        pending = () -> loadItems(i);
        ui.postDelayed(pending, 200);
    }

    private void loadItems(int i) {
        if (pending != null) ui.removeCallbacks(pending);
        if (i >= rows.size()) return;
        Row r = rows.get(i);
        if (r.kind == UP || r.kind == DIR) {
            itemGen++;
            if (!rows.get(0).name.startsWith("↻") && !rows.get(0).name.startsWith("Lädt")) content("", r.kind == UP ? "" : r.name, new ArrayList<>(), "Ordner · OK: öffnen");
            return;
        }
        if (key(r).equals(shown)) return;
        final int my = ++itemGen;
        if (r.kind == FILES) {
            content(key(r), "Alle Titel im Ordner", Playlist.files(listing), null);
            return;
        }
        content("", r.name, new ArrayList<>(), "Lädt …");
        io.execute(() -> {
            if (my != itemGen) return; // schon weitergeblättert
            List<Playlist.Item> l = new ArrayList<>();
            String err = null;
            try { l = with(s -> Playlist.read(s, r.path)); } catch (Exception e) { err = Sftp.explain(e); }
            final List<Playlist.Item> res = l;
            final String error = err != null ? err : l.isEmpty() ? "Die Playlist ist leer." : null;
            ui.post(() -> { if (my == itemGen && Ui.alive(a)) content(error == null ? key(r) : "", r.name, res, error); });
        });
    }

    private void content(String source, String title, List<Playlist.Item> l, String msg) {
        shown = source;
        items.clear();
        items.addAll(l);
        right.notifyDataSetChanged();
        head.setText(l.isEmpty() ? title : title + "  ·  " + l.size() + " Titel");
        note.setText(msg == null ? "" : msg);
        note.setVisibility(msg == null ? View.GONE : View.VISIBLE);
        if (l.isEmpty()) return;
        PlayQueue q = PlayQueue.current;
        content.setSelection(q != null && q.source.equals(source) && q.pos < l.size() ? q.pos : 0);
        if (jump && lists.hasFocus()) content.requestFocus();
        jump = false;
    }

    private void play(int i) {
        if (i < 0 || i >= items.size()) return;
        PlayQueue.current = new PlayQueue(shown, dir, items, i, Prefs.listShuffle(a));
        PlayerActivity.startQueue(a);
    }

    // ------------------------------------------------------------------ Tasten

    @Override boolean back() {
        if (body.getVisibility() != View.VISIBLE) return false;
        if (content.hasFocus()) {
            lists.requestFocus();
            return true;
        }
        if (!dir.isEmpty() && !dir.equals(Prefs.configLists(a).cleanDir())) {
            load(parent(dir), dir);
            return true;
        }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        ListView l = content.hasFocus() ? content : lists.hasFocus() ? lists : null;
        if (l == null || l.getCount() == 0) return false;
        int s = l.getSelectedItemPosition();
        if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) l.setSelection(Math.min(l.getCount() - 1, s + 8));
        else if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) l.setSelection(Math.max(0, s - 8));
        else return false;
        return true;
    }

    // ------------------------------------------------------------------ Zeilen

    private LinearLayout row(boolean length) {
        LinearLayout r = Ui.row(a);
        r.setPadding(Ui.dp(a, 6), Ui.dp(a, 7), Ui.dp(a, 12), Ui.dp(a, 7));
        TextView icon = Ui.line(a, 14, Ui.MUTED, false);
        icon.setGravity(Gravity.CENTER);
        r.addView(icon, Ui.lp(a, length ? 44 : 26, -2, 0, 0, 0, 6, 0));
        TextView t = Ui.text(a, "", 16, Ui.TEXT, false);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(t, Ui.lp(a, 0, -2, 1, 0, 0, 0, 0));
        if (length) {
            TextView d = Ui.line(a, 13, Ui.MUTED, false);
            d.setGravity(Gravity.END);
            r.addView(d, Ui.lp(a, -2, -2, 0, 10, 0, 0, 0));
        }
        return r;
    }

    private class Rows extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = v == null ? row(false) : (LinearLayout) v;
            Row x = rows.get(i);
            ((TextView) r.getChildAt(0)).setText(x.kind == UP ? "↑" : x.kind == DIR ? "▸" : "♪");
            ((TextView) r.getChildAt(1)).setText(x.kind == LIST ? x.name.replaceFirst("\\.[^.]+$", "") : x.name);
            return r;
        }
    }

    private static String length(long s) {
        return s >= 3600 ? String.format(java.util.Locale.GERMAN, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(java.util.Locale.GERMAN, "%d:%02d", s / 60, s % 60);
    }

    private class Items extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = v == null ? row(true) : (LinearLayout) v;
            Playlist.Item x = items.get(i);
            ((TextView) r.getChildAt(0)).setText(String.valueOf(i + 1));
            ((TextView) r.getChildAt(1)).setText(x.title);
            ((TextView) r.getChildAt(2)).setText(x.duration > 0 ? length(x.duration) : "");
            return r;
        }
    }
}
