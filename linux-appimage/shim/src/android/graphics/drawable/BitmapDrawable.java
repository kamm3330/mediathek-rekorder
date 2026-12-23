package android.graphics.drawable;

import android.graphics.*;
public class BitmapDrawable extends Drawable {
    private final Bitmap m;
    public BitmapDrawable(android.content.res.Resources r, Bitmap m) { this.m = m; }
    public BitmapDrawable(Bitmap m) { this.m = m; }
    public Bitmap getBitmap() { return m; }
    @Override public int getIntrinsicWidth() { return m.getWidth(); }
    @Override public int getIntrinsicHeight() { return m.getHeight(); }
    @Override public void draw(Canvas c) {
        java.awt.geom.AffineTransform t = c.g.getTransform();
        java.awt.image.BufferedImage i = m.near(b.width() * Math.abs(t.getScaleX()), b.height() * Math.abs(t.getScaleY()));
        if (i != null) c.g.drawImage(i, b.left, b.top, b.width(), b.height(), null);
    }
}
