package de.mediathek.rekorder;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import de.mediathek.rekorder.saver.PlotView;
import de.mediathek.rekorder.saver.SaverView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Bildschirmschoner: startet, wenn in der App einige Minuten keine Taste kam. Nicht bei laufendem Video, Diashow oder offener
 * Tastatur; bei angehaltenem Film und bei Ton im Hintergrund schon. Er liegt als Fenster über der Seite, darunter bleibt alles, wie es war.
 */
final class ScreenSaver {
    private ScreenSaver() {}

    /** Seiten, auf denen gerade etwas läuft, das er nicht verdecken darf. */
    interface Host { boolean saverAllowed(); }

    static final String[] IDS = {"vierecke", "matrix", "sterne", "roehren", "linien", "labyrinth", "spirograph", "feuerwerk", "plasma",
            "abstractile", "binaryring", "boxfit", "cloudlife", "coral", "cubicgrid", "deco", "etruscanvenus", "euler2d", "fadeplot", "flame", "fluidballs", "flurry", "galaxy", "glmatrix", "halftone", "halo", "hexadrop", "interaggregate", "moire", "squiral", "starwars", "substrate", "thornbird",
            "uhr", "diashow", "schwarz", "zufall"};
    static final String[] NAMES = {"Bunte Vierecke", "Matrix", "Sternenflug", "Röhren", "Linien (Mystify)", "Labyrinth", "Spirograph", "Feuerwerk", "Plasma",
            "Abstractile", "BinaryRing", "BoxFit", "CloudLife", "Coral", "CubicGrid", "Deco", "EtruscanVenus", "Euler2D", "FadePlot", "Flame", "FluidBalls", "Flurry", "Galaxy", "GLMatrix", "Halftone", "Halo", "HexaDrop", "Interaggregate", "Moire", "Squiral", "StarWars", "Substrate", "Thornbird",
            "Uhr mit Datum", "Diashow (Bilder-Ordner)", "Schwarzer Bildschirm", "Zufall (wechselt alle 10 Minuten)"};
    private static final int[] MINUTES = {0, 1, 2, 3, 5, 8, 10, 15, 20, 30, 60};

    /** Regler-Sets aus der App „Bunte Vierecke“. */
    private static final String[][] SETS = {
            {"Set 1", "farbschema=1;farbton=30;farbschritt=1;dunkel=0;rot_von=20;rot_bis=190"},
            {"Set 2", "farbschema=0;farbton=200;farbschritt=3;dunkel=64;tempo=10;menge=3;randabstand=100;rahmen=5;suche=0"},
            {"Set 3 (Violett)", "farbschema=7;helligkeit=120;saettigung=200;farbton=240;farbschritt=3;dunkel=64;tempo=10;menge=3;randabstand=100;rahmen=5;suche=0"},
            {"Original (plot.py)", ""}, {"Regenbogen", "farbschema=2"}, {"Warm / Feuer", "farbschema=3"}, {"Kalt / Ozean", "farbschema=4"}, {"Gold", "farbschema=5"},
            {"Wald", "farbschema=6"}, {"Pastell", "farbschema=8"}, {"Neon", "farbschema=9"}};

    private static final Handler h = new Handler(Looper.getMainLooper());
    private static final Random rnd = new Random();
    private static long last = SystemClock.uptimeMillis();
    private static Activity top;
    private static Dialog dialog;
    private static View current;
    private static final Runnable check = ScreenSaver::check;

    static int minutes(Context c) { return Prefs.sp(c).getInt("saverMin", 5); }

    static String kind(Context c) {
        String k = Prefs.sp(c).getString("saverKind", IDS[0]);
        return Arrays.asList(IDS).contains(k) ? k : IDS[0];
    }

    private static String name(String id) { return NAMES[Arrays.asList(IDS).indexOf(id)]; }

    static String summary(Context c) {
        int m = minutes(c);
        return m == 0 ? "aus" : name(kind(c)).replaceAll(" \\(.*", "") + ", " + m + " Min";
    }

    // ------------------------------------------------------------------ Leerlauf messen

    /** Eine Taste oder Berührung. */
    static void touch() { last = SystemClock.uptimeMillis(); }

    static void resumed(Activity a) {
        top = a;
        touch();
        h.removeCallbacks(check);
        h.postDelayed(check, 5000);
    }

    static void paused(Activity a) {
        if (top != a) return;
        top = null;
        h.removeCallbacks(check);
        hide();
    }

    private static void check() {
        Activity a = top;
        if (a == null) return;
        h.postDelayed(check, 5000);
        if (dialog != null) return;
        int m = minutes(a);
        // Läuft etwas oder ist ein Fenster offen, beginnt die Zeit erst danach
        if (m == 0 || busy(a)) { touch(); return; }
        if (SystemClock.uptimeMillis() - last >= m * 60_000L) show(a, kind(a));
    }

    private static boolean busy(Activity a) {
        if (!Ui.alive(a) || !a.hasWindowFocus()) return true; // Dialog offen: dessen Tasten kommen hier nicht an
        if (a instanceof Host && !((Host) a).saverAllowed()) return true;
        View f = a.getCurrentFocus();
        if (f != null && f.onCheckIsTextEditor()) {
            if (Build.VERSION.SDK_INT < 30) return true;
            WindowInsets in = f.getRootWindowInsets();
            if (in != null && in.isVisible(WindowInsets.Type.ime())) return true;
        }
        if (AudioService.active() || a instanceof PlayerActivity) return false;
        AudioManager am = a.getSystemService(AudioManager.class);
        return am != null && am.isMusicActive(); // z. B. Video in einer Webseite
    }

    // ------------------------------------------------------------------ Anzeigen

    static void show(Activity a, String kind) {
        if (dialog != null || !Ui.alive(a)) return;
        FrameLayout box = new FrameLayout(a) {
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_UP) hide();
                return true;
            }

            private float mx = -1, my;

            @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { // Maus bewegt
                if (mx >= 0 && Math.abs(e.getX() - mx) + Math.abs(e.getY() - my) > 12 || e.getActionMasked() == MotionEvent.ACTION_SCROLL) hide();
                else if (mx < 0) { mx = e.getX(); my = e.getY(); }
                return true;
            }
        };
        box.setBackgroundColor(0xFF000000);
        box.setKeepScreenOn(true); // sonst löst ihn der Schoner von Google TV ab
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.setContentView(box);
        d.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        boolean[] down = new boolean[1];
        d.setOnKeyListener((x, k, e) -> {
            if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
            // Erst beim Loslassen schließen, damit die Taste darunter nichts auslöst
            if (e.getAction() == KeyEvent.ACTION_DOWN) down[0] = true;
            else if (down[0]) hide();
            return true;
        });
        d.setOnDismissListener(x -> { if (dialog == d) hide(); });
        dialog = d;
        try { d.show(); } catch (RuntimeException e) { dialog = null; return; }
        fill(a, box, kind);
    }

    private static void fill(Activity a, FrameLayout box, String kind) {
        clear();
        box.removeAllViews();
        String k = kind;
        if (kind.equals("zufall")) {
            k = IDS[rnd.nextInt(IDS.length - 3)]; // ohne Diashow, Schwarz und Zufall
            Dialog d = dialog;
            h.postDelayed(() -> { if (dialog == d) fill(a, box, kind); }, 10 * 60_000L);
        }
        View v;
        if (k.equals("vierecke")) {
            v = new PlotView(a, SETS[set(a)][1]);
        } else if (k.equals("diashow")) {
            v = slides(a, box);
        } else {
            v = SaverView.create(a, k);
        }
        current = v;
        box.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    private static View slides(Activity a, FrameLayout box) {
        SlideView s = new SlideView(a);
        s.setCaptions(false);
        s.setSeconds(Math.max(5, Prefs.slideSeconds(a)));
        Dialog d = dialog;
        if (!Prefs.hasPics(a)) {
            h.post(() -> { if (dialog == d) fill(a, box, "uhr"); });
            return s;
        }
        Pics.all(a, Pics.root(a), new Pics.Done<List<Pics.Entry>>() {
            @Override public void ok(List<Pics.Entry> r) {
                if (dialog != d || current != s) return;
                if (r.isEmpty()) { fill(a, box, "uhr"); return; }
                s.setPics(r, -1);
                s.start();
            }

            @Override public void fail(String m) { if (dialog == d && current == s) fill(a, box, "uhr"); }
        });
        return s;
    }

    private static void clear() {
        if (current instanceof GLSurfaceView) ((GLSurfaceView) current).onPause();
        if (current instanceof SlideView) ((SlideView) current).release();
        current = null;
    }

    static void hide() {
        if (dialog == null) return;
        Dialog d = dialog;
        dialog = null;
        clear();
        touch();
        try { d.dismiss(); } catch (RuntimeException ignored) { /* Seite schon weg */ }
    }

    // ------------------------------------------------------------------ Einstellungen

    private static int set(Context c) { return Math.max(0, Math.min(SETS.length - 1, Prefs.sp(c).getInt("saverSet", 0))); }

    static void settings(Activity a, Runnable changed) { settings(a, changed, 0); }

    private static void settings(Activity a, Runnable changed, int at) {
        int m = minutes(a);
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        t.add("Bildschirmschoner: " + name(kind(a)) + " …");
        r.add(() -> Ui.choose(a, "Bildschirmschoner", NAMES, Arrays.asList(IDS).indexOf(kind(a)), i -> {
            Prefs.sp(a).edit().putString("saverKind", IDS[i]).apply();
            if (IDS[i].equals("diashow") && !Prefs.hasPics(a)) Toast.makeText(a, "Noch kein Bilder-Ordner eingerichtet – bis dahin erscheint die Uhr", Toast.LENGTH_LONG).show();
            changed.run();
            settings(a, changed, 0);
        }));
        t.add("Starten: " + (m == 0 ? "aus" : "nach " + minuteText(m) + " ohne Taste") + " …");
        r.add(() -> {
            String[] n = new String[MINUTES.length];
            int cur = 0;
            for (int i = 0; i < n.length; i++) { n[i] = MINUTES[i] == 0 ? "Aus – kein Bildschirmschoner" : "nach " + minuteText(MINUTES[i]); if (MINUTES[i] == m) cur = i; }
            Ui.choose(a, "Wann starten?", n, cur, i -> {
                Prefs.sp(a).edit().putInt("saverMin", MINUTES[i]).apply();
                long sys = Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 0) / 60_000;
                if (MINUTES[i] > 0 && sys > 0 && MINUTES[i] >= sys)
                    Toast.makeText(a, "Hinweis: Der Bildschirmschoner von Google TV startet auf diesem Gerät schon nach " + minuteText((int) sys) + " und kommt dann meist zuerst.", Toast.LENGTH_LONG).show();
                changed.run();
                settings(a, changed, 1);
            });
        });
        t.add("Bunte Vierecke: " + SETS[set(a)][0] + " …");
        r.add(() -> {
            String[] n = new String[SETS.length];
            for (int i = 0; i < n.length; i++) n[i] = SETS[i][0];
            Ui.choose(a, "Farben und Muster der bunten Vierecke", n, set(a), i -> { Prefs.sp(a).edit().putInt("saverSet", i).apply(); settings(a, changed, 2); });
        });
        t.add("▶ Vorschau (eine Taste beendet sie)");
        r.add(() -> show(a, kind(a)));
        Ui.menu(a, "Bildschirmschoner", t.toArray(new String[0]), at, i -> r.get(i).run());
    }

    private static String minuteText(int m) { return m == 1 ? "1 Minute" : m == 60 ? "1 Stunde" : m + " Minuten"; }

    /** Für Tests per adb. */
    static void preview(Activity a, Intent i) {
        String k = i.getStringExtra("saver");
        if (k != null && Arrays.asList(IDS).contains(k)) h.postDelayed(() -> { if (top == a) show(a, k); }, 1500);
    }
}
