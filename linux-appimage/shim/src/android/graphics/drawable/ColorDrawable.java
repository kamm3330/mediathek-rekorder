package android.graphics.drawable;

public class ColorDrawable extends Drawable {
    private final int c;
    public ColorDrawable(int c) { this.c = c; }
    public int getColor() { return c; }
    @Override public void draw(android.graphics.Canvas k) { if (c >>> 24 != 0) { k.g.setPaint(new java.awt.Color(c, true)); k.g.fillRect(b.left, b.top, b.width(), b.height()); } }
}
