package de.mediathek.rekorder;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Verlauf der Mediathek-Suchen; OK wechselt in die Mediathek und sucht. */
final class HistoryPanel extends Panel {
    private ListView list;
    private final List<String> items = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private boolean own;

    HistoryPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Verlauf"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        p.setClipChildren(true); // letzte Zeile nicht über den Hinweis unten zeichnen
        list = new ListView(a);
        list.setId(View.generateViewId());
        list.setNextFocusRightId(list.getId());
        list.setSelector(Ui.sel(a));
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(a, 2));
        adapter = new ArrayAdapter<String>(a, 0, items) {
            @Override public View getView(int i, View v, ViewGroup parent) {
                TextView t = (TextView) v;
                if (t == null) {
                    t = Ui.line(a, 17, Ui.TEXT, false);
                    t.setPadding(Ui.dp(a, 14), Ui.dp(a, 9), Ui.dp(a, 14), Ui.dp(a, 9));
                }
                boolean clear = own && i == 0;
                t.setText(clear ? "✕  Verlauf leeren …" : "🔍  " + items.get(i));
                t.setTextColor(clear ? Ui.MUTED : Ui.TEXT);
                return t;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((l, v, i, id) -> {
            if (own && i == 0) clear();
            else a.openSearch(items.get(i));
        });
        list.setOnItemLongClickListener((l, v, i, id) -> {
            if (own && i == 0) clear();
            else askRemove(i);
            return true;
        });
        p.addView(list, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: in der Mediathek suchen      OK lang: Eintrag löschen      Gespeichert als Suchverlauf.txt im Aufnahme-Ordner", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() { reload(); }

    @Override void resume() { reload(); }

    private void reload() {
        items.clear();
        own = Prefs.hasHistory(a);
        if (own) items.add("");
        List<String> h = Prefs.history(a);
        items.addAll(h);
        adapter.notifyDataSetChanged();
        int n = Prefs.ownHistory(a).size();
        status(n + (n == 1 ? " eigene Suche" : " eigene Suchen") + " · dazu Vorschläge");
        if (own && list.getSelectedItemPosition() <= 0) list.setSelection(1);
    }

    private void askRemove(int i) {
        if (i < 0 || i >= items.size()) return;
        String q = items.get(i);
        Ui.confirm(a, "Eintrag löschen?", "„" + q + "“", "Löschen", () -> {
            Prefs.removeHistory(a, q);
            reload();
            list.setSelection(Math.max(0, Math.min(i, items.size() - 1)));
        });
    }

    private void clear() {
        Ui.confirm(a, "Verlauf leeren?", "Alle gespeicherten Suchen werden gelöscht. Die Vorschläge bleiben erhalten.", "Leeren", () -> {
            Prefs.clearHistory(a);
            Prefs.sp(a).edit().remove("query").apply();
            reload();
        });
    }

    @Override void focus() { list.requestFocus(); }
}
