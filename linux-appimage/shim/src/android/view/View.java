package android.view;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;

public class View implements Drawable.Callback {
    public static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8, NO_ID = -1;
    public static final int FOCUS_BACKWARD = 1, FOCUS_FORWARD = 2, FOCUS_LEFT = 17, FOCUS_UP = 33, FOCUS_RIGHT = 66, FOCUS_DOWN = 130;
    public static final int SYSTEM_UI_FLAG_FULLSCREEN = 4, SYSTEM_UI_FLAG_HIDE_NAVIGATION = 2, SYSTEM_UI_FLAG_IMMERSIVE_STICKY = 4096, SYSTEM_UI_FLAG_LAYOUT_STABLE = 256,
            SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN = 1024, SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION = 512, LAYER_TYPE_NONE = 0, LAYER_TYPE_SOFTWARE = 1, LAYER_TYPE_HARDWARE = 2,
            IMPORTANT_FOR_ACCESSIBILITY_NO = 2, TEXT_ALIGNMENT_CENTER = 4, SCROLLBARS_INSIDE_OVERLAY = 0, OVER_SCROLL_NEVER = 2;

    public interface OnClickListener { void onClick(View v); }
    public interface OnLongClickListener { boolean onLongClick(View v); }
    public interface OnFocusChangeListener { void onFocusChange(View v, boolean f); }
    public interface OnKeyListener { boolean onKey(View v, int k, KeyEvent e); }
    public interface OnLayoutChangeListener { void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob); }

    public static class MeasureSpec {
        public static final int UNSPECIFIED = 0, EXACTLY = 1 << 30, AT_MOST = 2 << 30;
        public static int makeMeasureSpec(int s, int m) { return Math.max(0, Math.min(s, (1 << 30) - 1)) | m; }
        public static int getSize(int s) { return s & ((1 << 30) - 1); }
        public static int getMode(int s) { return s & (3 << 30); }
    }

    protected final Context ctx;
    ViewGroup parent;
    int left, top, right, bottom, mw, mh, lastWs = -1, lastHs = -1;
    private boolean forced = true;
    protected int pl, pt, pr, pb, scrollX, scrollY, minW, minH;
    private int id = NO_ID, vis = VISIBLE;
    private Object tag;
    private java.util.Map<Integer, Object> tags;
    protected boolean focusable, clickable, longClickable, enabled = true, selected, activated, pressed, longDone;
    float scaleX = 1, scaleY = 1, alpha = 1, transX, transY;
    protected Drawable bg, fg;
    ViewGroup.LayoutParams lp;
    private OnClickListener onClick;
    private OnLongClickListener onLong;
    private OnFocusChangeListener onFocus;
    private OnKeyListener onKey;
    private ArrayList<OnLayoutChangeListener> onLayouts;
    private final int[] next = {NO_ID, NO_ID, NO_ID, NO_ID};
    private static int ids = 1;
    private static final android.os.Handler H = new android.os.Handler();
    private ViewPropertyAnimator anim;

    public View(Context c) { ctx = c; }

    public final Context getContext() { return ctx; }
    public android.content.res.Resources getResources() { return ctx.getResources(); }

    // ---------------------------------------------------------------- Baum

    public final ViewParent getParent() { return parent; }
    /** Oberste Ansicht (Fenster). */
    public View getRootView() { View v = this; while (v.parent != null) v = v.parent; return v; }
    Window.Decor decor() { View r = getRootView(); return r instanceof Window.Decor ? (Window.Decor) r : null; }
    public boolean isAttachedToWindow() { Window.Decor d = decor(); return d != null && d.win.shown; }
    public android.os.IBinder getWindowToken() { return null; }
    public void setId(int i) { id = i; }
    public int getId() { return id; }
    public static int generateViewId() { return ids++; }
    public void setTag(Object o) { tag = o; }
    public Object getTag() { return tag; }
    public void setTag(int k, Object o) { if (tags == null) tags = new java.util.HashMap<>(); tags.put(k, o); }
    public Object getTag(int k) { return tags == null ? null : tags.get(k); }
    @SuppressWarnings("unchecked") public final <T extends View> T findViewById(int i) { return (T) find(i); }
    View find(int i) { return i == id && i != NO_ID ? this : null; }
    @SuppressWarnings("unchecked") public final <T extends View> T findViewWithTag(Object o) { return (T) findTag(o); }
    View findTag(Object o) { return o != null && o.equals(tag) ? this : null; }
    public ViewGroup.LayoutParams getLayoutParams() { return lp; }
    public void setLayoutParams(ViewGroup.LayoutParams p) { lp = p; requestLayout(); }
    protected void onAttachedToWindow() { }
    protected void onDetachedFromWindow() { }
    void attach(boolean on) { if (on) onAttachedToWindow(); else { onDetachedFromWindow(); unpress(); } }

    // ---------------------------------------------------------------- Größe und Lage

    public final int getLeft() { return left; }
    public final int getTop() { return top; }
    public final int getRight() { return right; }
    public final int getBottom() { return bottom; }
    public final int getWidth() { return right - left; }
    public final int getHeight() { return bottom - top; }
    public final int getMeasuredWidth() { return mw; }
    public final int getMeasuredHeight() { return mh; }
    public float getX() { return left + transX; }
    public float getY() { return top + transY; }
    public int getScrollX() { return scrollX; }
    public int getScrollY() { return scrollY; }
    public void scrollTo(int x, int y) { if (x != scrollX || y != scrollY) { scrollX = x; scrollY = y; invalidate(); } }
    public void scrollBy(int x, int y) { scrollTo(scrollX + x, scrollY + y); }
    public int getPaddingLeft() { return pl; }
    public int getPaddingTop() { return pt; }
    public int getPaddingRight() { return pr; }
    public int getPaddingBottom() { return pb; }
    public void setPadding(int l, int t, int r, int b) { if (pl == l && pt == t && pr == r && pb == b) return; pl = l; pt = t; pr = r; pb = b; requestLayout(); invalidate(); }
    public void setMinimumWidth(int w) { minW = w; requestLayout(); }
    public void setMinimumHeight(int h) { minH = h; requestLayout(); }
    public int getMinimumHeight() { return minH; }
    public void getLocationInWindow(int[] o) {
        int x = 0, y = 0;
        for (View v = this; v.parent != null; v = v.parent) { x += v.left - v.parent.scrollX; y += v.top - v.parent.scrollY; }
        o[0] = x; o[1] = y;
    }
    public void getLocationOnScreen(int[] o) { getLocationInWindow(o); Window.Decor d = decor(); if (d != null) { o[0] += d.win.x; o[1] += d.win.y; } }

    public void postInvalidateOnAnimation() { postInvalidateDelayed(16); }
    public void postInvalidateDelayed(long ms) { H.postDelayed(this::invalidate, ms); }
    public void requestLayout() {
        if (linux.App.laying()) linux.App.again(this);
        forced = true;
        lastWs = -1;
        if (parent != null) { if (!((View) parent).forced) parent.requestLayout(); else linux.App.layoutSoon(); }
        else linux.App.layoutSoon();
    }
    public void forceLayout() { forced = true; lastWs = -1; }
    public boolean isLayoutRequested() { return forced; }

    public final void measure(int ws, int hs) {
        if (!forced && ws == lastWs && hs == lastHs) return;
        boolean f = forced;
        onMeasure(ws, hs);
        lastWs = ws; lastHs = hs;
        relayout = true;
        forced = f;
    }
    private boolean relayout = true;

    protected void onMeasure(int ws, int hs) { setMeasuredDimension(getDefaultSize(Math.max(minW, bg == null ? 0 : 0), ws), getDefaultSize(minH, hs)); }
    protected final void setMeasuredDimension(int w, int h) { mw = w; mh = h; }
    public static int getDefaultSize(int size, int spec) { return MeasureSpec.getMode(spec) == MeasureSpec.UNSPECIFIED ? size : MeasureSpec.getSize(spec); }
    public static int resolveSize(int size, int spec) {
        int m = MeasureSpec.getMode(spec), s = MeasureSpec.getSize(spec);
        return m == MeasureSpec.EXACTLY ? s : m == MeasureSpec.AT_MOST ? Math.min(size, s) : size;
    }

    public final void layout(int l, int t, int r, int b) {
        int ol = left, ot = top, or = right, ob = bottom;
        boolean ch = l != left || t != top || r != right || b != bottom;
        if (ch) {
            invalidate();
            left = l; top = t; right = r; bottom = b;
            invalidate();
            if (r - l != or - ol || b - t != ob - ot) onSizeChanged(r - l, b - t, or - ol, ob - ot);
        }
        if (ch || relayout || forced) {
            relayout = false;
            forced = false;
            onLayout(ch, l, t, r, b);
            if (onLayouts != null) for (OnLayoutChangeListener x : new ArrayList<>(onLayouts)) x.onLayoutChange(this, l, t, r, b, ol, ot, or, ob);
        }
        forced = false;
    }
    protected void onLayout(boolean ch, int l, int t, int r, int b) { }
    protected void onSizeChanged(int w, int h, int ow, int oh) { }
    public void addOnLayoutChangeListener(OnLayoutChangeListener l) { if (onLayouts == null) onLayouts = new ArrayList<>(); onLayouts.add(l); }
    public void removeOnLayoutChangeListener(OnLayoutChangeListener l) { if (onLayouts != null) onLayouts.remove(l); }

    // ---------------------------------------------------------------- Zeichnen

    public void invalidate() {
        int w = right - left, h = bottom - top;
        if (w <= 0 || h <= 0) return;
        View v = this;
        double x = 0, y = 0, x2 = w, y2 = h;
        while (true) {
            if (v.vis != VISIBLE) return;
            double cx = (v.right - v.left) / 2.0, cy = (v.bottom - v.top) / 2.0;
            // mit Rand für vergrößert dargestellte (angewählte) Elemente
            double s = Math.max(1.0, Math.max(v.scaleX, v.scaleY));
            x = cx + (x - cx) * s; x2 = cx + (x2 - cx) * s; y = cy + (y - cy) * s; y2 = cy + (y2 - cy) * s;
            if (v.parent == null) break;
            if (v.parent.clipChildren && v.scaleX == 1 && v.scaleY == 1) {
                x = Math.max(x, 0); y = Math.max(y, 0); x2 = Math.min(x2, v.right - v.left); y2 = Math.min(y2, v.bottom - v.top);
                if (x2 <= x || y2 <= y) return;
            }
            double dx = v.left + v.transX - v.parent.scrollX, dy = v.top + v.transY - v.parent.scrollY;
            x += dx; x2 += dx; y += dy; y2 += dy;
            v = v.parent;
        }
        if (v instanceof Window.Decor) {
            Window win = ((Window.Decor) v).win;
            if (win.shown) linux.App.dirty(win.x + (int) Math.floor(x) - 2, win.y + (int) Math.floor(y) - 2, (int) Math.ceil(x2 - x) + 4, (int) Math.ceil(y2 - y) + 4);
        }
    }
    public void postInvalidate() { H.post(this::invalidate); }

    /** Zustände für Hintergrund und Farben. */
    public int[] getDrawableState() {
        int[] s = new int[7];
        int n = 0;
        if (enabled) s[n++] = android.R.attr.state_enabled;
        if (isFocused()) s[n++] = android.R.attr.state_focused;
        if (pressed) s[n++] = android.R.attr.state_pressed;
        if (selected) s[n++] = android.R.attr.state_selected;
        if (activated) s[n++] = android.R.attr.state_activated;
        return java.util.Arrays.copyOf(s, n);
    }

    public void draw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (bg != null) { bg.setState(getDrawableState()); bg.setBounds(0, 0, w, h); bg.draw(c); }
        if (scrollX != 0 || scrollY != 0) c.g.translate(-scrollX, -scrollY);
        onDraw(c);
        dispatchDraw(c);
        if (scrollX != 0 || scrollY != 0) c.g.translate(scrollX, scrollY);
        if (fg != null) { fg.setState(getDrawableState()); fg.setBounds(0, 0, w, h); fg.draw(c); }
    }
    protected void onDraw(Canvas c) { }
    protected void dispatchDraw(Canvas c) { }
    public void setBackground(Drawable d) { bg = d; if (d != null) d.setCallback(this); invalidate(); }
    public void setBackgroundDrawable(Drawable d) { setBackground(d); }
    public Drawable getBackground() { return bg; }
    public void setBackgroundColor(int c) { setBackground(new android.graphics.drawable.ColorDrawable(c)); }
    public void setBackgroundResource(int r) { setBackground(r == 0 ? null : getResources().getDrawable(r)); }
    public void setForeground(Drawable d) { fg = d; if (d != null) d.setCallback(this); invalidate(); }
    protected boolean verifyDrawable(Drawable d) { return d == bg || d == fg; }
    @Override public void invalidateDrawable(Drawable d) { if (verifyDrawable(d)) invalidate(); }
    @Override public void scheduleDrawable(Drawable d, Runnable r, long w) { }
    @Override public void unscheduleDrawable(Drawable d, Runnable r) { }
    public void setAlpha(float a) { if (alpha != a) { alpha = a; invalidate(); } }
    public float getAlpha() { return alpha; }
    public void setScaleX(float s) { if (scaleX != s) { invalidate(); scaleX = s; invalidate(); } }
    public void setScaleY(float s) { if (scaleY != s) { invalidate(); scaleY = s; invalidate(); } }
    public float getScaleX() { return scaleX; }
    public float getScaleY() { return scaleY; }
    public void setTranslationX(float x) { invalidate(); transX = x; invalidate(); }
    public void setTranslationY(float y) { invalidate(); transY = y; invalidate(); }
    public ViewPropertyAnimator animate() { if (anim == null) anim = new ViewPropertyAnimator(this); return anim; }
    public void setVisibility(int v) {
        if (v == vis) return;
        boolean lay = v == GONE || vis == GONE;
        invalidate();
        vis = v;
        invalidate();
        if (v != VISIBLE && hasFocus()) dropFocus();
        if (lay) requestLayout();
    }
    public int getVisibility() { return vis; }
    public boolean isShown() { for (View v = this; v != null; v = v.parent) { if (v.vis != VISIBLE) return false; if (v instanceof Window.Decor) return ((Window.Decor) v).win.shown; } return false; }

    // Ohne Wirkung unter Linux
    public void setStateListAnimator(android.animation.StateListAnimator a) { }
    public void setDefaultFocusHighlightEnabled(boolean b) { }
    public void setContentDescription(CharSequence s) { }
    public void setSystemUiVisibility(int f) { }
    public void setVerticalScrollBarEnabled(boolean b) { }
    public void setHorizontalScrollBarEnabled(boolean b) { }
    public void setScrollbarFadingEnabled(boolean b) { }
    public void setScrollBarStyle(int s) { }
    public void setVerticalFadingEdgeEnabled(boolean b) { }
    public void setOverScrollMode(int m) { }
    public void setElevation(float e) { }
    public void setLayerType(int t, android.graphics.Paint p) { }
    public void setSoundEffectsEnabled(boolean b) { }
    public void setImportantForAccessibility(int m) { }
    public void setTextAlignment(int a) { }
    public void setClipToOutline(boolean b) { }
    public void setKeepScreenOn(boolean b) { }
    public void setFocusableInTouchMode(boolean b) { if (b) setFocusable(true); }
    public void setWillNotDraw(boolean b) { }

    // ---------------------------------------------------------------- Zustand

    public void setEnabled(boolean e) { if (enabled == e) return; enabled = e; if (!e && isFocused()) dropFocus(); invalidate(); }
    public boolean isEnabled() { return enabled; }
    public void setSelected(boolean s) { if (selected != s) { selected = s; invalidate(); } }
    public boolean isSelected() { return selected; }
    public void setActivated(boolean s) { if (activated != s) { activated = s; invalidate(); } }
    public boolean isActivated() { return activated; }
    public void setPressed(boolean s) { if (pressed != s) { pressed = s; invalidate(); } }
    public boolean isPressed() { return pressed; }
    public void setClickable(boolean c) { clickable = c; }
    public boolean isClickable() { return clickable; }
    public void setLongClickable(boolean c) { longClickable = c; }
    public void setFocusable(boolean f) { focusable = f; if (!f && isFocused()) dropFocus(); }
    public boolean isFocusable() { return focusable; }
    public void setOnClickListener(OnClickListener l) { clickable = true; onClick = l; }
    public void setOnLongClickListener(OnLongClickListener l) { longClickable = true; onLong = l; }
    public void setOnFocusChangeListener(OnFocusChangeListener l) { onFocus = l; }
    public void setOnKeyListener(OnKeyListener l) { onKey = l; }
    public boolean performClick() { if (onClick == null) return false; onClick.onClick(this); return true; }
    public boolean callOnClick() { return performClick(); }
    public boolean performLongClick() { return onLong != null && onLong.onLongClick(this); }

    public boolean post(Runnable r) { return H.post(r); }
    public boolean postDelayed(Runnable r, long ms) { return H.postDelayed(r, ms); }
    public boolean removeCallbacks(Runnable r) { H.removeCallbacks(r); return true; }

    // ---------------------------------------------------------------- Tasten

    public boolean dispatchKeyEvent(KeyEvent e) {
        if (onKey != null && enabled && onKey.onKey(this, e.getKeyCode(), e)) return true;
        return e.getAction() == KeyEvent.ACTION_DOWN ? onKeyDown(e.getKeyCode(), e) : onKeyUp(e.getKeyCode(), e);
    }

    private final Runnable longPress = () -> { if (pressed && isFocused() && performLongClick()) longDone = true; };

    public boolean onKeyDown(int k, KeyEvent e) {
        if (!KeyEvent.confirm(k)) return false;
        if (!enabled) return true;
        if (e.getRepeatCount() != 0 || !clickable && !longClickable) return false;
        setPressed(true);
        longDone = false;
        H.removeCallbacks(longPress);
        if (longClickable) H.postDelayed(longPress, 500);
        return true;
    }

    public boolean onKeyUp(int k, KeyEvent e) {
        if (!KeyEvent.confirm(k)) return false;
        if (!enabled) return true;
        if (!clickable || !pressed) { unpress(); return false; }
        boolean done = longDone;
        unpress();
        return done || performClick();
    }

    /** Gedrückt-Zustand vergessen (Fensterwechsel). */
    public void unpress() { H.removeCallbacks(longPress); setPressed(false); longDone = false; }

    // ---------------------------------------------------------------- Fokus

    public boolean isFocused() { Window.Decor d = decor(); return d != null && d.focus == this; }
    public boolean hasFocus() {
        Window.Decor d = decor();
        for (View v = d == null ? null : d.focus; v != null; v = v.parent) if (v == this) return true;
        return false;
    }
    public View findFocus() { Window.Decor d = decor(); return d != null && hasFocus() ? d.focus : null; }
    boolean canFocus() { return focusable && enabled && vis == VISIBLE; }
    public boolean hasFocusable() { ArrayList<View> l = new ArrayList<>(); addFocusables(l, FOCUS_DOWN); return !l.isEmpty(); }
    public ArrayList<View> getFocusables(int dir) { ArrayList<View> l = new ArrayList<>(); addFocusables(l, dir); return l; }
    public void addFocusables(ArrayList<View> l, int dir) { if (canFocus()) l.add(this); }
    public final boolean requestFocus() { return requestFocus(FOCUS_DOWN); }
    public final boolean requestFocus(int dir) { return requestFocus(dir, null); }
    public boolean requestFocus(int dir, Rect prev) { return takeFocus(dir, prev); }
    final boolean takeFocus(int dir, Rect prev) {
        if (!canFocus()) return false;
        for (View v = parent; v != null; v = v.parent) if (v.vis != VISIBLE || ((ViewGroup) v).descend == ViewGroup.FOCUS_BLOCK_DESCENDANTS) return false;
        Window.Decor d = decor();
        if (d == null) return false;
        if (d.focus == this) return true;
        View old = d.focus;
        d.focus = this;
        if (old != null) { old.unpress(); old.invalidate(); old.onFocusChanged(false, dir, null); }
        if (d.focus != this) return true;
        if (parent != null) parent.requestChildFocus(this, this);
        invalidate();
        onFocusChanged(true, dir, prev);
        return true;
    }
    public void clearFocus() { if (hasFocus()) dropFocus(); }
    /** Fokus abgeben; wie auf dem Fernseher bekommt ihn die erste mögliche Ansicht. */
    void dropFocus() {
        Window.Decor d = decor();
        if (d == null) return;
        View old = d.focus;
        d.focus = null;
        if (old != null) { old.unpress(); old.invalidate(); old.onFocusChanged(false, 0, null); }
        if (d.focus == null && d.win.shown) d.requestFocus(FOCUS_DOWN);
    }
    protected void onFocusChanged(boolean f, int dir, Rect prev) { invalidate(); if (onFocus != null) onFocus.onFocusChange(this, f); }
    public void getFocusedRect(Rect r) { r.set(scrollX, scrollY, scrollX + getWidth(), scrollY + getHeight()); }
    public View focusSearch(int dir) { return FocusFinder.getInstance().findNextFocus((ViewGroup) getRootView(), this, dir); }
    public void setNextFocusLeftId(int i) { next[0] = i; }
    public void setNextFocusUpId(int i) { next[1] = i; }
    public void setNextFocusRightId(int i) { next[2] = i; }
    public void setNextFocusDownId(int i) { next[3] = i; }
    int nextId(int dir) { return next[dir == FOCUS_LEFT ? 0 : dir == FOCUS_UP ? 1 : dir == FOCUS_RIGHT ? 2 : 3]; }
    /** Bereich sichtbar machen (Rollansichten darüber). */
    public boolean requestRectangleOnScreen(Rect r) { for (View v = this, p = parent; p != null; v = p, p = p.parent) if (p instanceof android.widget.ScrollView) ((android.widget.ScrollView) p).show(this, r); return true; }

    // ---------------------------------------------------------------- Maus

    /** Mausklick an der Stelle (Koordinaten dieser Ansicht); true = verbraucht. */
    public boolean mouse(int x, int y, boolean lng) {
        if (!enabled || !clickable && !longClickable && !focusable) return false;
        if (focusable) requestFocus();
        if (lng) performLongClick(); else performClick();
        return true;
    }
    public boolean wheel(int x, int y, int d) { return false; }
}
