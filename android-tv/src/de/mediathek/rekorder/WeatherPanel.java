package de.mediathek.rekorder;

import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Sftp;

import java.util.ArrayList;
import java.util.List;

/** Wetter: bis zu vier Bilder (Adressen in den Einstellungen) untereinander, auf die volle Breite gezoomt; GIF-Filme laufen. */
final class WeatherPanel extends Panel {
    private static final long REFRESH = 10 * 60_000;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::load;
    private ScrollView sv;
    private LinearLayout box;
    private final List<ImageView> views = new ArrayList<>();
    private final List<String> urls = new ArrayList<>();
    private long loadedAt;
    private String loadedFor = "";
    private int gen;

    WeatherPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Wetter"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        box = Ui.col(a);
        sv = new ScrollView(a);
        sv.setFocusable(true);
        sv.setDefaultFocusHighlightEnabled(false);
        sv.setScrollbarFadingEnabled(false);
        sv.addView(box);
        sv.setOnClickListener(v -> fullscreen());
        sv.setOnFocusChangeListener((v, f) -> sv.setBackground(f ? Ui.shape(a, 0x14FFFFFF, 0) : null));
        sv.setOnKeyListener((v, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            int step = Ui.dp(a, 90);
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_DOWN: sv.smoothScrollBy(0, step); return true;
                case KeyEvent.KEYCODE_DPAD_UP: sv.smoothScrollBy(0, -step); return true;
                case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: jump(1); return true;
                case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: jump(-1); return true;
                default: return false;
            }
        });
        p.addView(sv, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "▲▼: scrollen      Kanal ▲▼: nächstes Bild      OK: Vollbild mit Zoom      "
                + "Adressen: Einstellungen › „Wetter: 4 Bild-Adressen“      wird alle 10 Min. erneuert", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() {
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

    @Override void focus() { sv.requestFocus(); }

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
            box.removeAllViews();
            views.clear();
            for (int i = 0; i < urls.size(); i++) {
                ImageView v = new ImageView(a);
                v.setAdjustViewBounds(true);
                v.setScaleType(ImageView.ScaleType.FIT_CENTER);
                box.addView(v, Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));
                views.add(v);
            }
        }
        if (urls.isEmpty()) {
            box.removeAllViews();
            TextView t = Ui.text(a, "Keine Bild-Adressen eingestellt.\n\nEinstellungen › „Wetter: 4 Bild-Adressen …“", 16, Ui.MUTED, false);
            box.addView(t);
            status("");
            return;
        }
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

    /** Index des Bildes, das oben im sichtbaren Bereich steht. */
    private int current() {
        int y = sv.getScrollY() + sv.getHeight() / 3;
        for (int i = views.size() - 1; i >= 0; i--) if (views.get(i).getTop() <= y) return i;
        return 0;
    }

    private void jump(int dir) {
        int i = Math.max(0, Math.min(views.size() - 1, current() + dir));
        if (i < views.size()) sv.smoothScrollTo(0, views.get(i).getTop());
    }

    private void fullscreen() {
        if (urls.isEmpty()) return;
        List<String> u = new ArrayList<>(urls);
        ZoomFull.show(a, "Wetter", new ZoomFull.Pager() {
            @Override public int count() { return u.size(); }
            @Override public Drawable render(int page, int w) throws Exception { return AnimImg.fetch(a.getResources(), AnimImg.fresh(u.get(page)), w); }
            @Override public boolean rerender() { return false; }
            @Override public void closed(int page) {
                if (page < views.size()) sv.post(() -> sv.scrollTo(0, views.get(page).getTop()));
            }
        }, current());
    }
}
