package de.mediathek.rekorder;

import android.app.Dialog;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Astro;
import de.mediathek.rekorder.core.Jpl;
import de.mediathek.rekorder.core.Sftp;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** SKY: Sternenhimmel über dem eigenen Standort, live oder zu einer anderen Zeit; rechts Angaben zum gewählten Objekt. */
final class SkyPanel extends Panel {
    private static final long EVERY = 10_000, H = 3_600_000L;
    private final Handler h = new Handler(Looper.getMainLooper());
    private SkyView sky, full;
    private Dialog dialog;
    private TextView when, info;
    private ScrollView infoBox;
    private Button place, now, mode, lines, find;
    /** Abweichung von der jetzigen Zeit (0 = live). */
    private long offset;
    private boolean on;
    private int gen;
    private String jplFor = "", jplText = "";
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!on) return;
            update();
            h.postDelayed(this, EVERY);
        }
    };

    SkyPanel(HomeActivity a) { super(a); }

    @Override String title() { return "SKY"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        place = small("", () -> SkyPlace.ask(a, () -> { jplFor = ""; update(); }));
        place.setMaxWidth(Ui.dp(a, 170));
        Button back = small("− 1 Std", () -> shift(-H)), fwd = small("+ 1 Std", () -> shift(H));
        now = small("Jetzt", () -> { offset = 0; jplFor = ""; update(); });
        mode = small("", () -> { if (sky.isWhole()) sky.horizonView(180); else sky.whole(); });
        lines = small("Sternbilder", () -> { sky.showLines = !sky.showLines; Prefs.sp(a).edit().putBoolean("skyLines", sky.showLines).apply(); sky.invalidate(); });
        find = small("Suchen ▾", this::find);
        View fullBtn = FullText.button(a, this::fullscreen);
        for (Button b : new Button[]{place, back, now, fwd, mode, lines, find}) top.addView(b, Ui.lp(a, -2, -2, 0, 0, 0, 6, 0));
        when = Ui.line(a, 14, Ui.TEXT, false);
        when.setGravity(android.view.Gravity.END);
        top.addView(when, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        top.addView(fullBtn, Ui.lp(a, 48, 34, 0, 0, 0, 0, 0));
        Ui.trapEnds(place, fullBtn);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));

        LinearLayout body = Ui.row(a);
        body.setClipChildren(true);
        sky = newSky();
        sky.horizonView(180);
        sky.showLines = Prefs.sp(a).getBoolean("skyLines", true);
        FrameLayout f = new FrameLayout(a);
        f.addView(sky, new FrameLayout.LayoutParams(-1, -1));
        body.addView(f, Ui.lp(a, 0, -1, 3.1f, 0, 0, 12, 0));
        info = Ui.text(a, "", 14, Ui.TEXT, false);
        info.setLineSpacing(0, 1.12f);
        info.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
        infoBox = new ScrollView(a);
        infoBox.setBackground(Ui.shape(a, Ui.PANEL, 0));
        infoBox.setFocusable(false);
        infoBox.addView(info);
        body.addView(infoBox, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "◄ ►: drehen      ▲▼: höher / tiefer      Kanal ▲▼: Zoom      OK: Objekt in der Bildmitte      Zurück: Knöpfe / Leiste", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        sky.onMove = this::moved;
        new Thread(() -> {
            try {
                SkyView.Data d = SkyView.data(a);
                a.runOnUiThread(() -> { sky.set(d); if (on) update(); });
            } catch (Exception e) {
                a.runOnUiThread(() -> sky.message("Sterndaten nicht lesbar: " + e.getMessage()));
            }
        }, "sky").start();
        return p;
    }

    private SkyView newSky() {
        SkyView v = new SkyView(a);
        v.setOnClickListener(x -> {
            SkyView.Target t = v.nearest();
            sky.target = t;
            v.target = t;
            v.invalidate();
            update();
        });
        return v;
    }

    private Button small(String t, Runnable r) {
        Button b = Ui.button(a, t, r);
        b.setTextSize(13);
        b.setMinHeight(Ui.dp(a, 34));
        b.setMinimumHeight(Ui.dp(a, 34));
        b.setPadding(Ui.dp(a, 9), 0, Ui.dp(a, 9), 0);
        return b;
    }

    private void shift(long ms) { offset += ms; jplFor = ""; update(); }

    private void moved() {
        mode.setText(sky.isWhole() ? "Horizont" : "Ganzer Himmel");
        status("Blick nach " + Astro.direction(Math.toRadians(sky.az)) + " · " + Math.round(sky.alt) + "° hoch · Bild " + Math.round(sky.fov) + "°");
    }

    @Override void shown() {
        on = true;
        h.removeCallbacks(tick);
        tick.run();
        moved();
    }

    @Override void hidden() {
        on = false;
        gen++;
        h.removeCallbacks(tick);
        if (dialog != null) dialog.dismiss();
    }

    @Override void resume() { shown(); }

    @Override void pause() {
        on = false;
        h.removeCallbacks(tick);
    }

    @Override void focus() { sky.requestFocus(); }

    @Override boolean back() {
        if (!sky.hasFocus()) return false;
        if (sky.target != null) { // erst die Auswahl aufheben, dann zu den Knöpfen, dann zur Leiste
            sky.target = null;
            update();
        } else {
            place.requestFocus();
        }
        return true;
    }

    // ------------------------------------------------------------------ Zeit, Angaben

    private long time() { return System.currentTimeMillis() + offset; }

    private void update() {
        double la = SkyPlace.lat(a), lo = SkyPlace.lon(a);
        long t = time();
        sky.setTime(t, la, lo);
        if (full != null) { full.setTime(t, la, lo); full.target = sky.target; full.invalidate(); }
        place.setText("⌖ " + SkyPlace.name(a));
        now.setText(offset == 0 ? "● Live" : "Jetzt");
        when.setText(new SimpleDateFormat("EE dd.MM. HH:mm", Locale.GERMAN).format(new Date(t)));
        if (!sky.ready()) return;
        final int my = ++gen;
        final SkyView.Target tg = sky.target;
        final double[] w = tg == null ? null : sky.where(tg);
        final List<Astro.Body> bodies = sky.bodies();
        new Thread(() -> {
            String s = tg == null ? overview(bodies, t, la, lo) : details(tg, w, bodies, t, la, lo);
            a.runOnUiThread(() -> { if (my == gen && on) info.setText(s); });
            if (tg == null || tg.body < 0 || jplFor.equals(tg.name)) return;
            jplFor = tg.name; // einmal je Objekt und eingestellter Zeit
            jplText = "";
            String j;
            try {
                Jpl.Info i = Jpl.info(tg.body, t, la, lo);
                j = "\n\nJPL Horizons (NASA)\n" + String.format(Locale.GERMAN, "Azimut %.2f°, Höhe %.2f°\nHelligkeit %.2f mag\n%sDurchmesser %.1f″\nEntfernung %s\n%s mit %.1f km/s",
                        i.az, i.alt, i.mag, tg.body == Astro.SUN ? "" : String.format(Locale.GERMAN, "beleuchtet %.1f %%\n", i.lit), i.diam, distance(i.km),
                        i.speed < 0 ? "nähert sich" : "entfernt sich", Math.abs(i.speed));
                for (SkyView.Con c : sky.sky().cons) if (c.id.equals(i.con)) { j += "\nSternbild " + c.name; break; }
            } catch (Exception e) {
                j = "\n\n(JPL Horizons nicht erreichbar: " + Sftp.explain(e) + ")";
            }
            final String text = j;
            a.runOnUiThread(() -> {
                if (!jplFor.equals(tg.name) || sky.target != tg) return;
                jplText = text;
                if (on) info.setText(s + text);
            });
        }, "sky-info").start();
    }

    private static String clock(double ms) { return ms == 0 ? "–" : new SimpleDateFormat("HH:mm", Locale.GERMAN).format(new Date((long) ms)); }

    private static String distance(double km) {
        return km < 3e6 ? String.format(Locale.GERMAN, "%,.0f km", km) : String.format(Locale.GERMAN, "%,.1f Mio. km", km / 1e6);
    }

    private static String height(double az, double alt) {
        return alt < 0 ? "unter dem Horizont" : Math.round(alt) + "° hoch im " + Astro.direction(az);
    }

    private static String overview(List<Astro.Body> l, long t, double la, double lo) {
        double a = Math.toRadians(la), o = Math.toRadians(lo);
        double[] s = Astro.riseSet(0, t, a, o), m = Astro.riseSet(1, t, a, o);
        Astro.Body sun = l.get(0), moon = l.get(1);
        double sa = Math.toDegrees(sun.alt);
        StringBuilder b = new StringBuilder(sa > -0.8 ? "☀ Tag" : sa > -6 ? "Bürgerliche Dämmerung" : sa > -12 ? "Nautische Dämmerung" : sa > -18 ? "Astronomische Dämmerung" : "☾ Nacht");
        b.append("\nSonne: Aufgang ").append(clock(s[0])).append(", Untergang ").append(clock(s[1]));
        b.append("\n\nMond\n").append(Astro.moonPhase(moon.phase)).append(", ").append(Math.round(moon.lit * 100)).append(" %\n").append(height(moon.az, Math.toDegrees(moon.alt)))
                .append("\nAufgang ").append(clock(m[0])).append(", Untergang ").append(clock(m[1]));
        b.append("\n\nPlaneten über dem Horizont");
        int n = 0;
        for (int i = 2; i < l.size(); i++) {
            Astro.Body p = l.get(i);
            if (p.alt <= 0) continue;
            n++;
            b.append("\n• ").append(p.name).append(": ").append(Math.round(Math.toDegrees(p.alt))).append("° ").append(Astro.direction(p.az)).append(i >= 7 ? " (Fernglas)" : "");
        }
        if (n == 0) b.append("\nkeine");
        return b.toString();
    }

    private String details(SkyView.Target g, double[] w, List<Astro.Body> l, long t, double la, double lo) {
        StringBuilder b = new StringBuilder(g.name).append('\n').append(g.kind).append("\n\n").append(height(Math.toRadians(w[0]), w[1]))
                .append(String.format(Locale.GERMAN, "\nAzimut %.0f°, Höhe %.0f°", w[0], w[1]));
        if (g.body < 0) {
            if (g.mag > -9) b.append(String.format(Locale.GERMAN, "\nHelligkeit %.1f mag", g.mag));
            return b.toString();
        }
        Astro.Body o = l.get(g.body);
        double[] r = Astro.riseSet(g.body, t, Math.toRadians(la), Math.toRadians(lo));
        b.append("\nAufgang ").append(clock(r[0])).append("\nUntergang ").append(clock(r[1])).append("\nam höchsten ").append(clock(r[2]))
                .append(" (").append(Math.round(r[3])).append("°)");
        if (g.body == Astro.MOON) b.append("\n").append(Astro.moonPhase(o.phase)).append(", ").append(Math.round(o.lit * 100)).append(" % beleuchtet");
        b.append("\nEntfernung ").append(distance(o.km));
        return b + (jplFor.equals(g.name) ? jplText : "");
    }

    // ------------------------------------------------------------------ Objekt suchen

    private void find() {
        if (!sky.ready()) return;
        Ui.menu(a, "Was suchen?", new String[]{"Sonne, Mond und Planeten", "Sternbilder", "Helle Sterne"}, k -> {
            List<SkyView.Target> l = new ArrayList<>();
            SkyView.Data d = sky.sky();
            if (k == 0) for (int i = 0; i < Astro.NAMES.length; i++) l.add(sky.body(i));
            else if (k == 1) {
                for (SkyView.Con c : d.cons) l.add(new SkyView.Target(c.name, "Sternbild (" + c.id + ")", -1, c.v, -99));
            } else for (int i = 0; i < d.stars && d.mag[i] < 3; i++) if (!d.name[i].isEmpty()) l.add(sky.star(i));
            if (k > 0) {
                java.text.Collator col = java.text.Collator.getInstance(Locale.GERMAN);
                l.sort((x, y) -> col.compare(x.name, y.name));
            }
            String[] t = new String[l.size()];
            for (int i = 0; i < t.length; i++) {
                double[] w = sky.where(l.get(i));
                t[i] = l.get(i).name + (w[1] < 0 ? "   (unter dem Horizont)" : "   " + Math.round(w[1]) + "° " + Astro.direction(Math.toRadians(w[0])));
            }
            Ui.menu(a, "Suchen", t, i -> {
                sky.lookAt(l.get(i));
                update();
                sky.requestFocus();
            });
        });
    }

    // ------------------------------------------------------------------ Vollbild

    private void fullscreen() {
        if (!sky.ready()) return;
        full = newSky();
        full.set(sky.sky());
        full.showLines = sky.showLines;
        full.az = sky.az;
        full.alt = sky.alt;
        full.fov = sky.fov;
        full.setTime(time(), SkyPlace.lat(a), SkyPlace.lon(a));
        full.target = sky.target;
        dialog = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(full);
        dialog.setOnKeyListener((x, k, e) -> k == KeyEvent.KEYCODE_DPAD_UP && full != null && full.alt >= 90); // ▲ hat hier keine Knöpfe
        dialog.setOnDismissListener(x -> {
            sky.az = full.az;
            sky.alt = full.alt;
            sky.fov = full.fov;
            full = null;
            dialog = null;
            sky.moved();
        });
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dialog.show();
        full.requestFocus();
    }
}
