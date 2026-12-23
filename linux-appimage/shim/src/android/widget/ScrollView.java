package android.widget;

import android.content.Context;
import android.graphics.*;
import android.view.*;
public class ScrollView extends FrameLayout {
    private boolean fill;
    private int target = -1;
    public ScrollView(Context c) { super(c); focusable = true; setDescendantFocusability(FOCUS_AFTER_DESCENDANTS); }
    public void setFillViewport(boolean b) { fill = b; requestLayout(); }
    public void setSmoothScrollingEnabled(boolean b) { }
    @Override protected int childHeightSpec(int hs, int used, int h) { return h > 0 ? childSpec(hs, used, h) : MeasureSpec.makeMeasureSpec(Math.max(0, MeasureSpec.getSize(hs) - used), MeasureSpec.UNSPECIFIED); }
    @Override protected void onMeasure(int ws, int hs) {
        super.onMeasure(ws, hs);
        if (!fill || kids.isEmpty() || MeasureSpec.getMode(hs) == MeasureSpec.UNSPECIFIED) return;
        View v = kids.get(0);
        int h = getMeasuredHeight() - pt - pb;
        if (v.getMeasuredHeight() < h) v.measure(childSpec(ws, pl + pr, v.getLayoutParams().width), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) { super.onLayout(ch, l, t, r, b); super.scrollTo(0, clamp(scrollY)); }
    private int range() { return kids.isEmpty() ? 0 : Math.max(0, kids.get(0).getHeight() - (getHeight() - pt - pb)); }
    private int clamp(int y) { return Math.max(0, Math.min(range(), y)); }
    @Override public void scrollTo(int x, int y) { target = -1; super.scrollTo(0, clamp(y)); }
    public final void smoothScrollBy(int x, int y) { smoothScrollTo(x, (target >= 0 ? target : scrollY) + y); }
    public final void smoothScrollTo(int x, int y) {
        y = clamp(y);
        boolean run = target >= 0;
        target = y;
        if (!run) post(step);
    }
    private final Runnable step = new Runnable() {
        @Override public void run() {
            if (target < 0) return;
            target = clamp(target);
            int d = target - scrollY, s = Math.abs(d) <= 3 ? d : (int) Math.round(d * 0.35);
            if (s == 0) s = d;
            ScrollView.super.scrollTo(0, scrollY + s);
            if (scrollY == target) target = -1; else postDelayed(this, 16);
        }
    };
    public boolean canScrollVertically(int d) { return d < 0 ? scrollY > 0 : scrollY < range(); }
    public boolean fullScroll(int dir) { int y = dir == FOCUS_UP ? 0 : range(); boolean m = y != scrollY; smoothScrollTo(0, y); return m; }
    public boolean pageScroll(int dir) { int h = getHeight(); boolean m = canScrollVertically(dir == FOCUS_UP ? -1 : 1); smoothScrollBy(0, dir == FOCUS_UP ? -h : h); return m; }
    /** Nachfahren (bzw. ein Rechteck darin) sichtbar rollen. */
    public void show(View v, Rect r) {
        if (kids.isEmpty()) return;
        Rect o = r == null ? new Rect(0, 0, v.getWidth(), v.getHeight()) : new Rect(r);
        offsetDescendantRectToMyCoords(v, o);
        int d = delta(o);
        if (d != 0) smoothScrollBy(0, d - (target >= 0 ? target - scrollY : 0));
    }
    private int delta(Rect o) {
        int h = getHeight(), top = scrollY + pt, bot = scrollY + h - pb;
        if (o.bottom > bot && o.top > top) return o.height() > h ? o.top - top : o.bottom - bot;
        if (o.top < top && o.bottom < bot) return o.height() > h ? o.bottom - bot : o.top - top;
        return 0;
    }
    @Override public void requestChildFocus(View child, View f) {
        if (isLayoutRequested() || getHeight() == 0) post(() -> { if (f.isFocused()) show(f, null); }); else show(f, null);
        super.requestChildFocus(child, f);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { return super.dispatchKeyEvent(e) || key(e); }
    private boolean key(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN || range() == 0) return false;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: return arrow(FOCUS_UP);
            case KeyEvent.KEYCODE_DPAD_DOWN: return arrow(FOCUS_DOWN);
            case KeyEvent.KEYCODE_PAGE_UP: return pageScroll(FOCUS_UP);
            case KeyEvent.KEYCODE_PAGE_DOWN: return pageScroll(FOCUS_DOWN);
            default: return false;
        }
    }
    private boolean arrow(int dir) {
        View cur = findFocus();
        if (cur == this) cur = null;
        View n = FocusFinder.getInstance().findNextFocus(this, cur, dir);
        int jump = getHeight() / 2;
        if (n != null && n != this) {
            Rect o = new Rect(0, 0, n.getWidth(), n.getHeight());
            offsetDescendantRectToMyCoords(n, o);
            if (o.top < scrollY + getHeight() + jump && o.bottom > scrollY - jump) { n.requestFocus(dir); return true; }
        }
        int at = target >= 0 ? target : scrollY, d = dir == FOCUS_UP ? -Math.min(jump, at) : Math.min(jump, range() - at);
        if (d == 0) return false;
        smoothScrollBy(0, d);
        return true;
    }
    @Override public boolean wheel(int x, int y, int d) { if (super.wheel(x, y, d)) return true; if (range() == 0) return false; smoothScrollBy(0, d * getHeight() / 6); return true; }
}
