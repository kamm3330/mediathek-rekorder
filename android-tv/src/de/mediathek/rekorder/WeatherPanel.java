package de.mediathek.rekorder;

import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Astro;
import de.mediathek.rekorder.core.Dwd;
import de.mediathek.rekorder.core.Sftp;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Wetter: oben Vorhersage des Deutschen Wetterdienstes für den Standort mit Sonne und Mond, darunter die Wetterbilder
 * (Adressen in den Einstellungen) als Kacheln; OK zeigt ein Bild im Vollbild. GIF-Filme laufen.
 */
final class WeatherPanel extends Panel {
    private static final long REFRESH = 10 * 60_000;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable refresh = () -> { showPlace(); loadDwd(); load(); };
    private ScrollView sv;
    private LinearLayout tiles, hours, days, warn;
    private Button place;
    private TextView icon, temp, now, sun, moon;
    /** Vorhersage: gilt für diesen Standort. */
    private String placeFor = "";
    private long dwdAt;
    private int dwdGen;
    private final List<ImageView> views = new ArrayList<>();
    private final List<String> urls = new ArrayList<>();
    private long loadedAt;
    private String loadedFor = "";
    private int gen;

    WeatherPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Wetter"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 6), Ui.dp(a, 4), Ui.dp(a, 6), Ui.dp(a, 8));

        LinearLayout top = Ui.row(a);
        LinearLayout left = card();
        LinearLayout line = Ui.row(a);
        icon = Ui.text(a, "", 34, Ui.TEXT, false);
        line.addView(icon, Ui.lp(a, -2, -2, 0, 0, 0, 10, 0));
        temp = Ui.text(a, "", 30, Ui.TEXT, false);
        line.addView(temp, Ui.lp(a, -2, -2, 0, 0, 0, 12, 0));
        now = Ui.text(a, "", 12.5f, Ui.MUTED, false);
        line.addView(now, Ui.lp(a, 0, -2, 1, 0, 0, 0, 0));
        left.addView(line);
        place = Ui.button(a, "", () -> SkyPlace.ask(a, () -> { showPlace(); loadDwd(); }));
        place.setTextSize(13);
        place.setMinHeight(Ui.dp(a, 32));
        place.setMinimumHeight(Ui.dp(a, 32));
        place.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
        left.addView(place, Ui.lp(a, -2, -2, 0, 0, 6, 0, 0));
        top.addView(left, Ui.lp(a, 0, -1, 1.35f, 0, 0, 10, 0));
        LinearLayout right = card();
        right.setOrientation(LinearLayout.HORIZONTAL);
        sun = Ui.text(a, "", 13, Ui.TEXT, false);
        right.addView(sun, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        moon = Ui.text(a, "", 13, Ui.TEXT, false);
        right.addView(moon, Ui.lp(a, 0, -2, 1, 0, 0, 0, 0));
        top.addView(right, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        box.addView(top);
        warn = Ui.col(a);
        box.addView(warn);
        hours = Ui.row(a);
        hours.setBackground(Ui.shape(a, Ui.PANEL, 0));
        box.addView(hours, Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        days = Ui.row(a);
        box.addView(days, Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        tiles = Ui.row(a);
        box.addView(tiles, Ui.lp(a, -1, -2, 0, 0, 10, 0, 0));

        sv = new ScrollView(a);
        sv.setFocusable(false);
        sv.setScrollbarFadingEnabled(false);
        sv.addView(box);
        p.setClipChildren(true); // Kacheln nicht über die Hinweiszeile zeichnen
        View.OnLayoutChangeListener l = (v, x1, y1, x2, y2, ox1, oy1, ox2, oy2) -> { if (y2 - y1 != oy2 - oy1) sv.post(this::fit); };
        sv.addOnLayoutChangeListener(l);
        box.addOnLayoutChangeListener(l);
        p.addView(sv, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK auf ein Bild: Vollbild mit Zoom      Bild-Adressen: Einstellungen › „Wetter: 4 Bild-Adressen“      Quelle: Deutscher Wetterdienst", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    private static final int LOW = 135, HIGH = 270;

    /** Kacheln so hoch, dass sie den Platz unter der Vorhersage ausfüllen (hängt von Bildschirm und Schriftgröße ab). */
    private void fit() {
        int room = sv.getHeight() - tiles.getTop() - Ui.dp(a, 16); // Rand oben und unten
        int high = Math.max(Ui.dp(a, LOW), Math.min(Ui.dp(a, HIGH), room));
        for (int i = 0; i < tiles.getChildCount(); i++) {
            View v = tiles.getChildAt(i);
            if (v.getLayoutParams().height != high) { v.getLayoutParams().height = high; v.requestLayout(); }
        }
    }

    private LinearLayout card() {
        LinearLayout l = Ui.col(a);
        l.setBackground(Ui.shape(a, Ui.PANEL, 0));
        l.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
        return l;
    }

    @Override void shown() {
        showPlace();
        if (!placeKey().equals(placeFor) || System.currentTimeMillis() - dwdAt > REFRESH) loadDwd();
        String now = String.join("\n", Prefs.weather(a));
        if (!now.equals(loadedFor) || System.currentTimeMillis() - loadedAt > REFRESH) load();
        else { startAnim(true); schedule(); }
    }

    @Override void hidden() {
        h.removeCallbacks(refresh);
        startAnim(false);
    }

    @Override void resume() { shown(); }

    @Override void pause() { hidden(); }

    @Override void focus() { place.requestFocus(); }

    // ------------------------------------------------------------------ Vorhersage, Sonne und Mond

    private String placeKey() { return SkyPlace.lat(a) + "," + SkyPlace.lon(a); }

    private void showPlace() {
        place.setText("Standort: " + SkyPlace.name(a) + " …");
        double la = Math.toRadians(SkyPlace.lat(a)), lo = Math.toRadians(SkyPlace.lon(a));
        long t = System.currentTimeMillis();
        long day = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        double[] s = Astro.riseSet(Astro.SUN, day, la, lo), m = Astro.riseSet(Astro.MOON, day, la, lo);
        Astro.Body b = Astro.body(Astro.MOON, Astro.jd(t), la, lo);
        long len = Math.round((s[1] - s[0]) / 60000);
        sun.setText("☀️ Sonne\n↑ Aufgang  " + clock(s[0]) + "\n↓ Untergang  " + clock(s[1])
                + (s[0] > 0 && s[1] > s[0] ? "\nTageslänge " + len / 60 + " h " + len % 60 + " min" : ""));
        String[] pic = {"🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘"};
        moon.setText(pic[(int) Math.floor((Math.toDegrees(b.phase) + 22.5) / 45) % 8] + " Mond\n↑ Aufgang  " + clock(m[0]) + "\n↓ Untergang  " + clock(m[1])
                + "\n" + Astro.moonPhase(b.phase) + ", " + Math.round(b.lit * 100) + " %");
    }

    private static String clock(double ms) {
        return ms <= 0 ? "heute keiner" : new SimpleDateFormat("HH:mm", Locale.GERMAN).format(new Date(Math.round(ms)));
    }

    private void loadDwd() {
        final int my = ++dwdGen;
        final String key = placeKey();
        if (!key.equals(placeFor)) message("Vorhersage wird geladen …");
        double la = SkyPlace.lat(a), lo = SkyPlace.lon(a);
        new Thread(() -> {
            Dwd.Report r = null;
            String err = null;
            try (java.io.InputStream in = a.getAssets().open("dwd-stationen.txt")) { r = Dwd.load(in, la, lo); } catch (Exception e) { err = Sftp.explain(e); }
            final Dwd.Report res = r;
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != dwdGen || !Ui.alive(a)) return;
                if (res == null) {
                    if (!key.equals(placeFor)) message("Vorhersage nicht abrufbar: " + error);
                    return;
                }
                placeFor = key;
                dwdAt = System.currentTimeMillis();
                show(res);
            });
        }, "dwd").start();
    }

    private void message(String t) {
        icon.setText("");
        temp.setText("");
        now.setText(t);
        boolean f = warn.hasFocus();
        warn.removeAllViews();
        if (f) place.requestFocus();
        hours.removeAllViews();
        days.removeAllViews();
    }

    private static String num(double v, String fmt, String unit) { return Double.isNaN(v) ? "–" : String.format(Locale.GERMAN, fmt, v) + unit; }

    /** Uhrzeit der Station = Uhrzeit des Geräts; die Vorhersage gilt für die nähere Umgebung. */
    private void show(Dwd.Report r) {
        message("");
        long t = System.currentTimeMillis();
        int first = 0;
        while (first + 1 < r.hours.size() && r.hours.get(first + 1).t <= t) first++;
        Dwd.Day today = r.days.get(0);
        if (!r.hours.isEmpty()) {
            Dwd.Hour x = r.hours.get(first);
            String[] ic = Dwd.icon(x.icon, x.day);
            icon.setText(ic[0]);
            temp.setText(num(x.temp, "%.0f", " °C"));
            now.setText(ic[1] + "\nLuftfeuchte " + num(x.humidity, "%.0f", " %") + " · " + num(x.pressure, "%.0f", " hPa")
                    + "\nWind " + num(today.wind, "%.0f", " km/h") + (Double.isNaN(today.dir) ? "" : " aus " + Astro.direction(Math.toRadians(today.dir))) + ", Böen " + num(today.gust, "%.0f", " km/h")
                    + "\nStation " + r.station.name + " (" + Math.round(r.station.km) + " km)");
        }
        for (Dwd.Warning w : r.warnings) {
            SimpleDateFormat f = new SimpleDateFormat("EE HH:mm", Locale.GERMAN);
            String span = w.start > 0 ? f.format(new Date(w.start)) + (w.end > 0 ? " – " + f.format(new Date(w.end)) : "") : "";
            Button b = Ui.button(a, "⚠ " + w.title + (span.isEmpty() ? "" : "   (" + span + ")"), () -> Ui.message(a, w.title, (span.isEmpty() ? "" : span + "\n\n") + w.text));
            b.setTextSize(13);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setBackground(Ui.focusBg(a, w.level >= 3 ? 0xFFB3261E : 0xFF9A5B00, Ui.ACCENT, 0));
            b.setTextColor(0xFFFFFFFF);
            warn.addView(b, Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        }
        SimpleDateFormat hf = new SimpleDateFormat("HH:mm", Locale.GERMAN);
        for (int i = 0; i < 12 && first + i * 2 < r.hours.size(); i++) {
            Dwd.Hour x = r.hours.get(first + i * 2);
            double rain = x.rain + (first + i * 2 + 1 < r.hours.size() ? r.hours.get(first + i * 2 + 1).rain : 0);
            cell(hours, i == 0 ? "jetzt" : hf.format(new Date(x.t)), Dwd.icon(x.icon, x.day)[0], num(x.temp, "%.0f", "°"), rain > 0 ? num(rain, "%.1f", " mm") : "", false);
        }
        for (int i = 0; i < Math.min(8, r.days.size()); i++) {
            Dwd.Day d = r.days.get(i);
            String n = d.date;
            try { n = i == 0 ? "Heute" : java.time.LocalDate.parse(d.date).format(java.time.format.DateTimeFormatter.ofPattern("EE d.M.", Locale.GERMAN)); } catch (RuntimeException ignored) { }
            cell(days, n, Dwd.icon(d.icon, true)[0], num(d.max, "%.0f", "°") + " / " + num(d.min, "%.0f", "°"),
                    "💧 " + num(d.rain, "%.1f", " mm") + "\n☀ " + num(d.sun, "%.0f", " h") + "\n💨 " + num(d.gust, "%.0f", " km/h"), true);
        }
    }

    private void cell(LinearLayout to, String head, String pic, String value, String sub, boolean box) {
        LinearLayout c = Ui.col(a);
        c.setPadding(Ui.dp(a, 2), Ui.dp(a, 5), Ui.dp(a, 2), Ui.dp(a, 5));
        if (box) c.setBackground(Ui.shape(a, Ui.PANEL, 0));
        for (int i = 0; i < 4; i++) {
            TextView t = Ui.text(a, i == 0 ? head : i == 1 ? pic : i == 2 ? value : sub, i == 1 ? 19 : i == 2 ? 14 : 11, i == 0 || i == 3 ? Ui.MUTED : Ui.TEXT, i == 2);
            t.setGravity(Gravity.CENTER);
            c.addView(t, Ui.lp(a, -1, -2, 0, 0, 0, 0, 0));
        }
        to.addView(c, Ui.lp(a, 0, -1, 1, box ? 3 : 0, 0, box ? 3 : 0, 0));
    }

    // ------------------------------------------------------------------ Bilder als Kacheln

    /** Name der Kachel aus der Adresse, z. B. „vhs_hes_uebermorgenfrueh.jpg“ → „Übermorgen früh“. */
    static String label(String url) {
        String n = url.replaceFirst("[?#].*$", "").replaceFirst("^.*/", "").replaceFirst("\\.\\w+$", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("vhs_\\w+_(heute|morgen|uebermorgen)(frueh|mittag|spaet|abend|nacht)").matcher(n);
        if (m.matches()) return (m.group(1).equals("uebermorgen") ? "Übermorgen" : m.group(1).equals("morgen") ? "Morgen" : "Heute") + " " + m.group(2).replace("ue", "ü").replace("ae", "ä");
        if (n.toLowerCase(Locale.ROOT).startsWith("radarfilm")) return "Radarfilm";
        return n.isEmpty() ? url.replaceFirst("^https?://", "") : n.replace('_', ' ');
    }

    private void schedule() {
        h.removeCallbacks(refresh);
        h.postDelayed(refresh, REFRESH);
    }

    private void startAnim(boolean on) {
        for (ImageView v : views) {
            Drawable d = v.getDrawable();
            if (d instanceof Animatable) { if (on) ((Animatable) d).start(); else ((Animatable) d).stop(); }
        }
    }

    private void load() {
        final int my = ++gen;
        String[] all = Prefs.weather(a);
        loadedFor = String.join("\n", all);
        loadedAt = System.currentTimeMillis();
        urls.clear();
        for (String u : all) if (u.startsWith("http")) urls.add(u);
        boolean rebuild = views.size() != urls.size();
        if (rebuild) {
            startAnim(false);
            boolean f = tiles.hasFocus();
            tiles.removeAllViews();
            views.clear();
            for (int i = 0; i < urls.size(); i++) {
                final int k = i;
                TileGrid.Tile t = new TileGrid.Tile("", "");
                t.click = () -> fullscreen(k);
                t.custom = (img, fallback) -> views.add(img);
                tiles.addView(TileGrid.single(a, t, 170, LOW), Ui.lp(a, 0, LOW, 1, 4, 4, 4, 4));
            }
            if (f) place.requestFocus();
            tiles.post(this::fit);
        }
        for (int i = 0; i < urls.size(); i++) ((TextView) ((LinearLayout) tiles.getChildAt(i)).getChildAt(2)).setText(label(urls.get(i)));
        if (urls.isEmpty()) { status(""); return; }
        status("Lädt …");
        int width = Math.max(800, a.getResources().getDisplayMetrics().widthPixels);
        int[] left = {urls.size()}, bad = {0};
        for (int i = 0; i < urls.size(); i++) {
            final int idx = i;
            final String u = urls.get(i);
            new Thread(() -> {
                Drawable d = null;
                String err = null;
                try {
                    d = AnimImg.fetch(a.getResources(), AnimImg.fresh(u), width);
                } catch (Exception | OutOfMemoryError e) {
                    err = e instanceof Exception ? Sftp.explain((Exception) e) : "zu groß";
                }
                final Drawable dr = d;
                final String error = err;
                a.runOnUiThread(() -> {
                    if (my != gen || !Ui.alive(a) || idx >= views.size()) return;
                    ImageView v = views.get(idx);
                    Drawable old = v.getDrawable();
                    if (old instanceof Animatable) ((Animatable) old).stop();
                    if (dr != null) {
                        v.setImageDrawable(dr);
                        if (dr instanceof Animatable && visible()) ((Animatable) dr).start();
                    } else {
                        bad[0]++;
                        v.setImageDrawable(null);
                        v.setContentDescription(error);
                    }
                    if (--left[0] == 0) {
                        String time = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMAN).format(new java.util.Date());
                        status((bad[0] > 0 ? bad[0] + " von " + urls.size() + " Bildern nicht ladbar · " : "") + "Stand " + time);
                    }
                });
            }, "wetter").start();
        }
        schedule();
    }

    private void fullscreen(int start) {
        if (start >= urls.size()) return;
        List<String> u = new ArrayList<>(urls);
        ZoomFull.show(a, "Wetter", new ZoomFull.Pager() {
            @Override public int count() { return u.size(); }
            @Override public Drawable render(int page, int w) throws Exception { return AnimImg.fetch(a.getResources(), AnimImg.fresh(u.get(page)), w); }
            @Override public boolean rerender() { return false; }
        }, start);
    }
}
