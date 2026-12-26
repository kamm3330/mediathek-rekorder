package de.mediathek.rekorder;

import android.app.Dialog;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Astro;
import de.mediathek.rekorder.core.Solar;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** EARTH: Sonnensystem in 3D mit Planeten, Zwergplaneten, Monden, Ringen und Asteroidengürtel; rechts Angaben zum gewählten Körper. */
final class EarthPanel extends Panel {
    private static final double[] SPEED = {0, 1 / 24.0, 1, 10, 30.4, 365.25, -10, -365.25};
    private static final String[] SPEEDS = {"Live (jetzt)", "1 Stunde je Sekunde", "1 Tag je Sekunde", "10 Tage je Sekunde", "1 Monat je Sekunde", "1 Jahr je Sekunde", "10 Tage je Sekunde rückwärts", "1 Jahr je Sekunde rückwärts"},
            SHORT = {"● Live", "1 Std/s", "1 Tag/s", "10 Tage/s", "1 Monat/s", "1 Jahr/s", "−10 Tage/s", "−1 Jahr/s"};
    private final Handler h = new Handler(Looper.getMainLooper());
    private SolarView view, full;
    private Dialog dialog;
    private Button pick, pause, tempo, scale, names;
    private TextView info, when;
    private ScrollView box;
    private int speed;
    private boolean paused, on;
    private Solar.Body told;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!on) return;
            update();
            h.postDelayed(this, 500);
        }
    };

    EarthPanel(HomeActivity a) { super(a); }

    @Override String title() { return "EARTH"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        pick = MapsPanel.small(a, "", this::choose);
        pause = MapsPanel.small(a, "❚❚", () -> { paused = !paused; time(); });
        tempo = MapsPanel.small(a, "", () -> Ui.choose(a, "Wie schnell soll die Zeit laufen?", SPEEDS, speed, i -> { speed = i; paused = false; time(); }));
        scale = MapsPanel.small(a, "", () -> { cam().real = !cam().real; cam().look(cam().target); update(); });
        names = MapsPanel.small(a, "Namen", () -> cam().names = !cam().names);
        for (Button b : new Button[]{pick, pause, tempo, scale, names}) top.addView(b, Ui.lp(a, -2, -2, 0, 0, 0, 6, 0));
        when = Ui.line(a, 14, Ui.TEXT, false);
        when.setGravity(android.view.Gravity.END);
        top.addView(when, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        View f = FullText.button(a, this::fullscreen);
        top.addView(f, Ui.lp(a, 48, 34, 0, 0, 0, 0, 0));
        Ui.trapEnds(pick, f);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        LinearLayout body = Ui.row(a);
        body.setClipChildren(true);
        view = newView();
        body.addView(view, Ui.lp(a, 0, -1, 3.1f, 0, 0, 12, 0));
        info = Ui.text(a, "", 14, Ui.TEXT, false);
        info.setLineSpacing(0, 1.12f);
        info.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
        box = new ScrollView(a);
        box.setBackground(Ui.focusBg(a, Ui.PANEL, Ui.PANEL, Ui.ACCENT));
        box.setDefaultFocusHighlightEnabled(false);
        box.setFocusable(false);
        box.addView(info);
        body.addView(box, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "◄ ► ▲▼: Kamera drehen      Kanal ▲▼: Zoom      OK: nächster Körper      Zurück: ganzes System / Knöpfe / Leiste", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        time();
        return p;
    }

    private SolarView cam() { return full != null ? full : view; }

    private SolarView newView() {
        SolarView v = new SolarView(a);
        v.setOnClickListener(x -> {
            List<Solar.Body> l = Solar.MAIN;
            Solar.Body b = v.target;
            if (b != null && b.parent != null) b = b.parent;
            int i = b == null ? 0 : (l.indexOf(b) + 1) % l.size();
            v.look(l.get(i));
            update();
        });
        return v;
    }

    private void time() {
        SolarView v = cam();
        v.live = speed == 0 && !paused;
        v.speed = paused ? 0 : SPEED[speed];
        update();
    }

    private void choose() {
        List<Solar.Body> l = new ArrayList<>();
        List<String> t = new ArrayList<>();
        l.add(null);
        t.add("Ganzes Sonnensystem");
        int s = 0;
        for (Solar.Body b : Solar.BODIES) {
            if (b == view.target) s = l.size();
            l.add(b);
            t.add(b.parent == null ? b.name + (b.kind.equals("Zwergplanet") ? "  (Zwergplanet)" : "") : "        ◦ " + b.name);
        }
        Ui.menu(a, "Was ansehen?", t.toArray(new String[0]), s, i -> {
            view.look(l.get(i));
            update();
            view.requestFocus();
        });
    }

    // ------------------------------------------------------------------ Angaben

    private static String dist(double km) {
        return km < 3e6 ? String.format(Locale.GERMAN, "%,.0f km", km) : String.format(Locale.GERMAN, "%,.1f Mio. km", km / 1e6);
    }

    private static String light(double km) {
        double s = km / 299792.458;
        return s < 60 ? String.format(Locale.GERMAN, "%.1f s", s) : s < 3600 ? String.format(Locale.GERMAN, "%.0f min %02.0f s", Math.floor(s / 60), Math.floor(s % 60)) : String.format(Locale.GERMAN, "%.0f h %02.0f min", Math.floor(s / 3600), Math.floor(s % 3600 / 60));
    }

    private void update() {
        SolarView v = cam();
        Solar.Body b = v.target;
        double jd = v.jd;
        pick.setText((b == null ? "Ganzes System" : b.name) + " ▾");
        pause.setText(paused ? "▶" : "❚❚");
        tempo.setText(SHORT[speed] + " ▾");
        scale.setText(v.real ? "Abstände: echt" : "Abstände: gestaucht");
        when.setText(new SimpleDateFormat(speed > 3 ? "dd.MM.yyyy" : "dd.MM.yyyy HH:mm", Locale.GERMAN).format(new Date((long) ((jd - 2440587.5) * 86400000))));
        status(v.real ? "Größen vergrößert" : "Abstände gestaucht, Größen vergrößert");
        StringBuilder t = new StringBuilder();
        if (b == null) {
            t.append("Das Sonnensystem\n\nSonne, 8 Planeten, Zwergplaneten, Monde, Asteroidengürtel (zwischen Mars und Jupiter) und Kuipergürtel (hinter Neptun).\n\nAbstand zur Sonne jetzt");
            for (Solar.Body x : Solar.MAIN) if (x.planet >= 0) t.append("\n• ").append(x.name).append(String.format(Locale.GERMAN, ": %.2f AE", Solar.len(Solar.sun(x, jd))));
            t.append("\n\n1 AE = 149,6 Mio. km (Erde–Sonne)\n\nMit OK von Körper zu Körper springen.");
        } else {
            t.append(b.name).append('\n').append(b.kind).append("\n\nDurchmesser: ").append(String.format(Locale.GERMAN, "%,.0f km", 2 * b.radius));
            if (!b.name.equals("Erde")) t.append(String.format(Locale.GERMAN, "\n(%.3g-mal die Erde)", b.radius / 6371));
            if (b.parent != null) {
                t.append("\nAbstand vom Planeten: ").append(dist(b.orbit)).append("\nUmlauf: ").append(String.format(Locale.GERMAN, "%.2f Tage", Math.abs(b.period))).append(b.period < 0 ? " (rückläufig)" : "");
            } else if (b.planet >= 0) {
                double[] s = Solar.sun(b, jd), e = Solar.sun(Solar.MAIN.get(3), jd);
                double km = Solar.len(s) * Solar.AU, y = Solar.year(b);
                t.append("\nAbstand zur Sonne: ").append(dist(km)).append("\nSonnenlicht braucht: ").append(light(km));
                if (b.planet != 2) t.append("\nAbstand zur Erde: ").append(dist(Solar.len(new double[]{s[0] - e[0], s[1] - e[1], s[2] - e[2]}) * Solar.AU));
                t.append("\nJahr: ").append(y < 800 ? String.format(Locale.GERMAN, "%.0f Tage", y) : String.format(Locale.GERMAN, "%.1f Erdjahre", y / 365.25));
            }
            t.append("\n\n").append(b.info);
            if (!b.moons.isEmpty()) {
                t.append("\n\nHier gezeigt: ");
                for (int i = 0; i < b.moons.size(); i++) t.append(i > 0 ? ", " : "").append(b.moons.get(i).name);
            }
        }
        String n = t.toString();
        if (!n.contentEquals(info.getText())) info.setText(n);
        if (b != told) { told = b; box.scrollTo(0, 0); }
    }

    // ------------------------------------------------------------------

    @Override void shown() {
        on = true;
        view.start();
        h.removeCallbacks(tick);
        tick.run();
    }

    @Override void hidden() {
        if (dialog != null) dialog.dismiss();
        pause();
    }

    @Override void resume() { shown(); }

    @Override void pause() {
        on = false;
        h.removeCallbacks(tick);
        view.stop();
    }

    @Override void focus() { view.requestFocus(); }

    @Override boolean back() {
        if (!view.hasFocus()) return false;
        if (view.target != null) { view.look(null); update(); } else pick.requestFocus();
        return true;
    }

    private void fullscreen() {
        full = newView();
        full.copy(view);
        view.stop();
        dialog = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(full);
        dialog.setOnKeyListener((d, k, e) -> {
            if (k != KeyEvent.KEYCODE_BACK || full == null || full.target == null) return false;
            if (e.getAction() == KeyEvent.ACTION_UP) full.look(null); // erst das ganze System, dann schließen
            return true;
        });
        dialog.setOnDismissListener(x -> {
            view.copy(full);
            full.stop();
            full = null;
            dialog = null;
            if (on) { view.start(); update(); view.requestFocus(); }
        });
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dialog.show();
        full.start();
        full.requestFocus();
    }
}
