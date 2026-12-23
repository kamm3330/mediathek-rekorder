package android.graphics;

public class Rect {
    public int left, top, right, bottom;
    public Rect() { }
    public Rect(int l, int t, int r, int b) { set(l, t, r, b); }
    public Rect(Rect r) { set(r); }
    public void set(int l, int t, int r, int b) { left = l; top = t; right = r; bottom = b; }
    public void set(Rect r) { set(r.left, r.top, r.right, r.bottom); }
    public void offset(int x, int y) { left += x; right += x; top += y; bottom += y; }
    public int width() { return right - left; }
    public int height() { return bottom - top; }
    public int centerX() { return (left + right) >> 1; }
    public int centerY() { return (top + bottom) >> 1; }
    public boolean isEmpty() { return left >= right || top >= bottom; }
}
