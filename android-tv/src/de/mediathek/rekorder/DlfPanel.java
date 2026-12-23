package de.mediathek.rekorder;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.mdk.Dlf;
import de.mediathek.rekorder.mdk.Node;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** DLF: Startseite wie in der Dlf-App (Kacheln Magazin, Radio, Podcasts, Themen, Suche, Mein DLF), darunter Listen mit Infos. */
final class DlfPanel extends Panel {
    private static final String PODCASTS = "dlfPodcasts", SEARCHES = "dlfSearches";
    private static final String HINT = "OK: öffnen / Audio: Anhören, Speichern, Merken      OK lang auf Audio: ★ Favoriten      ►: Text scrollen      Zurück: eine Ebene höher";

    private FrameLayout frame;
    private LinearLayout home;
    private TileGrid g;
    private Panel child;

    DlfPanel(HomeActivity a) {
        super(a);
        Dlf.browser = (title, url) -> WebActivity.open(a, title, url);
        Dlf.marks = new Dlf.Marks() {
            @Override public boolean has(String feed) { return indexOf(podcasts(), feed) >= 0; }
            @Override public boolean toggle(String name, String feed, String image) { return DlfPanel.this.toggle(name, feed, image); }
        };
    }

    @Override String title() { return "DLF"; }

    @Override protected View create() {
        frame = new FrameLayout(a);
        home = Ui.col(a);
        g = new TileGrid(a, 200, 138);
        List<TileGrid.Tile> t = new ArrayList<>();
        t.add(tile("Magazin", "Beiträge lesen und hören", R.drawable.ic_magazine, () -> open(Dlf::magazineRoot)));
        t.add(tile("Radio", "Live und Programm", R.drawable.ic_broadcast, () -> open(Dlf::radioRoot)));
        t.add(tile("Podcasts", "Dlf, Kultur, Nova", R.drawable.ic_podcast, () -> open(Dlf::podcastRoot)));
        t.add(tile("Themen", "Politik, Wissen, Kultur …", R.drawable.ic_topics, () -> open(Dlf::topicRoot)));
        t.add(tile("Nachrichten", "Aktuelle Meldungen", R.drawable.ic_news, () -> open(Dlf::newsRoot)));
        t.add(tile("Suche", "In allen Audios", R.drawable.ic_search, () -> open(this::searchRoot)));
        t.add(tile("Mein DLF", "Gemerkte Podcasts, Folgen", R.drawable.ic_user, () -> open(this::mine)));
        t.add(tile("PLAYER", "Zeitversetzt hören, 24 Std.", R.drawable.ic_play, this::openPlayer));
        g.set(t);
        home.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        home.addView(Ui.text(a, "OK: öffnen      Quelle: deutschlandfunk.de, deutschlandfunkkultur.de, deutschlandfunknova.de", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        frame.addView(home);
        return frame;
    }

    private static TileGrid.Tile tile(String title, String sub, int icon, Runnable r) {
        TileGrid.Tile t = new TileGrid.Tile(title, sub);
        t.res = icon;
        t.click = r;
        return t;
    }

    private void open(NodePanel.Root root) {
        NodePanel p = new NodePanel(a, "DLF", HINT, root);
        p.images = true;
        p.reader = true;
        p.listImages = true;
        p.radioInBackground = true;
        p.wideInfo = true; // Liste 1/3, Bild und Text 2/3
        p.host = this;
        child = p;
        frame.addView(p.view()); // erst hinzufügen und fokussieren, dann die Kacheln ausblenden (Fokus bleibt rechts)
        p.shown();
        p.focus();
        home.setVisibility(View.GONE);
    }

    /** Timeshift-Player (wie deutschlandfunk.de/static/timeshiftplayer, aber als eigene Bedienung). */
    private void openPlayer() {
        DlfPlayerPanel p = new DlfPlayerPanel(a);
        p.host = this;
        child = p;
        frame.addView(p.view());
        p.shown();
        p.focus();
        home.setVisibility(View.GONE);
    }

    private void closeChild() {
        View old = child.view();
        if (child instanceof NodePanel) ((NodePanel) child).close();
        else child.hidden();
        child = null;
        home.setVisibility(View.VISIBLE);
        g.grid.requestFocus();
        frame.removeView(old);
        status("");
    }

    @Override void shown() { if (child != null) child.shown(); }

    @Override void resume() { if (child != null) child.shown(); }

    @Override void hidden() { if (child != null) child.hidden(); }

    @Override void pause() { if (child != null) child.pause(); }

    @Override void focus() { if (child != null) child.focus(); else g.grid.requestFocus(); }

    @Override boolean back() {
        if (child == null) return false;
        if (!child.back()) closeChild();
        return true;
    }

    @Override boolean key(int k, KeyEvent e) { return child != null && child.key(k, e); }

    // ------------------------------------------------------------------ Suche

    private Node searchRoot() {
        return Node.folder("Suche", "", () -> {
            List<Node> r = new ArrayList<>();
            r.add(Node.action("Neue Suche …", "Durchsucht die Audios von Deutschlandfunk, Deutschlandfunk Kultur und Deutschlandfunk Nova.",
                    () -> { ask(); return false; }));
            JSONArray l = array(SEARCHES);
            for (int i = 0; i < l.length(); i++) r.add(Dlf.search(l.optString(i)));
            if (l.length() > 0) {
                Node del = Node.task("Suchbegriffe löschen", "Entfernt die gemerkten Suchbegriffe aus dieser Liste.", () -> {
                    Prefs.sp(a).edit().remove(SEARCHES).apply();
                    return "Suchbegriffe gelöscht";
                });
                del.reload = true;
                r.add(del);
            }
            return r;
        });
    }

    private void ask() {
        EditText q = Ui.edit(a, "Suchbegriff", InputType.TYPE_CLASS_TEXT);
        q.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_SEARCH);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 10), Ui.dp(a, 20), 0);
        box.addView(q);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("DLF durchsuchen").setView(box)
                .setPositiveButton("Suchen", (x, w) -> search(q.getText().toString())).setNegativeButton("Abbrechen", null).create();
        q.setOnEditorActionListener((v, act, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            d.dismiss();
            search(q.getText().toString());
            return true;
        });
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        q.requestFocus();
    }

    private void search(String text) {
        String q = text.trim();
        if (q.isEmpty() || !(child instanceof NodePanel)) return;
        JSONArray n = new JSONArray().put(q), old = array(SEARCHES);
        for (int i = 0; i < old.length() && n.length() < 12; i++) if (!old.optString(i).equalsIgnoreCase(q)) n.put(old.optString(i));
        Prefs.sp(a).edit().putString(SEARCHES, n.toString()).apply();
        ((NodePanel) child).go(Dlf.search(q));
    }

    // ------------------------------------------------------------------ Mein DLF

    private Node mine() {
        Node m = Node.folder("Mein DLF", "", () -> {
            List<Node> r = new ArrayList<>();
            JSONArray l = podcasts();
            for (int i = 0; i < l.length(); i++) {
                JSONObject o = l.optJSONObject(i);
                if (o != null) r.add(Dlf.podcast(o.optString("name"), o.optString("feed"), "Gemerkter Podcast", o.optString("image")));
            }
            for (Film f : Merkliste.all(a)) {
                if (!isDlf(f)) continue;
                String head = f.topic + (f.timestamp > 0 ? " · " + Fmt.date(f.timestamp) : "") + (f.duration > 0 ? " · " + Fmt.duration(f.duration) : "");
                r.add(Node.audio(f.title, head + "\n\n" + f.description, f));
            }
            if (r.isEmpty()) r.add(Node.note("(noch nichts gemerkt)", "Podcasts: im Podcast ganz oben „☆ Podcast in Mein DLF merken“ wählen.\n\n"
                    + "Folgen und Beiträge: OK lang drücken oder im Menü „☆ In Favoriten speichern“. Sie stehen dann hier und unter „Favoriten“."));
            return r;
        });
        m.fresh = true;
        return m;
    }

    /** Stammt dieser Eintrag der Merkliste vom DLF? */
    static boolean isDlf(Film f) {
        return f.urlStd.matches("https?://[^/]*\\b(dradio|deutschlandradio|deutschlandfunk|deutschlandfunkkultur|deutschlandfunknova)\\.de/.*");
    }

    private JSONArray array(String key) {
        SharedPreferences sp = Prefs.sp(a);
        try { return new JSONArray(sp.getString(key, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private JSONArray podcasts() { return array(PODCASTS); }

    private static int indexOf(JSONArray l, String feed) {
        for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null && feed.equals(l.optJSONObject(i).optString("feed"))) return i;
        return -1;
    }

    private synchronized boolean toggle(String name, String feed, String image) {
        JSONArray l = podcasts();
        int i = indexOf(l, feed);
        if (i >= 0) {
            l.remove(i);
        } else {
            try {
                l.put(new JSONObject().put("name", name).put("feed", feed).put("image", image == null ? "" : image));
            } catch (org.json.JSONException e) {
                throw new IllegalStateException(e);
            }
        }
        Prefs.sp(a).edit().putString(PODCASTS, l.toString()).apply();
        return i < 0;
    }
}
