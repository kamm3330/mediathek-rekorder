package android.widget;

import android.content.Context;
import android.graphics.*;
import android.view.*;
public class HorizontalScrollView extends FrameLayout {
    private int target = -1;
    public HorizontalScrollView(Context c) { super(c); focusable = true; setDescendantFocusability(FOCUS_AFTER_DESCENDANTS); }
    public void setFillViewport(boolean b) { }
    @Override protected int childWidthSpec(int ws, int used, int w) { return w > 0 ? childSpec(ws, used, w) : MeasureSpec.makeMeasureSpec(Math.max(0, MeasureSpec.getSize(ws) - used), MeasureSpec.UNSPECIFIED); }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) { super.onLayout(ch, l, t, r, b); super.scrollTo(clamp(scrollX), 0); }
    private int range() { return kids.isEmpty() ? 0 : Math.max(0, kids.get(0).getWidth() - (getWidth() - pl - pr)); }
    private int clamp(int x) { return Math.max(0, Math.min(range(), x)); }
    @Override public void scrollTo(int x, int y) { target = -1; super.scrollTo(clamp(x), 0); }
    public final void smoothScrollTo(int x, int y) { boolean run = target >= 0; target = clamp(x); if (!run) post(step); }
    public final void smoothScrollBy(int x, int y) { smoothScrollTo((target >= 0 ? target : scrollX) + x, 0); }
    private final Runnable step = new Runnable() {
        @Override public void run() {
            if (target < 0) return;
            target = clamp(target);
            int d = target - scrollX, s = Math.abs(d) <= 3 ? d : (int) Math.round(d * 0.35);
            if (s == 0) s = d;
            HorizontalScrollView.super.scrollTo(scrollX + s, 0);
            if (scrollX == target) target = -1; else postDelayed(this, 16);
        }
    };
    private void show(View v) {
        Rect o = new Rect(0, 0, v.getWidth(), v.getHeight());
        offsetDescendantRectToMyCoords(v, o);
        int l = scrollX + pl, r = scrollX + getWidth() - pr, d = o.right > r && o.left > l ? o.width() > getWidth() ? o.left - l : o.right - r : o.left < l && o.right < r ? o.left - l : 0;
        if (d != 0) smoothScrollTo(scrollX + d, 0); else target = -1;
    }
    @Override public void requestChildFocus(View c, View f) {
        if (isLayoutRequested() || getWidth() == 0) post(() -> { if (f.isFocused()) show(f); }); else show(f);
        super.requestChildFocus(c, f);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (super.dispatchKeyEvent(e)) return true;
        int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN || k != KeyEvent.KEYCODE_DPAD_LEFT && k != KeyEvent.KEYCODE_DPAD_RIGHT || range() == 0) return false;
        View cur = findFocus(), n = FocusFinder.getInstance().findNextFocus(this, cur == this ? null : cur, k == KeyEvent.KEYCODE_DPAD_LEFT ? FOCUS_LEFT : FOCUS_RIGHT);
        if (n == null || n == this) return false;
        n.requestFocus(k == KeyEvent.KEYCODE_DPAD_LEFT ? FOCUS_LEFT : FOCUS_RIGHT);
        return true;
    }
}
