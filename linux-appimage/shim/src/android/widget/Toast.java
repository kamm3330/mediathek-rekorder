package android.widget;

public class Toast {
    public static final int LENGTH_SHORT = 0, LENGTH_LONG = 1;
    private final CharSequence s; private final int d;
    private Toast(CharSequence s, int d) { this.s = s; this.d = d; }
    public static Toast makeText(android.content.Context c, CharSequence s, int d) { return new Toast(s, d); }
    public void show() { linux.App.toast(String.valueOf(s), d == LENGTH_LONG ? 3500 : 2000); }
    public void cancel() { }
    public void setGravity(int g, int x, int y) { }
}
