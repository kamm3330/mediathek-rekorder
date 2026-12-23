package android.graphics;

public class LinearGradient extends Shader {
    public final java.awt.Paint paint;
    public LinearGradient(float x0, float y0, float x1, float y1, int a, int b, TileMode m) {
        paint = x0 == x1 && y0 == y1 ? new java.awt.Color(b, true) : new java.awt.GradientPaint(x0, y0, new java.awt.Color(a, true), x1, y1, new java.awt.Color(b, true));
    }
}
