package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
public class ImageView extends View {
    public enum ScaleType { MATRIX, FIT_XY, FIT_START, FIT_CENTER, FIT_END, CENTER, CENTER_CROP, CENTER_INSIDE }
    private Drawable d;
    private ScaleType st = ScaleType.FIT_CENTER;
    private boolean adjust;
    private int maxH = Integer.MAX_VALUE, maxW = Integer.MAX_VALUE;
    private ColorStateList tint;
    private Object tinted; private java.awt.image.BufferedImage tintImg; private int tintColor;
    public ImageView(Context c) { super(c); }
    public void setImageDrawable(Drawable n) {
        if (n == d) return;
        int w = iw(), h = ih();
        if (d != null) d.setCallback(null);
        d = n;
        if (d != null) d.setCallback(this);
        if (iw() != w || ih() != h) requestLayout();
        invalidate();
    }
    private int iw() { return d == null ? -1 : d.getIntrinsicWidth(); }
    private int ih() { return d == null ? -1 : d.getIntrinsicHeight(); }
    public Drawable getDrawable() { return d; }
    public void setImageBitmap(Bitmap b) { setImageDrawable(b == null ? null : new BitmapDrawable(getResources(), b)); }
    public void setImageResource(int r) { setImageDrawable(r == 0 ? null : getResources().getDrawable(r)); }
    public void setScaleType(ScaleType t) { if (st != t) { st = t; invalidate(); } }
    public void setAdjustViewBounds(boolean b) { adjust = b; requestLayout(); }
    public void setMaxHeight(int h) { maxH = h; requestLayout(); }
    public void setMaxWidth(int w) { maxW = w; requestLayout(); }
    public int getMaxHeight() { return maxH; }
    public void setImageTintList(ColorStateList c) { tint = c; invalidate(); }
    public void setColorFilter(int c) { tint = ColorStateList.valueOf(c); invalidate(); }
    public void bringToFront() { if (getParent() != null) ((ViewGroup) getParent()).bringChildToFront(this); }
    @Override protected boolean verifyDrawable(Drawable x) { return x == d || super.verifyDrawable(x); }
    @Override protected void onMeasure(int ws, int hs) {
        int w = Math.max(0, iw()), h = Math.max(0, ih()), wm = MeasureSpec.getMode(ws), hm = MeasureSpec.getMode(hs);
        int rw = size(Math.max(w + pl + pr, minW), maxW, ws), rh = size(Math.max(h + pt + pb, minH), maxH, hs);
        if (adjust && w > 0 && h > 0) {
            float a = (float) w / h;
            boolean ok = false;
            if (wm != MeasureSpec.EXACTLY) {
                int n = Math.round(a * (rh - pt - pb)) + pl + pr;
                if (hm != MeasureSpec.EXACTLY) n = size(n, maxW, ws);
                if (n <= rw) { rw = n; ok = true; }
            }
            if (!ok && hm != MeasureSpec.EXACTLY) {
                int n = Math.round((rw - pl - pr) / a) + pt + pb;
                if (wm != MeasureSpec.EXACTLY) n = size(n, maxH, hs); else n = Math.min(n, maxH);
                if (n <= rh || wm == MeasureSpec.EXACTLY) rh = hm == MeasureSpec.AT_MOST ? Math.min(n, MeasureSpec.getSize(hs)) : n;
            }
        }
        setMeasuredDimension(rw, rh);
    }
    private static int size(int want, int max, int spec) {
        int m = MeasureSpec.getMode(spec), s = MeasureSpec.getSize(spec);
        return m == MeasureSpec.EXACTLY ? s : m == MeasureSpec.AT_MOST ? Math.min(Math.min(want, s), max) : Math.min(want, max);
    }
    @Override protected void onDraw(Canvas c) {
        if (d == null) return;
        int W = getWidth() - pl - pr, H = getHeight() - pt - pb, w = iw(), h = ih();
        if (W <= 0 || H <= 0) return;
        float x = 0, y = 0, dw = W, dh = H;
        if (w > 0 && h > 0 && st != ScaleType.FIT_XY) {
            float s = Math.min((float) W / w, (float) H / h);
            if (st == ScaleType.CENTER_CROP) s = Math.max((float) W / w, (float) H / h);
            else if (st == ScaleType.CENTER || st == ScaleType.MATRIX) s = 1;
            else if (st == ScaleType.CENTER_INSIDE) s = Math.min(1, s);
            dw = w * s; dh = h * s;
            if (st != ScaleType.FIT_START && st != ScaleType.MATRIX) { x = (W - dw) / 2; y = (H - dh) / 2; }
        }
        java.awt.Shape clip = c.g.getClip();
        if (dw > W + 1 || dh > H + 1) c.clipRect(pl, pt, pl + W, pt + H);
        int l = Math.round(pl + x), t = Math.round(pt + y), r = Math.round(pl + x + dw), b = Math.round(pt + y + dh);
        if (tint != null && d instanceof BitmapDrawable) {
            int col = tint.getColorForState(getDrawableState(), 0xFFFFFFFF);
            java.awt.image.BufferedImage s = ((BitmapDrawable) d).getBitmap().near(r - l, b - t);
            if (s == null) return;
            if (tinted != s || tintColor != col) {
                tintImg = new java.awt.image.BufferedImage(s.getWidth(), s.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
                java.awt.Graphics2D g = tintImg.createGraphics();
                g.drawImage(s, 0, 0, null);
                g.setComposite(java.awt.AlphaComposite.SrcIn);
                g.setPaint(new java.awt.Color(col, true));
                g.fillRect(0, 0, s.getWidth(), s.getHeight());
                g.dispose();
                tinted = s; tintColor = col;
            }
            c.g.drawImage(tintImg, l, t, r - l, b - t, null);
        } else { d.setBounds(l, t, r, b); d.draw(c); }
        c.g.setClip(clip);
    }
}
