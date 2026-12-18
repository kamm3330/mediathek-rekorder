package de.mediathek.rekorder;

import android.content.Intent;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.E2;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * TV (Enigma2-Receiver) wie bei KODI: Kategorien (Programmübersicht, Sender, Aufnahmen, Timer), zuletzt gesehene Sender
 * und zuletzt erstellte Aufnahmen als Kacheln. Programmübersicht/Aufnahmen/Timer öffnen eine Liste im selben Bereich.
 */
final class TvPanel extends Panel {
    private static final int TW = 150, TH = 118;
    private FrameLayout frame;
    private View home;
    private LinearLayout rowRecent, rowRec;
    private TextView noteRecent, noteRec;
    /** Geöffnete Unteransicht: Liste (Programm, Timer, Aufnahmen) oder Senderkacheln. */
    private NodePanel child;
    private View senders;
    private TileGrid grid;
    private LinearLayout bouquetRow;
    private View returnTo;
    private boolean builtConfigured;
    private int gen;

    TvPanel(HomeActivity a) { super(a); }

    @Override String title() { return "TV"; }

    @Override protected View create() {
        frame = new FrameLayout(a);
        buildHome();
        return frame;
    }

    private void buildHome() {
        builtConfigured = E2.configured();
        ScrollView sv = new ScrollView(a);
        sv.setFocusable(false);
        sv.setFillViewport(true);
        LinearLayout col = Ui.col(a);
        col.setPadding(0, 0, Ui.dp(a, 6), Ui.dp(a, 10));
        sv.addView(col);
        if (!builtConfigured) {
            col.addView(Ui.text(a, "Noch kein Enigma2-Receiver eingerichtet.\n\nAdresse (IP), Benutzer und Passwort des Webinterface "
                    + "(OpenWebif) angeben – danach erscheinen hier Sender, Programm, Aufnahmen und Timer des Receivers.", 16, Ui.MUTED, false),
                    Ui.lp(a, -1, -2, 0, 0, 10, 0, 16));
            Button b = Ui.button(a, "Enigma2-Receiver einrichten …", () -> a.startActivity(new Intent(a, E2ConfigActivity.class)));
            col.addView(b, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        } else {
            col.addView(head("Kategorien"));
            LinearLayout cats = Ui.row(a);
            cats.addView(cat("Programmübersicht", R.drawable.ic_epg, () -> openList("Programmübersicht", E2::epgRoot)));
            cats.addView(cat("Sender", R.drawable.ic_channels, this::openSenders));
            cats.addView(cat("Aufnahmen", R.drawable.ic_video1, () -> openList("Aufnahmen", E2::moviesRoot)));
            cats.addView(cat("Timer", R.drawable.ic_timer, () -> openList("Timer", E2::timersRoot)));
            col.addView(scroller(cats));
            col.addView(head("Zuletzt gesehene Sender"));
            noteRecent = Ui.text(a, "", 13, Ui.MUTED, false);
            col.addView(noteRecent);
            rowRecent = Ui.row(a);
            col.addView(scroller(rowRecent));
            col.addView(head("Zuletzt erstellte Aufnahmen"));
            noteRec = Ui.text(a, "", 13, Ui.MUTED, false);
            col.addView(noteRec);
            rowRec = Ui.row(a);
            col.addView(scroller(rowRec));
        }
        if (home != null) frame.removeView(home);
        home = sv;
        frame.addView(home, 0);
    }

    private TextView head(String t) {
        TextView v = Ui.text(a, t, 17, Ui.TEXT, false);
        v.setLayoutParams(Ui.lp(a, -1, -2, 0, 4, 10, 0, 6));
        return v;
    }

    private View scroller(LinearLayout row) {
        row.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6));
        HorizontalScrollView h = new HorizontalScrollView(a);
        h.setFocusable(false);
        h.setHorizontalScrollBarEnabled(false);
        h.setClipChildren(false);
        h.addView(row);
        return h;
    }

    private View cat(String title, int icon, Runnable r) {
        TileGrid.Tile t = new TileGrid.Tile(title, "");
        t.res = icon;
        View v = TileGrid.single(a, t, TW, 96);
        ((LinearLayout) v).getChildAt(0).setPadding(Ui.dp(a, 22), Ui.dp(a, 6), Ui.dp(a, 22), 0);
        v.setOnClickListener(x -> { returnTo = x; r.run(); });
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.rightMargin = Ui.dp(a, 12);
        return v;
    }

    @Override void shown() {
        Prefs.applyE2(a);
        if (E2.configured() != builtConfigured) buildHome();
        if (child != null) child.shown();
        else if (senders == null) fillHome();
    }

    @Override void resume() { shown(); }

    @Override void focus() {
        if (child != null) child.focus();
        else if (senders != null) grid.grid.requestFocus();
        else {
            View f = returnTo != null && returnTo.isAttachedToWindow() ? returnTo : home.findFocus();
            if (f == null) f = firstFocusable(home);
            if (f != null) f.requestFocus();
        }
    }

    private static View firstFocusable(View v) {
        java.util.ArrayList<View> l = v.getFocusables(View.FOCUS_FORWARD);
        return l.isEmpty() ? null : l.get(0);
    }

    // ------------------------------------------------------------------ Startansicht

    private void fillHome() {
        if (!builtConfigured) { status("kein Receiver"); return; }
        status(E2.host);
        final int my = ++gen;
        List<String[]> recent = Prefs.recentE2(a);
        rowRecent.removeAllViews();
        noteRecent.setText(recent.isEmpty() ? "Noch keine – unter „Sender“ einen Sender ansehen." : "");
        noteRecent.setVisibility(recent.isEmpty() ? View.VISIBLE : View.GONE);
        List<E2.Service> rs = new ArrayList<>();
        for (String[] r : recent) {
            E2.Service s = new E2.Service();
            s.name = r[0];
            s.ref = r[1];
            rs.add(s);
        }
        showRecent(rs);
        new Thread(() -> {
            List<E2.Service> now = new ArrayList<>();
            for (E2.Service s : rs) now.add(E2.now(s.name, s.ref));
            List<E2.Movie> ms = null;
            Map<String, String> refs = null;
            String err = null;
            try {
                ms = E2.movies();
                refs = E2.allServices();
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final List<E2.Movie> movies = ms;
            final Map<String, String> rf = refs;
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a) || senders != null || child != null) return;
                boolean keep = rowRecent.hasFocus() || rowRec.hasFocus();
                if (!keep) showRecent(now);
                showRecordings(movies, rf, error);
            });
        }).start();
    }

    private void showRecent(List<E2.Service> list) {
        rowRecent.removeAllViews();
        for (E2.Service s : list) {
            TileGrid.Tile t = new TileGrid.Tile(s.name, s.now);
            t.image = E2.picon(s.ref);
            t.click = () -> watch(s.name, s.ref);
            t.longClick = () -> openChannelEpg(s.name, s.ref);
            View v = TileGrid.single(a, t, TW, TH);
            ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = Ui.dp(a, 12);
            rowRecent.addView(v);
        }
    }

    private void showRecordings(List<E2.Movie> ms, Map<String, String> refs, String err) {
        rowRec.removeAllViews();
        if (ms == null) {
            noteRec.setText("Receiver nicht erreichbar: " + err);
            noteRec.setVisibility(View.VISIBLE);
            return;
        }
        noteRec.setVisibility(ms.isEmpty() ? View.VISIBLE : View.GONE);
        noteRec.setText("Keine Aufnahmen auf dem Receiver.");
        for (int i = 0; i < ms.size() && i < 15; i++) {
            E2.Movie m = ms.get(i);
            TileGrid.Tile t = new TileGrid.Tile(m.title, m.channel);
            t.image = E2.picon(refs == null ? null : refs.get(m.channel));
            t.click = () -> Player.stream(a, m.title, E2.fileUrl(m.file));
            View v = TileGrid.single(a, t, TW, TH);
            ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = Ui.dp(a, 12);
            rowRec.addView(v);
        }
    }

    private void watch(String name, String ref) {
        Prefs.addRecentE2(a, name, ref);
        Player.live(a, name, E2.streamUrl(ref));
    }

    // ------------------------------------------------------------------ Listen (Programm, Aufnahmen, Timer)

    private void openList(String title, NodePanel.Root root) {
        NodePanel p = new NodePanel(a, title, "OK: öffnen / Sendung: live ansehen oder aufnehmen (Timer)      Zurück: eine Ebene höher",
                root);
        p.images = true;
        p.onLive = n -> {
            String ref = refOf(n.url);
            if (ref != null) Prefs.addRecentE2(a, n.label != null ? n.label : n.title, ref);
        };
        openChild(p);
    }

    private void openChannelEpg(String name, String ref) {
        openList(name, () -> E2.channelEpg(name, name, ref));
    }

    /** Service-Referenz aus der Stream-Adresse http://host:8001/<ref>. */
    private static String refOf(String url) {
        if (url == null) return null;
        int i = url.indexOf('/', url.indexOf("://") + 3);
        return i < 0 ? null : url.substring(i + 1).replace("%20", " ").replace("%22", "\"");
    }

    private void openChild(NodePanel p) {
        p.host = this;
        child = p;
        View v = p.view();
        frame.addView(v); // erst hinzufügen und fokussieren, dann Alte entfernen (Fokus bleibt rechts)
        p.shown();
        p.focus();
        for (int i = frame.getChildCount() - 2; i >= 0; i--) frame.getChildAt(i).setVisibility(View.GONE);
    }

    // ------------------------------------------------------------------ Senderkacheln

    private void openSenders() {
        LinearLayout col = Ui.col(a);
        bouquetRow = Ui.row(a);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setFocusable(false);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(bouquetRow);
        col.addView(hs, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));
        grid = new TileGrid(a, 140, 112);
        col.addView(grid.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        col.addView(Ui.text(a, "OK: live ansehen      OK lang / Menü: Programm des Senders, Aufnahme planen      Zurück: TV", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        senders = col;
        frame.addView(col);
        Button wait = Ui.button(a, "Lädt …", () -> { });
        bouquetRow.addView(wait);
        wait.requestFocus();
        home.setVisibility(View.GONE);
        final int my = ++gen;
        status("Lade Bouquets …");
        new Thread(() -> {
            List<String[]> bs = null;
            String err = null;
            try { bs = E2.bouquetList(); } catch (Exception e) { err = Sftp.explain(e); }
            final List<String[]> b = bs;
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a) || senders != col) return;
                bouquetRow.removeAllViews();
                if (b == null || b.isEmpty()) {
                    Button retry = Ui.button(a, "↻ Erneut versuchen", () -> { closeSenders(); openSenders(); });
                    bouquetRow.addView(retry);
                    retry.requestFocus();
                    status(error != null ? "Fehler: " + error : "keine Bouquets");
                    return;
                }
                String last = Prefs.sp(a).getString("tvBouquet", "");
                Button first = null, sel = null;
                for (String[] x : b) {
                    Button bt = Ui.button(a, x[0], () -> loadBouquet(x));
                    bt.setTextSize(13);
                    bt.setTag(x[0]);
                    bouquetRow.addView(bt, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
                    if (first == null) first = bt;
                    if (x[1].equals(last)) sel = bt;
                }
                Button pick = sel != null ? sel : first;
                pick.requestFocus();
                pick.performClick();
            });
        }).start();
    }

    private void loadBouquet(String[] b) {
        Prefs.sp(a).edit().putString("tvBouquet", b[1]).apply();
        for (int i = 0; i < bouquetRow.getChildCount(); i++) {
            Button x = (Button) bouquetRow.getChildAt(i);
            if (x.getTag() instanceof String) x.setText((x.getTag().equals(b[0]) ? "● " : "") + x.getTag());
        }
        final int my = ++gen;
        status("Lade " + b[0] + " …");
        grid.set(new ArrayList<>());
        new Thread(() -> {
            List<E2.Service> ss = null;
            String err = null;
            try { ss = E2.serviceList(b[1]); } catch (Exception e) { err = Sftp.explain(e); }
            final List<E2.Service> s = ss;
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a) || senders == null) return;
                if (s == null) { status("Fehler: " + error); return; }
                List<TileGrid.Tile> tiles = new ArrayList<>();
                for (E2.Service x : s) {
                    if (x.marker) continue;
                    TileGrid.Tile t = new TileGrid.Tile(x.name, x.now);
                    t.image = E2.picon(x.ref);
                    t.click = () -> watch(x.name, x.ref);
                    t.longClick = () -> openChannelEpg(x.name, x.ref);
                    tiles.add(t);
                }
                grid.set(tiles);
                status(b[0] + " · " + tiles.size() + " Sender");
                if (!tiles.isEmpty()) grid.grid.requestFocus();
            });
        }).start();
    }

    private void closeSenders() {
        if (senders == null) return;
        gen++;
        home.setVisibility(View.VISIBLE);
        frame.removeView(senders);
        senders = null;
        grid = null;
    }

    // ------------------------------------------------------------------ Zurück / Tasten

    @Override boolean back() {
        if (child != null) {
            if (child.back()) return true;
            View v = child.view();
            child = null;
            View under = frame.getChildAt(frame.getChildCount() - 2);
            if (under != null) under.setVisibility(View.VISIBLE);
            if (under == senders && grid != null) grid.grid.requestFocus();
            else if (returnTo != null) returnTo.requestFocus();
            frame.removeView(v);
            if (senders == null) fillHome();
            else status("Sender");
            return true;
        }
        if (senders != null) {
            home.setVisibility(View.VISIBLE);
            if (returnTo != null) returnTo.requestFocus();
            closeSenders();
            fillHome();
            return true;
        }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (child != null) return child.key(k, e);
        if (senders != null && k == KeyEvent.KEYCODE_MENU && grid.grid.hasFocus()) {
            int i = grid.grid.getSelectedItemPosition();
            if (i >= 0 && i < grid.tiles.size() && grid.tiles.get(i).longClick != null) grid.tiles.get(i).longClick.run();
            return true;
        }
        return false;
    }
}
