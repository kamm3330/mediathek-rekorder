package de.mediathek.rekorder;

import android.app.Dialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import de.mediathek.rekorder.core.Quotes;
import de.mediathek.rekorder.core.Sftp;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Chart: links Indizes, Rohstoffe, Heizöl, Devisen mit aktuellem Kurs und Tagesveränderung; rechts der selbst gezeichnete
 * Kursverlauf (1T … 2J) mit Cursor. Daten: Yahoo-Finance-Chartdaten; Rohstoffe in Euro umgerechnet.
 */
final class ChartPanel extends Panel {
    private static final long FRESH = 5 * 60_000;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Runnable pending;
    private SimpleList list;
    private ChartView chart;
    private TextView name, price, change, info;
    private final Button[] ranges = new Button[Quotes.RANGES.length];
    private int item, range;
    private int gen;
    private long quotesAt;
    private final Map<String, Quotes.Series> cache = new HashMap<>();
    private final Map<String, Long> cacheAt = new HashMap<>();

    ChartPanel(HomeActivity a) {
        super(a);
        item = Math.max(0, Math.min(Quotes.ITEMS.length - 1, Prefs.sp(a).getInt("chartItem", 0)));
        range = Math.max(0, Math.min(Quotes.RANGES.length - 1, Prefs.sp(a).getInt("chartRange2", 5)));
    }

    @Override String title() { return "Chart"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.TOP);
        body.setClipChildren(true);
        list = new SimpleList(a, (i, r) -> { if (i < Quotes.ITEMS.length) chart.requestFocus(); else WebActivity.open(a, "Deutsche Börse – Rohstoffe", "https://live.deutsche-boerse.com/rohstoffe"); },
                (i, r) -> select(i));
        List<SimpleList.Row> rows = new ArrayList<>();
        for (Quotes.Item it : Quotes.ITEMS) rows.add(new SimpleList.Row("▸", it.name, "…"));
        rows.add(new SimpleList.Row("🌐", "Deutsche Börse – Rohstoffe", "Webseite (OK öffnet)"));
        body.addView(list.list, Ui.lp(a, 0, -1, 1, 0, 0, 14, 0));

        LinearLayout right = Ui.col(a);
        right.setBackground(Ui.shape(a, Ui.PANEL, 0));
        right.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 8));
        LinearLayout head = Ui.row(a);
        name = Ui.line(a, 20, Ui.TEXT, true);
        head.addView(name, Ui.lp(a, 0, -2, 1, 0, 0, 10, 0));
        price = Ui.line(a, 24, Ui.TEXT, true);
        head.addView(price, Ui.lp(a, -2, -2, 0, 0, 0, 10, 0));
        change = Ui.line(a, 16, Ui.TEXT, true);
        head.addView(change, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        right.addView(head);
        info = Ui.text(a, "", 12.5f, Ui.MUTED, false);
        info.setMaxLines(2);
        right.addView(info, Ui.lp(a, -1, -2, 0, 0, 2, 0, 6));
        LinearLayout rr = Ui.row(a);
        for (int i = 0; i < ranges.length; i++) {
            final int k = i;
            Button b = Ui.button(a, Quotes.RANGES[i][0], () -> setRange(k));
            b.setTextSize(13);
            b.setMinHeight(Ui.dp(a, 32));
            b.setMinimumHeight(Ui.dp(a, 32));
            b.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0);
            ranges[i] = b;
            rr.addView(b, Ui.lp(a, 0, -2, 1, 0, 0, i < ranges.length - 1 ? 6 : 0, 0));
        }
        Ui.trapEnds(ranges[0], ranges[ranges.length - 1]);
        right.addView(rr, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        chart = new ChartView(a);
        chart.setOnClickListener(v -> fullscreen());
        chart.onCursor = i -> showHead(chart);
        chart.setOnFocusChangeListener((v, f) -> right.setBackground(Ui.shape(a, f ? 0x22FFFFFF : Ui.PANEL, 0)));
        right.addView(chart, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        body.addView(right, Ui.lp(a, 0, -1, 2, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "▲▼: Wert wählen      ►: in den Chart (◄ ► Cursor, ▲ Zeitraum)      OK im Chart: Vollbild      "
                + "Rohstoffe in Euro umgerechnet · Daten: Yahoo Finance, ggf. verzögert", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        list.set(rows, item);
        markRange();
        return p;
    }

    @Override void shown() {
        if (System.currentTimeMillis() - quotesAt > FRESH) loadQuotes();
        load(false);
    }

    @Override void resume() { shown(); }

    @Override void hidden() { if (pending != null) h.removeCallbacks(pending); }

    @Override void focus() { list.list.requestFocus(); }

    @Override boolean back() {
        if (chart.hasFocus() || isRange()) { list.list.requestFocus(); return true; }
        return false;
    }

    private boolean isRange() {
        for (Button b : ranges) if (b.hasFocus()) return true;
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (list.list.hasFocus() && (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_CHANNEL_DOWN)) {
            setRange(Math.max(0, Math.min(ranges.length - 1, range + (k == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : -1))));
            return true;
        }
        return false;
    }

    private void select(int i) {
        if (i >= Quotes.ITEMS.length || i == item && chart.series() != null) return;
        if (pending != null) h.removeCallbacks(pending);
        pending = () -> {
            item = i;
            Prefs.sp(a).edit().putInt("chartItem", i).apply();
            load(false);
        };
        h.postDelayed(pending, 250);
    }

    private void setRange(int r) {
        range = r;
        Prefs.sp(a).edit().putInt("chartRange2", r).apply();
        markRange();
        load(false);
    }

    private void markRange() {
        for (int i = 0; i < ranges.length; i++) {
            ranges[i].setText((i == range ? "● " : "") + Quotes.RANGES[i][0]);
            ranges[i].setBackground(i == range ? Ui.focusBg(a, 0xFF3A5068, Ui.ACCENT, 0) : Ui.focusBg(a, Ui.BTN, Ui.ACCENT, 0));
        }
    }

    // ------------------------------------------------------------------ Daten

    private String key() { return Quotes.ITEMS[item].symbol + "|" + range; }

    private void load(boolean force) {
        final Quotes.Item it = Quotes.ITEMS[item];
        final String[] rg = Quotes.RANGES[range];
        final String k = key();
        final int my = ++gen;
        name.setText(it.name);
        Long at = cacheAt.get(k);
        if (!force && at != null && System.currentTimeMillis() - at < FRESH) {
            show(cache.get(k));
            return;
        }
        chart.message("Lädt " + it.name + " · " + rg[3] + " …");
        status("Lädt …");
        new Thread(() -> {
            Quotes.Series s = null;
            String err = null;
            try {
                s = Quotes.load(it, rg[1], rg[2]);
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final Quotes.Series res = s;
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                if (res == null) {
                    chart.message("Kurse nicht abrufbar: " + error);
                    price.setText("");
                    change.setText("");
                    info.setText("");
                    status("Fehler");
                    return;
                }
                cache.put(k, res);
                cacheAt.put(k, System.currentTimeMillis());
                show(res);
            });
        }, "kurse").start();
    }

    private void show(Quotes.Series s) {
        chart.set(s, Quotes.ITEMS[item].decimals, range);
        showHead(chart);
        status(Quotes.ITEMS[item].name + " · " + Quotes.RANGES[range][3]
                + (s.time > 0 ? " · Stand " + new SimpleDateFormat("dd.MM. HH:mm", Locale.GERMAN).format(new Date(s.time * 1000)) : ""));
    }

    /** Kopf: aktueller Kurs (bzw. Kurs am Cursor) und Veränderungen. */
    private void showHead(ChartView cv) {
        Quotes.Series s = cv.series();
        if (s == null || s.v.length == 0) return;
        Quotes.Item it = Quotes.ITEMS[item];
        int n = s.v.length, c = cv.cursor();
        double v = c >= 0 ? s.v[c] : s.v[n - 1];
        double period = (v / s.base() - 1) * 100;
        price.setText(ChartView.num(v, it.decimals));
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double x : s.v) { min = Math.min(min, x); max = Math.max(max, x); }
        String when = c >= 0 ? new SimpleDateFormat(range <= 2 ? "dd.MM.yyyy HH:mm" : "dd.MM.yyyy", Locale.GERMAN).format(new Date(s.t[c] * 1000)) : "";
        change.setText(String.format(Locale.GERMAN, "%+.2f %%", period));
        change.setTextColor(period >= 0 ? ChartView.UP : ChartView.DOWN);
        info.setText(it.unit + "\n" + (c >= 0 ? when + " · " : "") + (range == 0 ? "zum Vortag: " : "seit Beginn (" + Quotes.RANGES[range][3] + "): ")
                + String.format(Locale.GERMAN, "%+.2f %%", period) + "   Hoch " + ChartView.num(max, it.decimals) + "   Tief " + ChartView.num(min, it.decimals));
    }

    /** Kurs und Tagesveränderung für die Liste links. */
    private void loadQuotes() {
        quotesAt = System.currentTimeMillis();
        new Thread(() -> {
            for (int i = 0; i < Quotes.ITEMS.length; i++) {
                Quotes.Item it = Quotes.ITEMS[i];
                String sub;
                try {
                    Quotes.Series s = Quotes.load(it, "5d", "1d");
                    int n = s.v.length;
                    double last = s.v[n - 1];
                    double pct = it.factor > 0 && n > 1 ? (last / s.v[n - 2] - 1) * 100 : s.dayPct;
                    sub = ChartView.num(last, it.decimals) + (Double.isNaN(pct) ? "" : String.format(Locale.GERMAN, "   %s %+.2f %%", pct >= 0 ? "▲" : "▼", pct));
                } catch (Exception e) {
                    sub = "nicht abrufbar";
                }
                final int idx = i;
                final String text = sub;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a) || idx >= list.rows.size()) return;
                    SimpleList.Row old = list.rows.get(idx);
                    list.rows.set(idx, new SimpleList.Row(old.icon, old.title, text));
                    ((android.widget.BaseAdapter) list.list.getAdapter()).notifyDataSetChanged();
                });
            }
        }, "kursliste").start();
    }

    // ------------------------------------------------------------------ Vollbild

    private void fullscreen() {
        Quotes.Series s = chart.series();
        if (s == null) return;
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout page = Ui.col(a);
        page.setBackgroundColor(Color.BLACK);
        page.setPadding(Ui.dp(a, 30), Ui.dp(a, 16), Ui.dp(a, 30), Ui.dp(a, 10));
        TextView head = Ui.line(a, 20, Color.WHITE, true);
        page.addView(head, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        ChartView big = new ChartView(a);
        page.addView(big, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        TextView hint = Ui.line(a, 12, 0xFF8A8A8A, false);
        hint.setText("◄ ►: Cursor      ▲▼: Zeitraum      Kanal ▲▼: Anfang / Ende      Zurück: schließen");
        page.addView(hint, Ui.lp(a, -1, -2, 0, 0, 6, 0, 0));
        Runnable fill = () -> {
            Quotes.Series cs = cache.get(key());
            if (cs == null) return;
            big.set(cs, Quotes.ITEMS[item].decimals, range);
            head.setText(Quotes.ITEMS[item].name + "   " + Quotes.RANGES[range][3] + "   " + Quotes.ITEMS[item].unit);
        };
        big.onCursor = i -> {
            Quotes.Series cs = big.series();
            if (cs == null) return;
            int c = i >= 0 ? i : cs.v.length - 1;
            head.setText(Quotes.ITEMS[item].name + "   " + Quotes.RANGES[range][3] + "   " + ChartView.num(cs.v[c], Quotes.ITEMS[item].decimals)
                    + "   " + String.format(Locale.GERMAN, "%+.2f %%", (cs.v[c] / cs.base() - 1) * 100) + "   " + Quotes.ITEMS[item].unit);
        };
        fill.run();
        // Zeitraum im Vollbild wechseln: nach dem Laden neu zeichnen
        Runnable poll = new Runnable() {
            @Override public void run() {
                if (!d.isShowing()) return;
                if (cache.get(key()) != big.series()) fill.run();
                h.postDelayed(this, 300);
            }
        };
        d.setContentView(page);
        d.setOnKeyListener((x, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                int r = Math.max(0, Math.min(ranges.length - 1, range + (k == KeyEvent.KEYCODE_DPAD_UP ? 1 : -1)));
                if (r != range) {
                    setRange(r);
                    big.message("Lädt " + Quotes.RANGES[r][3] + " …");
                    head.setText(Quotes.ITEMS[item].name + "   " + Quotes.RANGES[r][3]);
                }
                return true;
            }
            return false;
        });
        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.show();
        big.requestFocus();
        h.postDelayed(poll, 300);
    }
}
