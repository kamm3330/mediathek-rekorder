package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.mdk.Node;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Startseite mit Kacheln, dahinter Listen (1/3) mit Text und Video rechts (2/3) – Tagesschau und YouTube, Aufbau wie bei DLF. */
abstract class TilesPanel extends Panel {
    static final String HINT = "OK: öffnen / Video rechts abspielen, noch einmal OK: Vollbild      OK lang: Menü      ►: Text scrollen      Zurück: eine Ebene höher";
    private final String title;
    private FrameLayout frame;
    private LinearLayout home;
    private TileGrid g;
    private NodePanel child;

    TilesPanel(HomeActivity a, String title) {
        super(a);
        this.title = title;
    }

    @Override String title() { return title; }

    abstract List<TileGrid.Tile> tiles();

    abstract String footer();

    @Override protected View create() {
        frame = new FrameLayout(a);
        home = Ui.col(a);
        g = new TileGrid(a, 166, 103);
        g.set(tiles());
        home.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        home.addView(Ui.text(a, footer(), 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        frame.addView(home);
        return frame;
    }

    static TileGrid.Tile tile(String title, String sub, int icon, Runnable r) {
        TileGrid.Tile t = new TileGrid.Tile(title, sub);
        t.res = icon;
        t.click = r;
        return t;
    }

    /** Liste hinter einer Kachel öffnen. */
    void open(NodePanel.Root root) {
        if (child != null) return;
        NodePanel p = new NodePanel(a, title, HINT, root);
        p.images = true;
        p.reader = true;
        p.listImages = true;
        p.wideInfo = true;
        p.inline = true;
        p.host = this;
        child = p;
        frame.addView(p.view()); // erst hinzufügen und fokussieren, dann die Kacheln ausblenden (Fokus bleibt rechts)
        p.shown();
        p.focus();
        home.setVisibility(View.GONE);
    }

    /** Im geöffneten Bereich eine Ebene tiefer gehen. */
    void go(Node n) { if (child != null) child.go(n); }

    private void closeChild() {
        NodePanel old = child;
        old.close();
        child = null;
        home.setVisibility(View.VISIBLE);
        g.grid.requestFocus();
        frame.removeView(old.view());
        status("");
    }

    /** Geöffnete Liste durch eine neu geladene ersetzen. */
    void reopen(NodePanel.Root root) {
        if (child != null) closeChild();
        open(root);
    }

    @Override void shown() { if (child != null) child.shown(); }

    @Override void resume() { shown(); }

    @Override void hidden() { if (child != null) child.hidden(); }

    @Override void pause() { hidden(); }

    @Override void focus() { if (child != null) child.focus(); else g.grid.requestFocus(); }

    @Override boolean back() {
        if (child == null) return false;
        if (!child.back()) closeChild();
        return true;
    }

    @Override boolean key(int k, KeyEvent e) { return child != null && child.key(k, e); }

    // ------------------------------------------------------------------ Suche mit gemerkten Begriffen

    interface Find { Node find(String q); }

    /** Wurzel einer Suche: „Neue Suche …“ und die letzten Begriffe (in den Einstellungen unter store gemerkt). */
    Node searchRoot(String store, String name, String info, Find f) {
        return Node.folder(name, "", () -> {
            List<Node> r = new ArrayList<>();
            r.add(Node.action("Neue Suche …", info, () -> {
                ask(a, name, "Suchbegriff", "Suchen", q -> {
                    JSONArray n = new JSONArray().put(q), old = array(store);
                    for (int i = 0; i < old.length() && n.length() < 12; i++) if (!old.optString(i).equalsIgnoreCase(q)) n.put(old.optString(i));
                    Prefs.sp(a).edit().putString(store, n.toString()).apply();
                    go(f.find(q));
                });
                return false;
            }));
            JSONArray l = array(store);
            for (int i = 0; i < l.length(); i++) r.add(f.find(l.optString(i)));
            if (l.length() > 0) {
                Node del = Node.task("Suchbegriffe löschen", "Entfernt die gemerkten Suchbegriffe aus dieser Liste.", () -> {
                    Prefs.sp(a).edit().remove(store).apply();
                    return "Suchbegriffe gelöscht";
                });
                del.reload = true;
                r.add(del);
            }
            return r;
        });
    }

    JSONArray array(String key) {
        try { return new JSONArray(Prefs.sp(a).getString(key, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    interface Text { void entered(String s); }

    /** Ein Eingabefeld mit Tastatur. */
    static void ask(Activity a, String title, String hint, String ok, Text t) {
        EditText q = Ui.edit(a, hint, InputType.TYPE_CLASS_TEXT);
        q.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_DONE);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 10), Ui.dp(a, 20), 0);
        box.addView(q);
        Runnable done = () -> {
            Ui.hideKeyboard(q); // sonst bleibt sie nach dem Schließen auf manchen Geräten offen
            String s = q.getText().toString().trim();
            if (!s.isEmpty()) t.entered(s);
        };
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(box)
                .setPositiveButton(ok, (x, w) -> done.run()).setNegativeButton("Abbrechen", null).create();
        q.setOnEditorActionListener((v, act, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            done.run();
            d.dismiss();
            return true;
        });
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        q.requestFocus();
    }
}
