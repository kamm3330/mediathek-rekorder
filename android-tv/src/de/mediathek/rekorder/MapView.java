package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.View;

import java.util.Locale;

/** Verschiebbare Karte (OpenStreetMap). ◄►▲▼ verschieben, Kanal ▲▼ Zoom, OK = Klick auf die Bildmitte. */
final class MapView extends View {
    /** Eigene Zeichnung über der Karte. */
    interface Overlay { void draw(Canvas c, MapView m); }

    double lat, lon;
    int zoom = 11;
    Overlay overlay;
    /** Kartenart. */
    Tiles.Layer layer = Tiles.STANDARD;
    /** Beim Zeichnen fürs Drucken: ohne Fokusrahmen und Fadenkreuz. */
    boolean printing;
    /** Fehlen im sichtbaren Ausschnitt noch Kacheln (auch von der Ersatzkarte)? */
    boolean loading;
    private final Runnable retry = this::invalidate;
    /** Seit wann Kacheln des gewählten Anbieters fehlen (0 = alles da). */
    private long waiting;
    Runnable onMove;
    /** Standort-Markierung. */
    double homeLat = Double.NaN, homeLon;
    private final Tiles tiles;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float dp;
    /** Kantenlänge einer Kachel in Bildpunkten: vom Sofa aus lesbar, aber noch scharf genug. */
    private final int size;
    private volatile int gen;

    MapView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        size = Math.round(Math.max(256, 192 * dp));
        tiles = Tiles.get(c);
        setId(generateViewId());
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
    }

    void show(double la, double lo, int z) {
        lat = la;
        lon = lo;
        zoom = Math.max(3, Math.min(Tiles.MAX_ZOOM, z));
        moved();
    }

    void zoom(int d) { show(lat, lon, zoom + d); }

    void moved() {
        lat = Math.max(-84, Math.min(84, lat));
        lon = (lon + 540) % 360 - 180;
        gen++;
        invalidate();
        if (onMove != null) onMove.run();
    }

    // Weltkoordinaten (Mercator) in Bildpunkten der Zoomstufe
    private double wx(double lo) { return (lo + 180) / 360 * size * (1L << zoom); }

    private double wy(double la) {
        double s = Math.sin(Math.toRadians(la));
        return (.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * size * (1L << zoom);
    }

    float x(double lo) {
        double w = size * (double) (1L << zoom), d = wx(lo) - wx(lon);
        if (d > w / 2) d -= w; else if (d < -w / 2) d += w;
        return (float) (getWidth() / 2.0 + d);
    }

    float y(double la) { return (float) (getHeight() / 2.0 + wy(la) - wy(lat)); }

    private void pan(double dx, double dy) {
        double w = size * (double) (1L << zoom), n = Math.PI * (1 - 2 * (wy(lat) + dy) / w);
        lon += dx / w * 360;
        lat = Math.toDegrees(Math.atan(Math.sinh(n)));
        moved();
    }

    /** Zoomstufe, bei der ein Gebiet von der Mitte aus in alle Richtungen km weit sichtbar ist. */
    int zoomFor(double km) {
        double px = Math.max(200, Math.min(getWidth(), getHeight())) / 2.0;
        double z = Math.log(px * 40075 * Math.cos(Math.toRadians(lat)) / (km * size)) / Math.log(2);
        return Math.max(3, Math.min(16, (int) Math.floor(z)));
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        double s = getHeight() / 9.0 * (e.getRepeatCount() > 8 ? 2 : 1);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT: pan(-s, 0); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: pan(s, 0); return true;
            case KeyEvent.KEYCODE_DPAD_UP: pan(0, -s); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: pan(0, s); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_ZOOM_IN: zoom(1); return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_ZOOM_OUT: zoom(-1); return true;
            default: return super.onKeyDown(k, e);
        }
    }

    @Override protected void onFocusChanged(boolean f, int d, Rect r) {
        super.onFocusChanged(f, d, r);
        invalidate();
    }

    /** Kacheln einer Ebene; true = es fehlen noch welche. substitute: Lücken mit der Standardkarte füllen. */
    private boolean tiles(Canvas c, Tiles.Layer l, int w, int h, boolean substitute) {
        double left = wx(lon) - w / 2.0, top = wy(lat) - h / 2.0;
        int n = 1 << zoom, my = gen;
        boolean missing = false;
        for (int ty = (int) Math.floor(top / size); ty * (double) size < top + h; ty++) {
            if (ty < 0 || ty >= n) continue;
            for (int tx = (int) Math.floor(left / size); tx * (double) size < left + w; tx++) {
                int xx = Math.floorMod(tx, n);
                float x = Math.round(tx * (double) size - left), y = Math.round(ty * (double) size - top);
                RectF to = new RectF(x, y, x + size, y + size);
                // Wer weitergeblättert hat, braucht die alten Kacheln nicht mehr
                java.util.function.BooleanSupplier wanted = () -> isShown() && Math.abs(gen - my) < 12;
                Bitmap b = tiles.tile(l, zoom, xx, ty, wanted, this::invalidate);
                if (b == null && substitute) {
                    missing = true;
                    b = tiles.tile(Tiles.STANDARD, zoom, xx, ty, wanted, this::invalidate);
                }
                if (b != null) { c.drawBitmap(b, null, to, p); continue; }
                missing = loading = true;
                for (int up = 1; up <= 5 && zoom - up >= 0; up++) { // gröbere Kachel vergrößert als Platzhalter
                    Bitmap q = tiles.cached(l, zoom - up, xx >> up, ty >> up);
                    if (q == null) continue;
                    int pw = Math.max(1, q.getWidth() >> up), ox = (xx & ((1 << up) - 1)) * pw, oy = (ty & ((1 << up) - 1)) * pw;
                    c.drawBitmap(q, new Rect(ox, oy, ox + pw, oy + pw), to, p);
                    break;
                }
            }
        }
        return missing;
    }

    /** Karte im jetzigen Ausschnitt als Bild (zum Drucken). */
    Bitmap picture() {
        if (getWidth() <= 0 || getHeight() <= 0) return null;
        Bitmap b = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        printing = true;
        draw(new Canvas(b));
        printing = false;
        return b;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.save();
        c.clipRect(0, 0, w, h);
        c.drawColor(0xFFDDDDDD);
        long now = android.os.SystemClock.elapsedRealtime();
        boolean late = waiting > 0 && now - waiting > 3000;
        boolean substitute = layer != Tiles.STANDARD && layer.over == null && (late || tiles.down(layer, zoom));
        loading = false;
        boolean missing = tiles(c, layer, w, h, substitute);
        if (layer.over != null) tiles(c, layer.over, w, h, false);
        removeCallbacks(retry);
        if (!missing) waiting = 0;
        else if (waiting == 0) waiting = now;
        if (missing || substitute) postDelayed(retry, substitute ? 35_000 : 3100); // Ersatzkarte zeigen bzw. später noch einmal versuchen
        if (overlay != null) overlay.draw(c, this);
        if (!Double.isNaN(homeLat)) home(c);
        // Mitte
        p.setStyle(Paint.Style.STROKE);
        for (int i = printing ? 2 : 0; i < 2; i++) {
            p.setColor(i == 0 ? 0xCCFFFFFF : 0xFF202020);
            p.setStrokeWidth((i == 0 ? 4 : 1.8f) * dp);
            c.drawLine(w / 2f - 9 * dp, h / 2f, w / 2f + 9 * dp, h / 2f, p);
            c.drawLine(w / 2f, h / 2f - 9 * dp, w / 2f, h / 2f + 9 * dp, p);
        }
        scale(c, h);
        p.setTextSize(11 * dp);
        String t = layer.credit + (substitute ? " · Ersatz: openstreetmap.de" : "");
        box(c, t, w - p.measureText(t) - 8 * dp, h - 6 * dp, 0xFF202020, 0xCCFFFFFF);
        if (substitute && missing && !printing) box(c, layer.name + "-Server antwortet langsam oder gar nicht – fehlende Teile zeigt die Standardkarte", 10 * dp, 20 * dp, 0xFF202020, 0xCCFFFFFF);
        else if (missing && !tiles.error.isEmpty()) box(c, "Karte nicht abrufbar: " + tiles.error, 10 * dp, 20 * dp, 0xFFB00020, 0xE6FFFFFF);
        c.restore();
        if (isFocused() && !printing) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3 * dp);
            p.setColor(Ui.ACCENT);
            c.drawRect(1.5f * dp, 1.5f * dp, w - 1.5f * dp, h - 1.5f * dp, p);
        }
    }

    void box(Canvas c, String t, float x, float y, int color, int back) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(back);
        c.drawRect(x - 4 * dp, y - p.getTextSize(), x + p.measureText(t) + 4 * dp, y + 4 * dp, p);
        p.setColor(color);
        c.drawText(t, x, y, p);
    }

    private void home(Canvas c) {
        float x = x(homeLon), y = y(homeLat);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x401976D2);
        c.drawCircle(x, y, 16 * dp, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, y, 8 * dp, p);
        p.setColor(0xFF1976D2);
        c.drawCircle(x, y, 6 * dp, p);
    }

    private void scale(Canvas c, int h) {
        double mpp = 40075016.7 * Math.cos(Math.toRadians(lat)) / (size * (double) (1L << zoom)), m = mpp * 110 * dp, e = Math.pow(10, Math.floor(Math.log10(m)));
        m = (m / e >= 5 ? 5 : m / e >= 2 ? 2 : 1) * e;
        float l = (float) (m / mpp), x = 10 * dp, y = h - 8 * dp;
        p.setTextSize(11 * dp);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xCCFFFFFF);
        c.drawRect(x - 4 * dp, y - 17 * dp, x + l + 4 * dp, y + 4 * dp, p);
        p.setColor(0xFF202020);
        c.drawText(m >= 1000 ? String.format(Locale.GERMAN, "%.0f km", m / 1000) : String.format(Locale.GERMAN, "%.0f m", m), x, y - 5 * dp, p);
        c.drawRect(x, y - 2 * dp, x + l, y, p);
    }
}
