package android.view;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.widget.FrameLayout;

/** Ein Fenster (Seite oder Dialog) auf der einen Zeichenfläche. */
public class Window {
    public static final class Decor extends FrameLayout {
        public final Window win;
        View focus;
        Decor(Context c, Window w) { super(c); win = w; }
        public View focused() { return focus; }
        @Override public void draw(Canvas c) { super.draw(c); }
        @Override public boolean dispatchKeyEvent(KeyEvent e) { return win.cb != null ? win.cb.dispatchKeyEvent(e) : superKey(e); }
        public boolean superKey(KeyEvent e) { return super.dispatchKeyEvent(e); }
    }
    public interface Callback { boolean dispatchKeyEvent(KeyEvent e); }

    public final Decor decor;
    public final FrameLayout content;
    public Callback cb;
    public boolean shown;
    /** Dialog: abdunkeln, Größe nach Inhalt. */
    public boolean dialog;
    public int x, y, width = -1, height = -1, flags;
    public Runnable onOutside;

    public Window(Context c) {
        decor = new Decor(c, this);
        content = new FrameLayout(c);
        content.setId(android.R.id.content);
        decor.addView(content, new FrameLayout.LayoutParams(-1, -1));
    }
    public View getDecorView() { return decor; }
    public void setContentView(View v, ViewGroup.LayoutParams p) {
        content.removeAllViews();
        content.addView(v, p == null ? new FrameLayout.LayoutParams(-1, -1) : new FrameLayout.LayoutParams(p.width, p.height));
        if (shown && decor.focus == null) decor.requestFocus(View.FOCUS_DOWN);
    }
    public void addFlags(int f) { flags |= f; linux.App.keepAwake(); }
    public void clearFlags(int f) { flags &= ~f; linux.App.keepAwake(); }
    public void setBackgroundDrawable(Drawable d) { decor.setBackground(d); }
    public void setLayout(int w, int h) { width = w; height = h; decor.requestLayout(); }
    public void setSoftInputMode(int m) { }
    public void setDimAmount(float f) { }
    public void setGravity(int g) { }
    public WindowManager.LayoutParams getAttributes() { return new WindowManager.LayoutParams(); }
    public void setAttributes(WindowManager.LayoutParams p) { }

    /** Anordnen. */
    public void place(int W, int H) {
        int EX = View.MeasureSpec.EXACTLY, AT = View.MeasureSpec.AT_MOST;
        if (!dialog) {
            decor.measure(View.MeasureSpec.makeMeasureSpec(W, EX), View.MeasureSpec.makeMeasureSpec(H, EX));
            decor.layout(0, 0, W, H);
            return;
        }
        int w = width == -1 ? W : width > 0 ? Math.min(W, width) : Math.round(W * 0.62f), h = height == -1 ? H : height > 0 ? Math.min(H, height) : Math.round(H * 0.92f);
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, EX), View.MeasureSpec.makeMeasureSpec(h, height == -1 || height > 0 ? EX : AT));
        int nx = (W - decor.getMeasuredWidth()) / 2, ny = (H - decor.getMeasuredHeight()) / 2;
        if (nx != x || ny != y) { decor.invalidate(); x = nx; y = ny; decor.invalidate(); }
        decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
    }
}
