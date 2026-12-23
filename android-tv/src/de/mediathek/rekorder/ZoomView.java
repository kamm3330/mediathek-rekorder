package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Bild/Dokumentseite: Zoom 1 = auf Breite eingepasst, größer = vergrößert; verschieben per Fernbedienung (scroll*).
 * Animierte Bilder (GIF über ImageDecoder) laufen.
 */
final class ZoomView extends View {
    static final float[] ZOOMS = {1f, 1.5f, 2f, 2.5f, 3f, 4f};
    private Drawable d;
    private float zoom = 1f;
    private int sx, sy;
    /** Beim Einpassen höchstens so hoch wie die Ansicht (ganze Seite sichtbar) statt auf Breite. */
    boolean fitPage;

    ZoomView(Context c) {
        super(c);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
    }

    void set(Drawable dr) {
        if (d != null) {
            d.setCallback(null);
            if (d instanceof Animatable) ((Animatable) d).stop();
        }
        d = dr;
        if (d != null) {
            d.setCallback(this);
            if (d instanceof Animatable) ((Animatable) d).start();
        }
        clamp();
        invalidate();
    }

    Drawable drawable() { return d; }

    float zoom() { return zoom; }

    void setZoom(float z) {
        float old = scale();
        int cx = sx + getWidth() / 2, cy = sy + getHeight() / 2;
        zoom = Math.max(1f, Math.min(4f, z));
        float f = old > 0 ? scale() / old : 1;
        sx = Math.round(cx * f) - getWidth() / 2;
        sy = Math.round(cy * f) - getHeight() / 2;
        clamp();
        invalidate();
    }

    /** Nächste Zoomstufe (1 → 1,5 → 2 → 3 → 1). */
    void cycleZoom() {
        for (float z : ZOOMS) if (z > zoom + 0.01f) { setZoom(z); return; }
        setZoom(1f);
    }

    void top() { sy = 0; sx = 0; clamp(); invalidate(); }

    void bottom() { sy = Integer.MAX_VALUE / 2; clamp(); invalidate(); }

    /** Verschieben; false = schon am Rand (nichts bewegt). */
    boolean scroll(int dx, int dy) {
        int ox = sx, oy = sy;
        sx += dx;
        sy += dy;
        clamp();
        invalidate();
        return ox != sx || oy != sy;
    }

    boolean wider() { return contentW() > getWidth() + 1; }

    private float scale() {
        if (d == null || d.getIntrinsicWidth() <= 0 || getWidth() == 0) return 1;
        float s = (float) getWidth() / d.getIntrinsicWidth();
        if (fitPage && d.getIntrinsicHeight() > 0) s = Math.min(s, (float) getHeight() / d.getIntrinsicHeight());
        return s * zoom;
    }

    private int contentW() { return d == null ? 0 : Math.round(d.getIntrinsicWidth() * scale()); }

    private int contentH() { return d == null ? 0 : Math.round(Math.max(1, d.getIntrinsicHeight()) * scale()); }

    private void clamp() {
        sx = Math.max(0, Math.min(sx, contentW() - getWidth()));
        sy = Math.max(0, Math.min(sy, contentH() - getHeight()));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { clamp(); }

    @Override protected boolean verifyDrawable(Drawable who) { return who == d || super.verifyDrawable(who); }

    @Override protected void onDraw(Canvas c) {
        if (d == null) return;
        int w = contentW(), h = contentH();
        int ox = w < getWidth() ? (getWidth() - w) / 2 : -sx;
        int oy = h < getHeight() && fitPage ? (getHeight() - h) / 2 : -sy;
        c.save();
        c.translate(ox, oy);
        c.scale(scale(), scale());
        d.setBounds(0, 0, d.getIntrinsicWidth(), Math.max(1, d.getIntrinsicHeight()));
        d.draw(c);
        c.restore();
    }
}
