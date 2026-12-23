package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.view.*;
public class ProgressBar extends View {
    private final boolean bar;
    private int max = 100, p, p2;
    private ColorStateList c1 = ColorStateList.valueOf(linux.App.accent()), c2 = ColorStateList.valueOf(0x66FFFFFF);
    public ProgressBar(Context c) { super(c); bar = false; }
    public ProgressBar(Context c, android.util.AttributeSet a, int style) { super(c); bar = style == android.R.attr.progressBarStyleHorizontal; }
    public void setMax(int m) { max = m; invalidate(); }
    public void setProgress(int v) { if (v != p) { p = v; invalidate(); } }
    public int getProgress() { return p; }
    public void setSecondaryProgress(int v) { if (v != p2) { p2 = v; invalidate(); } }
    public void setIndeterminate(boolean b) { }
    public void setProgressTintList(ColorStateList c) { c1 = c; }
    public void setSecondaryProgressTintList(ColorStateList c) { c2 = c; }
    public void setProgressBackgroundTintList(ColorStateList c) { }
    public void setIndeterminateTintList(ColorStateList c) { c1 = c; }
    @Override protected void onMeasure(int ws, int hs) {
        int s = Math.round((bar ? 16 : 48) * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(Math.max(s, minW), ws), resolveSize(Math.max(s, minH), hs));
    }
    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (!bar) {
            int s = Math.min(w, h) - 8;
            c.g.setStroke(new java.awt.BasicStroke(Math.max(3, s / 10f), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            c.g.setPaint(new java.awt.Color(c1.getDefaultColor(), true));
            c.g.draw(new java.awt.geom.Arc2D.Float((w - s) / 2f + 3, (h - s) / 2f + 3, s - 6, s - 6, -(System.currentTimeMillis() % 1000) * 0.36f, 270, java.awt.geom.Arc2D.OPEN));
            postDelayed(this::invalidate, 60);
            return;
        }
        float bh = Math.min(h, 4 * getResources().getDisplayMetrics().density), y = (h - bh) / 2;
        fill(c, 0x40FFFFFF, w, y, bh);
        if (max > 0) { fill(c, c2.getDefaultColor(), w * (float) p2 / max, y, bh); fill(c, c1.getDefaultColor(), w * (float) p / max, y, bh); }
    }
    private static void fill(Canvas c, int col, float w, float y, float h) { if (w > 0) { c.g.setPaint(new java.awt.Color(col, true)); c.g.fill(new java.awt.geom.Rectangle2D.Float(0, y, w, h)); } }
}
