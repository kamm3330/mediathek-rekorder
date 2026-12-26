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
    private int gen, quoteGen;
    /** Feste Werte, danach die eigenen (Pref „chartOwn“: [[Name, Kürzel], …]). */
    private final List<Quotes.Item> items = new ArrayList<>();
    private Button add, print;
    private long quotesAt;
    private final Map<String, Quotes.Series> cache = new HashMap<>();
    private final Map<String, Long> cacheAt = new HashMap<>();

    ChartPanel(HomeActivity a) {
        super(a);
        readItems();
        item = Math.max(0, Math.min(items.size() - 1, Prefs.sp(a).getInt("chartItem", 0)));
        range = Math.max(0, Math.min(Quotes.RANGES.length - 1, Prefs.sp(a).getInt("chartRange2", 5)));
    }

    @Override String title() { return "Chart"; }

    // ------------------------------------------------------------------ Eigene Werte

    private void readItems() {
        items.clear();
        items.addAll(java.util.Arrays.asList(Quotes.ITEMS));
        try {
            org.json.JSONArray l = new org.json.JSONArray(Prefs.sp(a).getString("chartOwn", "[]"));
            for (int i = 0; i < l.length(); i++) items.add(new Quotes.Item(l.getJSONArray(i).getString(0), l.getJSONArray(i).getString(1)));
        } catch (org.json.JSONException ignored) { }
    }

    /** Eigene Werte speichern und die Liste neu aufbauen; sel = danach gewählter Wert. */
    private void saveItems(int sel) {
        org.json.JSONArray l = new org.json.JSONArray();
        for (Quotes.Item it : items) if (it.own()) l.put(new org.json.JSONArray().put(it.name).put(it.symbol));
        item = Math.max(0, Math.min(sel, items.size() - 1));
        Prefs.sp(a).edit().putString("chartOwn", l.toString()).putInt("chartItem", item).apply();
        if (pending != null) h.removeCallbacks(pending);
        list.set(rows(), item);
        list.list.requestFocus();
        loadQuotes();
        load(false);
    }

    private List<SimpleList.Row> rows() {
        List<SimpleList.Row> rows = new ArrayList<>();
        for (Quotes.Item it : items) rows.add(new SimpleList.Row(it.own() ? "★" : "▸", it.name, "…"));
        rows.add(new SimpleList.Row("🌐", "Deutsche Börse – Rohstoffe", "Webseite (OK öffnet)"));
        return rows;
    }

    private void addOwn() {
        TilesPanel.ask(a, "Eigener Chart", "Name, ISIN oder Kürzel, z. B. Siemens oder SIE.DE", "Suchen", in -> {
            String q = in.trim();
            if (q.isEmpty()) return;
            status("Suche „" + q + "“ …");
            new Thread(() -> {
                List<String[]> l = new ArrayList<>();
                String err = null;
                try { l = Quotes.search(q); } catch (Exception e) { err = Sftp.explain(e); }
                final List<String[]> res = l;
                final String error = err;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a)) return;
                    status("");
                    if (error != null) { Ui.message(a, "Suche nicht möglich", error); return; }
                    if (res.isEmpty()) { Ui.message(a, "Nichts gefunden", "Zu „" + q + "“ gibt es keinen Wert. Kürzel stehen auf finance.yahoo.com."); return; }
                    String[] t = new String[res.size()];
                    for (int i = 0; i < t.length; i++) t[i] = res.get(i)[0] + "\n" + res.get(i)[1] + "  ·  " + res.get(i)[2];
                    Ui.menu(a, "Welchen Wert hinzufügen?", t, i -> add(res.get(i)[0], res.get(i)[1]));
                });
            }, "wertsuche").start();
        });
    }

    private void add(String n, String symbol) {
        for (int i = 0; i < items.size(); i++) if (items.get(i).symbol.equalsIgnoreCase(symbol)) { saveItems(i); return; }
        items.add(new Quotes.Item(n, symbol));
        saveItems(items.size() - 1);
    }

    private void ownMenu(int i) {
        Quotes.Item it = items.get(i);
        Ui.menu(a, it.name + " (" + it.symbol + ")", new String[]{"Umbenennen …", "Aus der Liste entfernen", "Abbrechen"}, k -> {
            if (k == 0) TilesPanel.ask(a, "Neuer Name", it.name, "Speichern", n -> {
                int at = items.indexOf(it);
                if (n.trim().isEmpty() || at < 0) return;
                items.set(at, new Quotes.Item(n.trim(), it.symbol));
                saveItems(at);
            });
            else if (k == 1) { items.remove(it); saveItems(i - 1); }
        });
    }

    // ------------------------------------------------------------------ Drucken

    private void print() {
        Quotes.Series s = chart.series();
        if (s == null) { Ui.message(a, "Drucken", "Der Chart ist noch nicht geladen."); return; }
        String text = "Kurs: " + price.getText() + "   " + change.getText() + "\n" + info.getText() + "\n\nZeitraum: " + Quotes.RANGES[range][3]
                + (s.time > 0 ? "\nStand: " + new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(new Date(s.time * 1000)) : "") + "\nDaten: Yahoo Finance, ggf. verzögert";
        chart.colors(true); // paper() kehrt die Farben fürs weiße Papier um
        android.graphics.Bitmap pic = Printing.paper(chart, 2f, 1f);
        chart.colors(!Ui.light());
        Printing.document(a, items.get(item).name, text, null, pic, null);
    }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        add = small("＋ Eigener Chart", this::addOwn);
        bar.addView(add, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        print = small("Drucken", this::print);
        bar.addView(print, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        Ui.trapEnds(add, print);
        p.addView(bar, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.TOP);
        body.setClipChildren(true);
        list = new SimpleList(a, (i, r) -> { if (i < items.size()) chart.requestFocus(); else WebActivity.open(a, "Deutsche Börse – Rohstoffe", "https://live.deutsche-boerse.com/rohstoffe"); },
                (i, r) -> select(i));
        list.keep = true;
        list.list.setOnItemLongClickListener((l, v, i, id) -> {
            if (i >= items.size() || !items.get(i).own()) return false;
            ownMenu(i);
            return true;
        });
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
        body.addView(right, Ui.lp(a, 0, -1, 3, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "▲▼: Wert wählen      ►: in den Chart (◄ ► Cursor, ▲ Zeitraum)      OK im Chart: Vollbild      "
                + "★ OK lang: umbenennen/entfernen      Rohstoffe in Euro · Daten: Yahoo Finance, ggf. verzögert", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        list.set(rows(), item);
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
        if (chart.hasFocus() || isRange() || add.hasFocus() || print.hasFocus()) { list.list.requestFocus(); return true; }
        return false;
    }

    private Button small(String t, Runnable r) {
        Button b = Ui.button(a, t, r);
        b.setTextSize(13);
        b.setMinHeight(Ui.dp(a, 32));
        b.setMinimumHeight(Ui.dp(a, 32));
        b.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        return b;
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
        if (i >= items.size() || i == item && chart.series() != null) return;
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

    private String key() { return items.get(item).symbol + "|" + range; }

    private void load(boolean force) {
        final Quotes.Item it = items.get(item);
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
        chart.set(s, dec(items.get(item), s), range);
        showHead(chart);
        status(items.get(item).name + " · " + Quotes.RANGES[range][3]
                + (s.time > 0 ? " · Stand " + new SimpleDateFormat("dd.MM. HH:mm", Locale.GERMAN).format(new Date(s.time * 1000)) : ""));
    }

    /** Kopf: aktueller Kurs (bzw. Kurs am Cursor) und Veränderungen. */
    private void showHead(ChartView cv) {
        Quotes.Series s = cv.series();
        if (s == null || s.v.length == 0) return;
        Quotes.Item it = items.get(item);
        int n = s.v.length, c = cv.cursor();
        double v = c >= 0 ? s.v[c] : s.v[n - 1];
        double period = (v / s.base() - 1) * 100;
        price.setText(ChartView.num(v, dec(it, s)));
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (double x : s.v) { min = Math.min(min, x); max = Math.max(max, x); }
        String when = c >= 0 ? new SimpleDateFormat(range <= 2 ? "dd.MM.yyyy HH:mm" : "dd.MM.yyyy", Locale.GERMAN).format(new Date(s.t[c] * 1000)) : "";
        change.setText(String.format(Locale.GERMAN, "%+.2f %%", period));
        change.setTextColor(period >= 0 ? ChartView.UP : ChartView.DOWN);
        info.setText(unit(it, s) + "\n" + (c >= 0 ? when + " · " : "") + (range == 0 ? "zum Vortag: " : "seit Beginn (" + Quotes.RANGES[range][3] + "): ")
                + String.format(Locale.GERMAN, "%+.2f %%", period) + "   Hoch " + ChartView.num(max, dec(it, s)) + "   Tief " + ChartView.num(min, dec(it, s)));
    }

    private static String unit(Quotes.Item it, Quotes.Series s) { return it.own() ? (s.currency.isEmpty() ? "" : s.currency + "  ·  ") + it.symbol : it.unit; }

    private static int dec(Quotes.Item it, Quotes.Series s) { return it.decimals(s.v[s.v.length - 1]); }

    /** Kurs und Tagesveränderung für die Liste links. */
    private void loadQuotes() {
        quotesAt = System.currentTimeMillis();
        final int my = ++quoteGen;
        final List<Quotes.Item> all = new ArrayList<>(items);
        new Thread(() -> {
            for (int i = 0; i < all.size(); i++) {
                if (my != quoteGen) return;
                Quotes.Item it = all.get(i);
                String sub;
                try {
                    Quotes.Series s = Quotes.load(it, "5d", "1d");
                    int n = s.v.length;
                    double last = s.v[n - 1];
                    double pct = (it.factor > 0 || Double.isNaN(s.dayPct) || it.own()) && n > 1 ? (last / s.v[n - 2] - 1) * 100 : s.dayPct;
                    sub = ChartView.num(last, it.decimals(last)) + (Double.isNaN(pct) ? "" : String.format(Locale.GERMAN, "   %s %+.2f %%", pct >= 0 ? "▲" : "▼", pct));
                } catch (Exception e) {
                    sub = "nicht abrufbar";
                }
                final int idx = i;
                final String text = sub;
                a.runOnUiThread(() -> {
                    if (my != quoteGen || !Ui.alive(a) || idx >= list.rows.size()) return;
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
        big.colors(true); // Vollbild ist immer schwarz
        page.addView(big, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        TextView hint = Ui.line(a, 12, 0xFF8A8A8A, false);
        hint.setText("◄ ►: Cursor      ▲▼: Zeitraum      Kanal ▲▼: Anfang / Ende      Zurück: schließen");
        page.addView(hint, Ui.lp(a, -1, -2, 0, 0, 6, 0, 0));
        Runnable fill = () -> {
            Quotes.Series cs = cache.get(key());
            if (cs == null) return;
            big.set(cs, dec(items.get(item), cs), range);
            head.setText(items.get(item).name + "   " + Quotes.RANGES[range][3] + "   " + unit(items.get(item), cs));
        };
        big.onCursor = i -> {
            Quotes.Series cs = big.series();
            if (cs == null) return;
            int c = i >= 0 ? i : cs.v.length - 1;
            head.setText(items.get(item).name + "   " + Quotes.RANGES[range][3] + "   " + ChartView.num(cs.v[c], dec(items.get(item), cs))
                    + "   " + String.format(Locale.GERMAN, "%+.2f %%", (cs.v[c] / cs.base() - 1) * 100) + "   " + unit(items.get(item), cs));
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
                    head.setText(items.get(item).name + "   " + Quotes.RANGES[r][3]);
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
