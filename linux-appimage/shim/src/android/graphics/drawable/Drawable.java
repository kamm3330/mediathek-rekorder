package android.graphics.drawable;

import android.graphics.*;
public abstract class Drawable {
    public interface Callback { void invalidateDrawable(Drawable d); void scheduleDrawable(Drawable d, Runnable r, long when); void unscheduleDrawable(Drawable d, Runnable r); }
    protected final Rect b = new Rect();
    protected Callback cb;
    protected int[] state = {};
    public void setBounds(int l, int t, int r, int bo) { b.set(l, t, r, bo); }
    public Rect getBounds() { return b; }
    public void setCallback(Callback c) { cb = c; }
    public int getIntrinsicWidth() { return -1; }
    public int getIntrinsicHeight() { return -1; }
    public abstract void draw(Canvas c);
    public void invalidateSelf() { if (cb != null) cb.invalidateDrawable(this); }
    public boolean setState(int[] s) { boolean ch = !java.util.Arrays.equals(state, s); state = s; return ch && isStateful(); }
    public boolean isStateful() { return false; }
    public void setAlpha(int a) { }
    public Drawable mutate() { return this; }
}
