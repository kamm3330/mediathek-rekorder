package android.graphics;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.*;
import java.util.ArrayDeque;

/** Zeichenfläche über Java2D. */
public class Canvas {
    public Graphics2D g;
    private final ArrayDeque<Object[]> stack = new ArrayDeque<>();
    public Canvas(Graphics2D g) { this.g = g; hints(g); }
    public Canvas(Bitmap b) { this(b.img.createGraphics()); }
    public static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }
    public int save() { stack.push(new Object[]{g.getTransform(), g.getClip(), g.getComposite()}); return stack.size(); }
    public void restore() {
        Object[] o = stack.pop();
        g.setTransform((AffineTransform) o[0]); g.setClip((java.awt.Shape) o[1]); g.setComposite((java.awt.Composite) o[2]);
    }
    public void translate(float x, float y) { g.translate((double) x, (double) y); }
    public void scale(float x, float y) { g.scale(x, y); }
    public void scale(float x, float y, float px, float py) { g.translate((double) px, (double) py); g.scale(x, y); g.translate((double) -px, (double) -py); }
    public void rotate(float d) { g.rotate(Math.toRadians(d)); }
    public boolean clipRect(float l, float t, float r, float b) { g.clip(new Rectangle2D.Float(l, t, Math.max(0, r - l), Math.max(0, b - t))); return true; }
    /** Liegt das Rechteck ganz außerhalb des neu zu zeichnenden Bereichs? */
    public boolean outside(double l, double t, double r, double b) {
        java.awt.Rectangle c = g.getClipBounds();
        return c != null && (r <= c.x || b <= c.y || l >= c.x + c.width || t >= c.y + c.height);
    }
    private void paint(java.awt.Shape s, Paint p) {
        g.setPaint(p.shader instanceof LinearGradient ? ((LinearGradient) p.shader).paint : new java.awt.Color(p.getColor(), true));
        if (p.style != Paint.Style.STROKE) g.fill(s);
        if (p.style != Paint.Style.FILL) { g.setStroke(p.stroke()); g.draw(s); }
    }
    public void drawColor(int c) { java.awt.Rectangle r = g.getClipBounds(); if (r != null) { g.setPaint(new java.awt.Color(c, true)); g.fill(r); } }
    public void drawCircle(float x, float y, float r, Paint p) { paint(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r), p); }
    public void drawOval(RectF r, Paint p) { paint(new Ellipse2D.Float(r.left, r.top, r.width(), r.height()), p); }
    public void drawLine(float a, float b, float c, float d, Paint p) { g.setPaint(new java.awt.Color(p.getColor(), true)); g.setStroke(p.stroke()); g.draw(new Line2D.Float(a, b, c, d)); }
    public void drawRect(float l, float t, float r, float b, Paint p) { paint(new Rectangle2D.Float(l, t, r - l, b - t), p); }
    public void drawRect(RectF r, Paint p) { drawRect(r.left, r.top, r.right, r.bottom, p); }
    public void drawRect(Rect r, Paint p) { drawRect(r.left, r.top, r.right, r.bottom, p); }
    public void drawRoundRect(float l, float t, float r, float b, float rx, float ry, Paint p) { paint(new RoundRectangle2D.Float(l, t, r - l, b - t, 2 * rx, 2 * ry), p); }
    public void drawRoundRect(RectF r, float rx, float ry, Paint p) { drawRoundRect(r.left, r.top, r.right, r.bottom, rx, ry, p); }
    public void drawPath(Path x, Paint p) { paint(x.p, p); }
    public void drawText(String s, float x, float y, Paint p) {
        if (p.align != Paint.Align.LEFT) x -= p.font().width(s) / (p.align == Paint.Align.CENTER ? 2 : 1);
        g.setPaint(new java.awt.Color(p.getColor(), true));
        p.font().draw(g, s, x, y);
    }
    public void drawBitmap(Bitmap b, float x, float y, Paint p) { g.drawImage(b.img, AffineTransform.getTranslateInstance(x, y), null); }
}
