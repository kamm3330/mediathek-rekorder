package de.mediathek.rekorder;

import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.mdk.Gutenberg;
import de.mediathek.rekorder.mdk.Node;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** BOOK: Bücher von projekt-gutenberg.org; links Titel, Autoren und Kapitel (1/3), rechts der Text (2/3). */
final class BookPanel extends Panel {
    private static final String READ = "books";
    private static final int KEEP = 8;
    private EditText query;
    private Button go;
    private FrameLayout frame;
    private NodePanel child;
    private boolean start = true;

    BookPanel(HomeActivity a) { super(a); }

    @Override String title() { return "BOOK"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        query = Ui.edit(a, "Titel oder Autor suchen … (OK: Tastatur)", InputType.TYPE_CLASS_TEXT);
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
        open(this::root);
        return p;
    }

    private void open(NodePanel.Root root) {
        NodePanel n = new NodePanel(a, "BOOK", "OK: öffnen / Kapitel im Vollbild      ►: Text scrollen (▲▼, Kanal ▲▼ seitenweise)      A− / A+: Schrift      Zurück: eine Ebene höher", root);
        n.reader = true;
        n.wideInfo = true;
        n.host = this;
        n.nextAtEnd = true;
        n.printable = true;
        n.onShow = this::remember;
        if (child != null) child.close();
        frame.removeAllViews();
        child = n;
        frame.addView(n.view());
        n.shown();
    }

    // ------------------------------------------------------------------ Menü

    private Node root() {
        Node r = Node.folder("Projekt Gutenberg", "", () -> {
            List<Node> l = new ArrayList<>();
            JSONArray read = read();
            for (int i = 0; i < read.length(); i++) {
                JSONObject o = read.optJSONObject(i);
                if (o == null) continue;
                Node b = book(o.optString("u"), o.optString("t"), o.optString("a"));
                Node x = Node.folder("▶ " + o.optString("t"), "Weiterlesen bei: " + o.optString("n") + "\n\n" + o.optString("a"), b.loader);
                l.add(x);
            }
            l.add(items("Meistgelesen (Top 100)", Gutenberg.TOP));
            l.add(letters("Titel A–Z", true));
            l.add(letters("Autoren A–Z", false));
            if (read.length() > 0) {
                Node del = Node.task("Weiterlesen-Liste leeren", "Vergisst die zuletzt gelesenen Bücher und Kapitel.", () -> {
                    Prefs.sp(a).edit().remove(READ).apply();
                    return "Liste geleert";
                });
                del.reload = true;
                l.add(del);
            }
            l.add(Node.note("Hinweis zur Nutzung", Gutenberg.TERMS));
            return l;
        });
        r.fresh = true; // „Weiterlesen“ kann sich geändert haben
        return r;
    }

    private Node letters(String title, boolean titles) {
        return Node.folder(title, titles ? "Alle Bücher nach Titel" : "Alle Autoren nach Nachnamen", () -> {
            List<Node> l = new ArrayList<>();
            for (char c = 'A'; c <= 'Z'; c++) l.add(items(String.valueOf(c), titles ? Gutenberg.titles(c) : Gutenberg.authors(c)));
            return l;
        });
    }

    /** Liste von Büchern oder Autoren; die nächste Seite steht als letzter Eintrag darunter. */
    private Node items(String title, String url) {
        return Node.folder(title, "", () -> {
            Gutenberg.Page p = Gutenberg.list(url);
            List<Node> l = new ArrayList<>();
            if (!p.text.isEmpty()) l.add(Node.note("Über " + title.split("\n")[0], p.text));
            for (Gutenberg.Item i : p.items) {
                if (i.author) l.add(items(i.title + (i.extra.isEmpty() ? "" : "\n" + i.extra), i.url + "/"));
                else l.add(book(i.url, i.title, i.extra));
            }
            if (p.next != null) l.add(items("Weiter …", p.next));
            if (p.items.isEmpty()) l.add(Node.note("(nichts gefunden)", "Tipp: nur ein Wort aus dem Titel oder den Nachnamen des Autors eingeben."));
            return l;
        });
    }

    private Node book(String url, String title, String author) {
        return Node.folder(title, author, () -> {
            Gutenberg.Book b = Gutenberg.book(url);
            String last = "";
            JSONArray read = read();
            for (int i = 0; i < read.length(); i++) if (read.optJSONObject(i).optString("u").equals(url)) last = read.optJSONObject(i).optString("c");
            List<Node> l = new ArrayList<>();
            for (String[] c : b.chapters) {
                Node n = Node.note(c[1], "");
                n.more = () -> new String[]{Gutenberg.chapter(c[0]), null};
                n.current = c[0].equals(last);
                n.tag = new String[]{url, b.title.isEmpty() ? title : b.title, b.author.isEmpty() ? author : b.author, c[0], c[1]};
                l.add(n);
            }
            l.add(Node.action("Als Webseite öffnen", Gutenberg.TERMS, () -> {
                WebActivity.open(a, title, url + "/");
                return false;
            }));
            return l;
        });
    }

    // ------------------------------------------------------------------ Weiterlesen

    private JSONArray read() {
        try { return new JSONArray(Prefs.sp(a).getString(READ, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    /** Kapitel wird angezeigt: als Lesestelle merken. */
    private void remember(Node n) {
        if (n.tag == null || n.moreText == null) return;
        String[] t = n.tag;
        try {
            JSONArray old = read(), now = new JSONArray().put(new JSONObject().put("u", t[0]).put("t", t[1]).put("a", t[2]).put("c", t[3]).put("n", t[4]));
            for (int i = 0; i < old.length() && now.length() < KEEP; i++) if (!old.getJSONObject(i).optString("u").equals(t[0])) now.put(old.getJSONObject(i));
            Prefs.sp(a).edit().putString(READ, now.toString()).apply();
        } catch (org.json.JSONException ignored) { }
    }

    // ------------------------------------------------------------------ Suche, Tasten

    private void search() {
        String q = query.getText().toString().trim();
        Ui.hideKeyboard(query);
        if (q.isEmpty()) { query.requestFocus(); return; }
        start = false;
        open(() -> items("„" + q + "“", Gutenberg.search(q)));
        child.focus();
    }

    @Override void shown() { child.shown(); }

    @Override void hidden() { Ui.hideKeyboard(query); }

    @Override void focus() { child.focus(); }

    @Override boolean back() {
        if (query.hasFocus() || go.hasFocus()) { child.focus(); return true; }
        if (child.back()) return true;
        if (start) return false;
        start = true;
        open(this::root);
        child.focus();
        return true;
    }

    @Override boolean key(int k, KeyEvent e) { return child.key(k, e); }
}
