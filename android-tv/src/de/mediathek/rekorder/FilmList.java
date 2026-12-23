package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;

import java.util.ArrayList;
import java.util.List;

/**
 * Trefferliste links, Details rechts. Wird von der Suche und der Merkliste benutzt.
 * Filme auf der Merkliste tragen einen Stern; OK lang drücken merkt bzw. entfernt.
 */
final class FilmList {
    interface Pos { void at(int i); }

    final List<Film> films = new ArrayList<>();
    final ListView list;
    final LinearLayout body;
    private final Activity a;
    private final PlayColumn play;
    private final TextView dTitle, dMeta, dText;
    private final Adapter adapter = new Adapter();
    /** Wird aufgerufen, wenn die Liste fast zu Ende gescrollt ist. */
    Runnable nearEnd;
    /** OK lang: Standard ist Merken/Entfernen. */
    Pos onLong = this::toggle;

    FilmList(Activity act) { this(act, 1.7f); }

    /** listWeight: Breite der Liste im Verhältnis zur Info-Spalte (1). */
    FilmList(Activity act, float listWeight) {
        a = act;
        body = Ui.row(a);
        body.setClipChildren(true); // Liste nicht über die Hinweiszeile zeichnen
        list = new ListView(a);
        list.setId(View.generateViewId());
        Ui.trapEnds(list, list);
        list.setAdapter(adapter);
        list.setSelector(Ui.sel(a));
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(a, 2));
        list.setVerticalFadingEdgeEnabled(true);
        play = new PlayColumn(list, () -> play(list.getSelectedItemPosition()));
        list.setOnItemClickListener((l, v, i, id) -> { if (play.active()) play(i); else open(i); });
        list.setOnItemLongClickListener((l, v, i, id) -> {
            if (i >= 0 && i < films.size()) onLong.at(i);
            return true;
        });
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) { detail(i); play.update(); }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int s) { }
            @Override public void onScroll(AbsListView v, int first, int vis, int tot) {
                if (nearEnd != null && tot > 0 && first + vis >= tot - 8) nearEnd.run();
            }
        });
        body.addView(list, Ui.lp(a, 0, -1, listWeight, 0, 0, 14, 0));

        LinearLayout d = Ui.col(a);
        d.setBackground(Ui.shape(a, Ui.PANEL, 0));
        d.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        dTitle = Ui.text(a, "", 17, Ui.TEXT, true);
        dTitle.setMaxLines(4);
        dMeta = Ui.text(a, "", 13, Ui.ACCENT, false);
        dText = Ui.text(a, "", 14, Ui.MUTED, false);
        dText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        dText.setMaxLines(11);
        LinearLayout head = Ui.row(a);
        head.addView(dTitle, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        android.widget.ImageView full = FullText.button(a, this::fullscreen);
        full.setNextFocusLeftId(list.getId());
        full.setNextFocusRightId(full.getId());
        play.beyond = full::requestFocus;
        head.addView(full, Ui.lp(a, 44, 34, 0, 0, 0, 0, 0));
        d.addView(head);
        d.addView(dMeta, Ui.lp(a, -1, -2, 0, 0, 6, 0, 8));
        d.addView(dText);
        body.addView(d, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
    }

    /** Beschreibung des gewählten Films im Vollbild. */
    private void fullscreen() {
        int i = list.getSelectedItemPosition();
        if (i < 0 || i >= films.size()) return;
        Film f = films.get(i);
        FullText.show(a, f.title, meta(f, "\n") + "\n\n" + (f.description.isEmpty() ? "(keine Beschreibung)" : f.description), null);
    }

    /** Daten geändert (auch Sterne neu abgleichen). */
    void refresh() {
        adapter.notifyDataSetChanged();
        int i = list.getSelectedItemPosition();
        detail(i >= 0 && i < films.size() ? i : films.isEmpty() ? -1 : 0);
    }

    void detail(int i) {
        if (i < 0 || i >= films.size()) {
            dTitle.setText("");
            dMeta.setText("");
            dText.setText("");
            return;
        }
        Film f = films.get(i);
        dTitle.setText((Merkliste.contains(a, f) ? "★ " : "") + f.title);
        dMeta.setText(meta(f, "\n"));
        dText.setText(f.description);
    }

    static String meta(Film f, String sep) {
        StringBuilder s = new StringBuilder(f.channel);
        if (!f.topic.isEmpty() && !f.topic.equals(f.title)) s.append(" · ").append(f.topic);
        s.append(sep).append(Fmt.date(f.timestamp));
        if (f.duration > 0) s.append(" · ").append(Fmt.duration(f.duration));
        return s.toString();
    }

    void open(int i) {
        if (i < 0 || i >= films.size()) return;
        a.startActivity(new Intent(a, DetailActivity.class).putExtra("film", films.get(i).toJson()));
    }

    void play(int i) {
        if (i >= 0 && i < films.size()) Player.play(a, films.get(i));
    }

    void toggle(int i) {
        boolean on = Merkliste.toggle(a, films.get(i));
        Toast.makeText(a, on ? "★ Auf die Merkliste gesetzt" : "Von der Merkliste entfernt", Toast.LENGTH_SHORT).show();
        refresh();
    }

    /** Seitenweise blättern mit Kanal-/Bild-Tasten. */
    boolean key(int k) {
        if (!list.hasFocus() || films.isEmpty()) return false;
        if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) {
            list.setSelection(Math.min(films.size() - 1, list.getSelectedItemPosition() + 6));
            return true;
        }
        if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) {
            list.setSelection(Math.max(0, list.getSelectedItemPosition() - 6));
            return true;
        }
        return false;
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return films.size(); }
        @Override public Object getItem(int i) { return films.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = (LinearLayout) v;
            Activity c = a;
            if (r == null) {
                r = Ui.row(c);
                r.setPadding(Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8));
                TextView star = Ui.text(c, "★", 18, Ui.STAR, true);
                star.setGravity(Gravity.CENTER);
                r.addView(star, Ui.lp(c, 26, -2, 0, 0, 0, 4, 0));
                LinearLayout t = Ui.col(c);
                t.addView(Ui.line(c, 16, Ui.TEXT, true));
                t.addView(Ui.line(c, 12, Ui.MUTED, false));
                r.addView(t, Ui.lp(c, 0, -2, 1, 0, 0, 0, 0));
                TextView badge = Ui.text(c, "HD", 12, 0xFF111111, true);
                badge.setPadding(Ui.dp(c, 7), Ui.dp(c, 1), Ui.dp(c, 7), Ui.dp(c, 1));
                badge.setBackground(Ui.shape(c, Ui.OK, 0));
                r.addView(badge, Ui.lp(c, -2, -2, 0, 8, 0, 0, 0));
                TextView len = Ui.text(c, "", 13, Ui.TEXT, false);
                len.setGravity(Gravity.END);
                r.addView(len, Ui.lp(c, 74, -2, 0, 2, 0, 0, 0));
                r.addView(PlayColumn.chip(c), Ui.lp(c, 54, 36, 0, 12, 0, 0, 0));
            }
            Film f = films.get(i);
            r.getChildAt(0).setVisibility(Merkliste.contains(c, f) ? View.VISIBLE : View.INVISIBLE);
            LinearLayout t = (LinearLayout) r.getChildAt(1);
            ((TextView) t.getChildAt(0)).setText(f.title);
            ((TextView) t.getChildAt(1)).setText(meta(f, " · ").replace(" · " + Fmt.duration(f.duration), ""));
            r.getChildAt(2).setVisibility(f.urlHd.isEmpty() ? View.GONE : View.VISIBLE);
            ((TextView) r.getChildAt(3)).setText(Fmt.duration(f.duration));
            play.paint(r, i);
            return r;
        }
    }
}
