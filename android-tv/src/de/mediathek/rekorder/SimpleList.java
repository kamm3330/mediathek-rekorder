package de.mediathek.rekorder;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Einfache Liste für die linke Spalte (Symbol, Titel, optional zweite Zeile), im Stil der übrigen Listen. */
final class SimpleList {
    static final class Row {
        final String icon, title, sub;
        Object data;
        Row(String icon, String title, String sub) { this.icon = icon; this.title = title; this.sub = sub == null ? "" : sub; }
    }

    interface OnRow { void row(int i, Row r); }

    final ListView list;
    final List<Row> rows = new ArrayList<>();
    /** Gewählte Zeile auch ohne Fokus hervorheben. */
    boolean keep;
    private final Context c;
    private final Adapter adapter = new Adapter();

    SimpleList(Context c, OnRow click, OnRow select) {
        this.c = c;
        list = new ListView(c);
        list.setId(View.generateViewId());
        list.setAdapter(adapter);
        list.setSelector(Ui.sel(c));
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(c, 2));
        list.setVerticalFadingEdgeEnabled(true);
        list.setOnFocusChangeListener((v, f) -> adapter.notifyDataSetChanged());
        list.setOnItemClickListener((l, v, i, id) -> { if (i < rows.size() && click != null) click.row(i, rows.get(i)); });
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) {
                adapter.notifyDataSetChanged(); // Farbe der markierten Zeile
                if (i < rows.size() && select != null) select.row(i, rows.get(i));
            }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
    }

    void set(List<Row> r, int sel) {
        rows.clear();
        rows.addAll(r);
        adapter.notifyDataSetChanged();
        if (!rows.isEmpty()) list.setSelection(Math.max(0, Math.min(sel, rows.size() - 1)));
    }

    int selected() { return list.getSelectedItemPosition(); }

    /** Seitenweise blättern (Kanal ▲▼). */
    void page(int dir) {
        if (rows.isEmpty()) return;
        list.setSelection(Math.max(0, Math.min(rows.size() - 1, selected() + dir * 8)));
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = (LinearLayout) v;
            if (r == null) {
                r = Ui.row(c);
                r.setPadding(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
                TextView icon = Ui.text(c, "", 15, Ui.ACCENT, true);
                icon.setGravity(Gravity.CENTER);
                r.addView(icon, Ui.lp(c, 26, -2, 0, 0, 0, 6, 0));
                LinearLayout col = Ui.col(c);
                TextView t = Ui.text(c, "", 16, Ui.TEXT, false);
                t.setMaxLines(2);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(t);
                TextView s = Ui.text(c, "", 12, Ui.MUTED, false);
                // auf der farbigen Markierung lesbar, sonst (kein Fokus) wie die anderen Zeilen
                s.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                        new int[]{(Ui.ON_ACCENT & 0xFFFFFF) | 0xCC000000, Ui.MUTED}));
                s.setMaxLines(2);
                s.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(s);
                r.addView(col, Ui.lp(c, 0, -2, 1, 0, 0, 0, 0));
            }
            Row row = rows.get(i);
            TextView icon = (TextView) r.getChildAt(0);
            icon.setText(row.icon);
            icon.setTextColor(Ui.kodi ? Ui.MUTED : Ui.ACCENT);
            LinearLayout col = (LinearLayout) r.getChildAt(1);
            ((TextView) col.getChildAt(0)).setText(row.title);
            ((TextView) col.getChildAt(0)).setTextColor(keep && !list.hasFocus() && i == list.getSelectedItemPosition() ? Ui.ACCENT : Ui.TEXT);
            TextView s = (TextView) col.getChildAt(1);
            s.setText(row.sub);
            s.setVisibility(row.sub.isEmpty() ? View.GONE : View.VISIBLE);
            return r;
        }
    }
}
