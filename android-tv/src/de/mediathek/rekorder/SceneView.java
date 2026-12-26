package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import de.mediathek.rekorder.core.MathTopics;
import de.mediathek.rekorder.core.Scene;

/** Zeichnet eine Scene: Koordinatensystem, Linien, Flächen, Funktionsgraphen, Beschriftung. */
final class SceneView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private Scene s = new Scene();
    private double sx, sy, cx, cy;

    SceneView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setBackground(Ui.shape(c, Ui.PANEL, 0));
    }

    void set(Scene n) { s = n; invalidate(); }

    private float x(double v) { return (float) Math.max(-1e6, Math.min(1e6, getWidth() / 2.0 + (v - cx) * sx)); }

    private float y(double v) { return (float) Math.max(-1e6, Math.min(1e6, getHeight() / 2.0 - (v - cy) * sy)); }

    private int color(int i) { return new int[]{Ui.TEXT, Ui.ACCENT, 0xFF64B5F6, 0xFF81C784, 0xFFFF7B72, 0xFF8A97A3}[i]; }

    private static double step(double range) {
        double r = range / 8, e = Math.pow(10, Math.floor(Math.log10(r))), m = r / e;
        return (m < 1.5 ? 1 : m < 3.5 ? 2 : m < 7.5 ? 5 : 10) * e;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        c.save();
        c.clipRect(0, 0, w, h);
        sx = w / (s.x1 - s.x0);
        sy = h / (s.y1 - s.y0);
        if (s.equal) sx = sy = Math.min(sx, sy);
        cx = (s.x0 + s.x1) / 2;
        cy = (s.y0 + s.y1) / 2;
        if (s.axes) axes(c, w, h);
        for (Scene.Op o : s.ops) {
            p.setColor(color(o.color));
            p.setStrokeWidth(2 * dp);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStyle(Paint.Style.STROKE);
            p.setPathEffect(o.dash ? new DashPathEffect(new float[]{6 * dp, 4 * dp}, 0) : null);
            switch (o.kind) {
                case Scene.LINE: case Scene.FILL: {
                    Path q = new Path();
                    for (int i = 0; i + 1 < o.p.length; i += 2) if (i == 0) q.moveTo(x(o.p[0]), y(o.p[1])); else q.lineTo(x(o.p[i]), y(o.p[i + 1]));
                    if (o.kind == Scene.FILL) { p.setStyle(Paint.Style.FILL); p.setAlpha(60); }
                    c.drawPath(q, p);
                    break;
                }
                case Scene.CIRCLE:
                    c.drawOval(x(o.p[0] - o.p[2]), y(o.p[1] + o.p[2]), x(o.p[0] + o.p[2]), y(o.p[1] - o.p[2]), p);
                    break;
                case Scene.DOT:
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(x(o.p[0]), y(o.p[1]), 4.5f * dp, p);
                    break;
                case Scene.FUNC: func(c, o, w, h); break;
                default: break;
            }
        }
        p.setPathEffect(null);
        // Beschriftung zuletzt, mit dunklem Rand gut lesbar und ganz im Bild
        for (Scene.Op o : s.ops) if (o.kind == Scene.TEXT) label(c, o.text, x(o.p[0]), y(o.p[1]), o.side, color(o.color), 14, w, h);
        c.restore();
    }

    private void label(Canvas c, String t, float x, float y, int side, int color, float size, int w, int h) {
        p.setTextSize(size * dp);
        float tw = p.measureText(t), l = side < 0 ? x - tw - 6 * dp : side == 0 ? x - tw / 2 : x + 7 * dp;
        l = Math.max(4 * dp, Math.min(w - tw - 4 * dp, l));
        float b = Math.max(size * dp, Math.min(h - 5 * dp, y + size * dp * .36f));
        p.setPathEffect(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3 * dp);
        p.setColor(Ui.PANEL | 0xFF000000);
        c.drawText(t, l, b, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawText(t, l, b, p);
    }

    private void axes(Canvas c, int w, int h) {
        double vx = w / sx, vy = h / sy, dx = step(vx), dy = step(vy), x0 = cx - vx / 2, y0 = cy - vy / 2;
        p.setPathEffect(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp);
        float ax = Math.max(0, Math.min(w, x(0))), ay = Math.max(0, Math.min(h, y(0)));
        p.setColor(0x22FFFFFF);
        for (double v = Math.ceil(x0 / dx) * dx; v <= x0 + vx; v += dx) c.drawLine(x(v), 0, x(v), h, p);
        for (double v = Math.ceil(y0 / dy) * dy; v <= y0 + vy; v += dy) c.drawLine(0, y(v), w, y(v), p);
        p.setStrokeWidth(1.5f * dp);
        p.setColor(0x99FFFFFF);
        c.drawLine(ax, 0, ax, h, p);
        c.drawLine(0, ay, w, ay, p);
        for (double v = Math.ceil(x0 / dx) * dx; v <= x0 + vx; v += dx) if (Math.abs(v) > dx / 2) label(c, MathTopics.n(Math.round(v / dx) * dx), x(v), ay + 10 * dp, 0, 0xFF8A97A3, 10, w, h);
        for (double v = Math.ceil(y0 / dy) * dy; v <= y0 + vy; v += dy) if (Math.abs(v) > dy / 2) label(c, MathTopics.n(Math.round(v / dy) * dy), ax, y(v), ax > w - 40 * dp ? -1 : 1, 0xFF8A97A3, 10, w, h);
    }

    private void func(Canvas c, Scene.Op o, int w, int h) {
        Path q = new Path();
        boolean pen = false;
        double last = 0;
        for (int i = 0; i <= w; i += 2) {
            double v = o.f.applyAsDouble(cx + (i - w / 2.0) / sx);
            if (Double.isNaN(v) || Double.isInfinite(v)) { pen = false; continue; }
            double yy = h / 2.0 - (v - cy) * sy;
            // Sprung über das ganze Bild = Polstelle, nicht verbinden
            if (pen && ((last < 0 && yy > h) || (last > h && yy < 0))) pen = false;
            float f = (float) Math.max(-3 * h, Math.min(4 * h, yy));
            if (pen) q.lineTo(i, f); else q.moveTo(i, f);
            pen = true;
            last = yy;
        }
        p.setStrokeWidth(2.5f * dp);
        c.drawPath(q, p);
    }
}
