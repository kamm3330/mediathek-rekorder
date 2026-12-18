package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Diashow: zwei Bildflächen, die überblendet werden. Die Überblendung läuft über einen eigenen Takt,
 * damit sie auch funktioniert, wenn am Fernseher die Animationen ausgeschaltet sind.
 * Höchstens drei Bilder im Speicher (aktuell, vorheriges, nächstes).
 */
final class SlideView extends FrameLayout {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ImageView[] views = new ImageView[2];
    private final Bitmap[] shown = new Bitmap[2];
    private final TextView caption;
    private int front;
    private List<Pics.Entry> pics = Collections.emptyList();
    private int pos = -1, token;
    private int seconds = 10;
    private boolean running, paused, loading, captions = true;
    private Runnable onChange;

    private final Runnable tick = this::next;
    private final Runnable hideCaption = () -> hideCap();

    SlideView(Context c) {
        super(c);
        setBackgroundColor(0xFF000000);
        for (int i = 0; i < 2; i++) {
            ImageView v = new ImageView(c);
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            v.setAlpha(0f);
            addView(v, new LayoutParams(-1, -1));
            views[i] = v;
        }
        caption = Ui.text(c, "", 15, 0xFFFFFFFF, false);
        caption.setShadowLayer(4, 0, 0, 0xFF000000);
        caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x99000000, 0x00000000}));
        int p = Ui.dp(c, 16);
        caption.setPadding(p * 2, p, p * 2, p * 2);
        caption.setVisibility(GONE);
        addView(caption, new LayoutParams(-1, -2, Gravity.TOP));
    }

    private void hideCap() { caption.setVisibility(GONE); }

    /** Bildname kurz einblenden (aus bei Hintergrund-Diashow). */
    void setCaptions(boolean on) { captions = on; }

    void setOnChange(Runnable r) { onChange = r; }

    void setSeconds(int s) { seconds = Math.max(2, s); }

    int seconds() { return seconds; }

    /** Neue Bilderliste; start = erstes Bild (-1 = zufällig gemischt). */
    void setPics(List<Pics.Entry> list, int start) {
        if (start < 0) {
            pics = new ArrayList<>(list);
            Collections.shuffle(pics);
            pos = -1;
        } else {
            pics = list;
            pos = Math.max(-1, Math.min(list.size() - 1, start) - 1);
        }
    }

    int count() { return pics.size(); }

    int position() { return pos; }

    Pics.Entry current() { return pos >= 0 && pos < pics.size() ? pics.get(pos) : null; }

    boolean paused() { return paused; }

    void start() {
        running = true;
        paused = false;
        if (pics.isEmpty()) return;
        next();
    }

    /** Nach stop(): weiterlaufen ab dem aktuellen Bild. */
    void resume() {
        running = true;
        h.removeCallbacks(tick);
        if (pos < 0) { start(); return; }
        if (!paused && !pics.isEmpty()) h.postDelayed(tick, seconds * 1000L);
    }

    void stop() {
        running = false;
        token++;
        h.removeCallbacksAndMessages(null);
    }

    void setPaused(boolean p) {
        paused = p;
        h.removeCallbacks(tick);
        if (!p && running && !loading) h.postDelayed(tick, seconds * 1000L);
    }

    void next() { step(1); }

    void prev() { step(-1); }

    private void step(int d) {
        if (pics.isEmpty()) return;
        h.removeCallbacks(tick);
        int n = ((pos + d) % pics.size() + pics.size()) % pics.size();
        show(n, 0);
    }

    private void show(int n, int fails) {
        final int t = ++token;
        loading = true;
        Pics.Entry e = pics.get(n);
        int w = Math.max(getWidth(), 1280), hh = Math.max(getHeight(), 720);
        Pics.load(getContext(), e, w, hh, () -> t == token, new Pics.Done<Bitmap>() {
            @Override public void ok(Bitmap b) {
                if (t != token || !running) { b.recycle(); return; }
                loading = false;
                pos = n;
                crossfade(b);
                if (captions) caption(e);
                if (onChange != null) onChange.run();
                if (!paused) h.postDelayed(tick, seconds * 1000L);
            }

            @Override public void fail(String msg) {
                if (t != token || !running) return;
                loading = false;
                pos = n;
                // Unlesbares Bild überspringen; nach vielen Fehlern in Folge langsamer weiterversuchen
                if (fails < 5 && pics.size() > 1) {
                    show((n + 1) % pics.size(), fails + 1);
                } else {
                    caption.setText("Bilder nicht lesbar: " + msg);
                    caption.setVisibility(VISIBLE);
                    h.postDelayed(tick, 30_000);
                }
            }
        });
    }

    private void caption(Pics.Entry e) {
        String folder = e.path.substring(0, Math.max(0, e.path.lastIndexOf('/')));
        folder = folder.substring(folder.lastIndexOf('/') + 1);
        String date = e.mtime > 0 ? new SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN).format(new Date(e.mtime * 1000)) : "";
        caption.setText(e.name + "\n" + folder + (date.isEmpty() ? "" : "  ·  " + date)
                + "  ·  " + (pos + 1) + " / " + pics.size() + (paused ? "  ·  ❚❚ Pause" : ""));
        caption.setVisibility(VISIBLE);
        h.removeCallbacks(hideCaption);
        h.postDelayed(hideCaption, 3500);
    }

    /** Bildinfo erneut zeigen (z. B. nach Pause). */
    void showCaption() {
        Pics.Entry e = current();
        if (e != null) caption(e);
    }

    private void crossfade(Bitmap b) {
        int back = 1 - front;
        ImageView in = views[back], out = views[front];
        Bitmap old = shown[back];
        in.setAlpha(0f);
        in.setImageBitmap(b);
        shown[back] = b;
        if (old != null && old != b) old.recycle();
        in.bringToFront();
        caption.bringToFront();
        final long t0 = SystemClock.uptimeMillis();
        final int t = token;
        h.post(new Runnable() {
            @Override public void run() {
                float f = Math.min(1f, (SystemClock.uptimeMillis() - t0) / 700f);
                in.setAlpha(f);
                if (f < 1f && t == token) {
                    h.postDelayed(this, 16);
                } else {
                    in.setAlpha(1f);
                    out.setAlpha(0f);
                }
            }
        });
        front = back;
    }

    /** Speicher freigeben. */
    void release() {
        stop();
        for (int i = 0; i < 2; i++) {
            views[i].setImageDrawable(null);
            if (shown[i] != null) shown[i].recycle();
            shown[i] = null;
        }
    }
}
