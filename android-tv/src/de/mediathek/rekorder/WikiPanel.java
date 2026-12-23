package de.mediathek.rekorder;

import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.mdk.Node;
import de.mediathek.rekorder.mdk.Wiki;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Wiki: oben Suchfeld, darunter Trefferliste (1/3) und Artikel (2/3) mit Vollbild. Quelle: de.wikipedia.org. */
final class WikiPanel extends Panel {
    private static final String SEARCHES = "wikiSearches";
    private static final String HINT = "OK: Artikel im Vollbild      ►: Text scrollen (▲▼, Kanal ▲▼ seitenweise)      A− / A+: Schrift      Zurück: zur vorigen Liste";
    private EditText query;
    private Button go;
    private FrameLayout frame;
    private NodePanel child;

    WikiPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Wiki"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        query = Ui.edit(a, "In Wikipedia suchen … (OK: Tastatur)", InputType.TYPE_CLASS_TEXT);
        query.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v, act, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            search();
            return true;
        });
        top.addView(query, Ui.lp(a, 0, -2, 1, 0, 0, 10, 0));
        go = Ui.button(a, "Suchen", this::search);
        top.addView(go, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        Ui.trapEnds(query, go);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));
        frame = new FrameLayout(a);
        p.addView(frame, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        open(this::start);
        return p;
    }

    private void open(NodePanel.Root root) {
        NodePanel n = new NodePanel(a, "Wiki", HINT, root);
        n.reader = true;
        n.wideInfo = true;
        n.images = true;
        n.host = this;
        if (child != null) child.close();
        frame.removeAllViews();
        child = n;
        frame.addView(n.view());
        n.shown();
    }

    /** Anfangsliste: zuletzt gesuchte Begriffe. */
    private Node start() {
        return Node.folder("Wikipedia", "", () -> {
            List<Node> r = new ArrayList<>();
            JSONArray l = searches();
            if (l.length() == 0) r.add(Node.note("Suchbegriff oben eingeben", "Oben ins Suchfeld gehen (▲), OK drücken, Begriff eingeben und „Suchen“.\n\n"
                    + "Die Treffer erscheinen links, der Artikel rechts. OK auf einem Treffer zeigt den Artikel im Vollbild.\n\nQuelle: de.wikipedia.org"));
            for (int i = 0; i < l.length(); i++) r.add(Wiki.search(l.optString(i)));
            if (l.length() > 0) {
                Node del = Node.task("Suchverlauf löschen", "Entfernt die gemerkten Suchbegriffe.", () -> {
                    Prefs.sp(a).edit().remove(SEARCHES).apply();
                    return "Suchverlauf gelöscht";
                });
                del.reload = true;
                r.add(del);
            }
            return r;
        });
    }

    private JSONArray searches() {
        try { return new JSONArray(Prefs.sp(a).getString(SEARCHES, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private void search() {
        String q = query.getText().toString().trim();
        Ui.hideKeyboard(query);
        if (q.isEmpty()) { query.requestFocus(); return; }
        JSONArray n = new JSONArray().put(q), old = searches();
        for (int i = 0; i < old.length() && n.length() < 15; i++) if (!old.optString(i).equalsIgnoreCase(q)) n.put(old.optString(i));
        Prefs.sp(a).edit().putString(SEARCHES, n.toString()).apply();
        Node s = Wiki.search(q);
        isStart = false;
        open(() -> s);
        child.focus();
    }

    @Override void shown() { if (child != null) child.shown(); }

    @Override void hidden() { Ui.hideKeyboard(query); }

    @Override void focus() { if (child != null) child.focus(); else query.requestFocus(); }

    @Override boolean back() {
        if (query.hasFocus() || go.hasFocus()) { if (child != null) child.focus(); return true; }
        if (child != null && child.back()) return true;
        if (child != null && !isStart) { isStart = true; open(this::start); child.focus(); return true; }
        return false;
    }

    private boolean isStart = true;

    @Override boolean key(int k, KeyEvent e) { return child != null && child.key(k, e); }
}
