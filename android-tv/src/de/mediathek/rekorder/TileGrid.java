package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Kacheln wie bei KODI: Logo/Bild, darunter Name und eine Zusatzzeile (z. B. laufende Sendung). */
final class TileGrid {
    static final class Tile {
        String title = "", sub = "", image;
        int res;
        Runnable click, longClick;
        /** Text statt Bild, wenn kein Bild ladbar ist. */
        boolean textOnFail = true;
        /** Eigenes Laden des Bildes (z. B. Vorschaubilder per SFTP). */
        Custom custom;

        Tile(String title, String sub) {
            this.title = title == null ? "" : title;
            this.sub = sub == null ? "" : sub;
        }
    }

    interface Custom { void bind(ImageView img, TextView fallback); }

    final GridView grid;
    final List<Tile> tiles = new ArrayList<>();
    private final Context c;
    private final Adapter adapter = new Adapter();
    private final int w, h;

    /** w/h: Kachelgröße in dp. */
    TileGrid(Context c, int w, int h) {
        this.c = c;
        this.w = w;
        this.h = h;
        grid = new GridView(c);
        grid.setId(View.generateViewId());
        grid.setColumnWidth(Ui.dp(c, w));
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setStretchMode(GridView.STRETCH_SPACING_UNIFORM);
        grid.setHorizontalSpacing(Ui.dp(c, 10));
        grid.setVerticalSpacing(Ui.dp(c, 10));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setDrawSelectorOnTop(false);
        grid.setClipToPadding(false);
        grid.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
        int out = Ui.dp(c, 20); // Kacheln dürfen seitlich und oben überstehen (Fokus), aber nicht in die Fußzeile ragen
        grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.setClipBounds(new android.graphics.Rect(-out, -out, r - l + out, b - t)));
        grid.setAdapter(adapter);
        grid.setNextFocusRightId(grid.getId());
        grid.setOnItemClickListener((p, v, i, id) -> { if (i < tiles.size() && tiles.get(i).click != null) tiles.get(i).click.run(); });
        grid.setOnItemLongClickListener((p, v, i, id) -> {
            if (i < tiles.size() && tiles.get(i).longClick != null) { tiles.get(i).longClick.run(); return true; }
            return false;
        });
        grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int i, long id) { paint(); }
            @Override public void onNothingSelected(AdapterView<?> p) { paint(); }
        });
        grid.setOnFocusChangeListener((v, f) -> paint());
    }

    void set(List<Tile> t) {
        tiles.clear();
        tiles.addAll(t);
        adapter.notifyDataSetChanged();
    }

    void changed() { adapter.notifyDataSetChanged(); }

    /** Fokus-Rahmen der gewählten Kachel (GridView zeichnet keinen eigenen). */
    private void paint() {
        int sel = grid.getSelectedItemPosition();
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            boolean on = grid.hasFocus() && grid.getFirstVisiblePosition() + i == sel;
            v.setActivated(on);
            v.animate().scaleX(on ? 1.06f : 1f).scaleY(on ? 1.06f : 1f).setDuration(90);
        }
    }

    /** Eine einzelne Kachel als fokussierbare Ansicht (für waagerechte Reihen). */
    static View single(Context c, Tile t, int w, int h) {
        View v = build(c, w, h);
        bind(c, v, t);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> { if (t.click != null) t.click.run(); });
        if (t.longClick != null) v.setOnLongClickListener(x -> { t.longClick.run(); return true; });
        v.setOnFocusChangeListener((x, f) -> {
            x.setActivated(f);
            x.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(90);
        });
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, w), Ui.dp(c, h)));
        return v;
    }

    private static View build(Context c, int w, int h) {
        LinearLayout r = Ui.col(c);
        r.setGravity(Gravity.CENTER_HORIZONTAL);
        r.setPadding(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 5));
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = Ui.shape(c, Ui.ACCENT, 0);
        GradientDrawable off = new GradientDrawable();
        off.setColor(Ui.TILE);
        off.setStroke(Ui.dp(c, 1), Ui.TILE_LINE);
        off.setCornerRadius(Ui.dp(c, Ui.kodi ? 2 : 8));
        s.addState(new int[]{android.R.attr.state_activated}, on);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{}, off);
        r.setBackground(s);
        r.setLayoutParams(new ViewGroup.LayoutParams(Ui.dp(c, w), Ui.dp(c, h)));
        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        r.addView(img, Ui.lp(c, -1, 0, 1, 0, 2, 0, 4));
        TextView fallback = Ui.text(c, "", 17, Ui.TEXT, true);
        fallback.setGravity(Gravity.CENTER);
        fallback.setMaxLines(2);
        fallback.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(fallback, Ui.lp(c, -1, 0, 1, 0, 2, 0, 4));
        TextView t = Ui.line(c, 13, Ui.TEXT, false);
        t.setGravity(Gravity.CENTER);
        r.addView(t, Ui.lp(c, -1, -2, 0, 0, 0, 0, 0));
        TextView sub = Ui.line(c, 11, Ui.MUTED, false);
        sub.setGravity(Gravity.CENTER);
        r.addView(sub, Ui.lp(c, -1, -2, 0, 0, 0, 0, 0));
        return r;
    }

    private static void bind(Context c, View v, Tile t) {
        LinearLayout r = (LinearLayout) v;
        ImageView img = (ImageView) r.getChildAt(0);
        TextView fb = (TextView) r.getChildAt(1);
        ((TextView) r.getChildAt(2)).setText(t.title);
        TextView sub = (TextView) r.getChildAt(3);
        sub.setText(t.sub);
        sub.setVisibility(t.sub.isEmpty() ? View.GONE : View.VISIBLE);
        fb.setText(t.title);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (t.custom != null) {
            img.setVisibility(View.VISIBLE);
            fb.setVisibility(View.GONE);
            img.setTag(R.id.img_url, null);
            t.custom.bind(img, fb);
        } else if (t.res != 0) {
            img.setVisibility(View.VISIBLE);
            fb.setVisibility(View.GONE);
            img.setTag(R.id.img_url, null);
            img.setImageResource(t.res);
        } else if (t.image != null) {
            img.setVisibility(View.VISIBLE);
            fb.setVisibility(View.GONE);
            Img.load(img, t.image, 0, 320, ok -> {
                if (!ok && t.textOnFail && t.image.equals(img.getTag(R.id.img_url))) {
                    img.setVisibility(View.GONE);
                    fb.setVisibility(View.VISIBLE);
                }
            });
        } else {
            img.setVisibility(View.GONE);
            fb.setVisibility(View.VISIBLE);
        }
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return tiles.size(); }
        @Override public Object getItem(int i) { return tiles.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            if (v == null) {
                v = build(c, w, h);
                v.setLayoutParams(new GridView.LayoutParams(Ui.dp(c, w), Ui.dp(c, h)));
            }
            bind(c, v, tiles.get(i));
            boolean on = grid.hasFocus() && i == grid.getSelectedItemPosition();
            v.setActivated(on);
            v.setScaleX(on ? 1.06f : 1f);
            v.setScaleY(on ? 1.06f : 1f);
            return v;
        }
    }
}
