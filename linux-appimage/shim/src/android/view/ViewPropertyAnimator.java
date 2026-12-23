package android.view;

public class ViewPropertyAnimator {
    private final View v;
    private final android.os.Handler h = new android.os.Handler();
    private float sx, sy, al, tx, ty; private boolean bx, by, ba, btx, bty;
    private long ms = 300;
    private Runnable end;
    private int gen;
    ViewPropertyAnimator(View v) { this.v = v; }
    private ViewPropertyAnimator go() { h.removeCallbacks(start); h.post(start); return this; }
    public ViewPropertyAnimator scaleX(float f) { sx = f; bx = true; return go(); }
    public ViewPropertyAnimator scaleY(float f) { sy = f; by = true; return go(); }
    public ViewPropertyAnimator alpha(float f) { al = f; ba = true; return go(); }
    public ViewPropertyAnimator translationX(float f) { tx = f; btx = true; return go(); }
    public ViewPropertyAnimator translationY(float f) { ty = f; bty = true; return go(); }
    public ViewPropertyAnimator setDuration(long d) { ms = d; return go(); }
    public ViewPropertyAnimator setStartDelay(long d) { return this; }
    public ViewPropertyAnimator withEndAction(Runnable r) { end = r; return go(); }
    public void start() { go(); }
    public void cancel() { gen++; h.removeCallbacksAndMessages(null); bx = by = ba = btx = bty = false; }
    private final Runnable start = this::begin;
    private void begin() {
        final int g = ++gen;
        final float x0 = v.scaleX, y0 = v.scaleY, a0 = v.alpha, tx0 = v.transX, ty0 = v.transY;
        final boolean cx = bx, cy = by, ca = ba, ctx = btx, cty = bty;
        final long t0 = System.nanoTime();
        final Runnable e = end;
        end = null;
        if ((!cx || x0 == sx) && (!cy || y0 == sy) && !ca && !ctx && !cty) { if (e != null) e.run(); return; }
        new Runnable() {
            @Override public void run() {
                if (g != gen) return;
                float f = ms <= 0 ? 1 : Math.min(1f, (System.nanoTime() - t0) / 1e6f / ms), k = 1 - (1 - f) * (1 - f);
                if (cx) v.setScaleX(x0 + (sx - x0) * k);
                if (cy) v.setScaleY(y0 + (sy - y0) * k);
                if (ca) v.setAlpha(a0 + (al - a0) * k);
                if (ctx) v.setTranslationX(tx0 + (tx - tx0) * k);
                if (cty) v.setTranslationY(ty0 + (ty - ty0) * k);
                if (f < 1) h.postDelayed(this, 16); else if (e != null) e.run();
            }
        }.run();
    }
}
