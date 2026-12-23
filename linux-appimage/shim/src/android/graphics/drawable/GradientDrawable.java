package android.graphics.drawable;

import java.awt.*;
import java.awt.geom.*;
import android.graphics.Canvas;
public class GradientDrawable extends Drawable {
    public static final int RECTANGLE = 0, OVAL = 1;
    public enum Orientation { TOP_BOTTOM, TR_BL, RIGHT_LEFT, BR_TL, BOTTOM_TOP, BL_TR, LEFT_RIGHT, TL_BR }
    private Orientation o = Orientation.TOP_BOTTOM;
    private int[] colors;
    private int color, stroke, strokeColor, shape;
    private float radius;
    public GradientDrawable() { }
    public GradientDrawable(Orientation o, int[] c) { this.o = o; colors = c; }
    public void setColor(int c) { color = c; colors = null; invalidateSelf(); }
    public void setColors(int[] c) { colors = c; invalidateSelf(); }
    public void setCornerRadius(float r) { radius = r; invalidateSelf(); }
    public void setShape(int s) { shape = s; }
    public void setStroke(int w, int c) { stroke = w; strokeColor = c; invalidateSelf(); }
    @Override public void draw(Canvas c) {
        int w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        Graphics2D g = c.g;
        double in = stroke / 2.0;
        java.awt.Shape s = shape == OVAL ? new Ellipse2D.Double(b.left + in, b.top + in, w - 2 * in, h - 2 * in)
                : radius > 0 ? new RoundRectangle2D.Double(b.left + in, b.top + in, w - 2 * in, h - 2 * in, 2 * radius, 2 * radius)
                : new Rectangle2D.Double(b.left + in, b.top + in, w - 2 * in, h - 2 * in);
        if (colors != null) {
            float x0 = b.left, y0 = b.top, x1 = b.left, y1 = b.bottom;
            if (o == Orientation.BOTTOM_TOP) { y0 = b.bottom; y1 = b.top; }
            else if (o == Orientation.LEFT_RIGHT) { x1 = b.right; y1 = b.top; }
            else if (o == Orientation.RIGHT_LEFT) { x0 = b.right; y1 = b.top; }
            else if (o == Orientation.TL_BR) x1 = b.right;
            float[] f = new float[colors.length];
            Color[] k = new Color[colors.length];
            for (int i = 0; i < f.length; i++) { f[i] = i / (float) (f.length - 1); k[i] = new Color(colors[i], true); }
            g.setPaint(new LinearGradientPaint(x0, y0, x1, y1, f, k));
            g.fill(s);
        } else if (color >>> 24 != 0) {
            g.setPaint(new Color(color, true));
            g.fill(s);
        }
        if (stroke > 0) { g.setPaint(new Color(strokeColor, true)); g.setStroke(new BasicStroke(stroke)); g.draw(s); }
    }
}
