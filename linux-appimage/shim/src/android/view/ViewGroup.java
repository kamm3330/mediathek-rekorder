package android.view;

import android.content.Context;
import android.graphics.*;
import java.util.ArrayList;

public abstract class ViewGroup extends View implements ViewParent {
    public static final int FOCUS_BEFORE_DESCENDANTS = 0x20000, FOCUS_AFTER_DESCENDANTS = 0x40000, FOCUS_BLOCK_DESCENDANTS = 0x60000;
    public static class LayoutParams {
        public static final int MATCH_PARENT = -1, WRAP_CONTENT = -2;
        public int width, height;
        public LayoutParams(int w, int h) { width = w; height = h; }
    }
    public static class MarginLayoutParams extends LayoutParams {
        public int leftMargin, topMargin, rightMargin, bottomMargin;
        public MarginLayoutParams(int w, int h) { super(w, h); }
        public void setMargins(int l, int t, int r, int b) { leftMargin = l; topMargin = t; rightMargin = r; bottomMargin = b; }
        void copy(LayoutParams o) { if (o instanceof MarginLayoutParams) { MarginLayoutParams m = (MarginLayoutParams) o; setMargins(m.leftMargin, m.topMargin, m.rightMargin, m.bottomMargin); } }
    }

    protected final ArrayList<View> kids = new ArrayList<>();
    boolean clipChildren = true, clipToPadding = true;
    int descend = FOCUS_BEFORE_DESCENDANTS;

    public ViewGroup(Context c) { super(c); }

    /** Lagevorgaben in die passende Art umwandeln. */
    protected LayoutParams convert(LayoutParams p) { return p == null ? new LayoutParams(-2, -2) : p; }

    public int getChildCount() { return kids.size(); }
    public View getChildAt(int i) { return i < 0 || i >= kids.size() ? null : kids.get(i); }
    public int indexOfChild(View v) { return kids.indexOf(v); }
    public void addView(View v) { addView(v, -1, v.lp); }
    public void addView(View v, int i) { addView(v, i, v.lp); }
    public void addView(View v, int w, int h) { addView(v, -1, new LayoutParams(w, h)); }
    public void addView(View v, LayoutParams p) { addView(v, -1, p); }
    public void addView(View v, int i, LayoutParams p) {
        if (v.parent != null) throw new IllegalStateException("The specified child already has a parent.");
        v.lp = convert(p);
        attachKid(v, i);
        requestLayout();
    }
    protected void attachKid(View v, int i) {
        kids.add(i < 0 ? kids.size() : i, v);
        v.parent = this;
        v.forceLayout();
        if (isAttachedToWindow()) v.attach(true);
        v.invalidate();
    }
    protected void detachKid(View v) {
        v.invalidate();
        Window.Decor d = decor();
        boolean had = v.hasFocus();
        View old = had ? d.focus : null;
        if (isAttachedToWindow()) v.attach(false);
        if (had) { d.focus = null; old.unpress(); }
        kids.remove(v);
        v.parent = null;
        if (had) { old.onFocusChanged(false, 0, null); if (d.focus == null && d.win.shown) d.requestFocus(FOCUS_DOWN); }
    }
    public void removeView(View v) { if (v != null && v.parent == this) { detachKid(v); requestLayout(); invalidate(); } }
    public void removeViewAt(int i) { removeView(kids.get(i)); }
    public void removeAllViews() { while (!kids.isEmpty()) removeView(kids.get(kids.size() - 1)); }
    public void bringChildToFront(View v) { if (kids.remove(v)) { kids.add(v); requestLayout(); invalidate(); } }
    @Override void attach(boolean on) { super.attach(on); for (View v : new ArrayList<>(kids)) v.attach(on); }
    @Override public void forceLayout() { super.forceLayout(); }
    @Override View find(int i) { View r = super.find(i); for (int k = 0; r == null && k < kids.size(); k++) r = kids.get(k).find(i); return r; }
    @Override View findTag(Object o) { View r = super.findTag(o); for (int k = 0; r == null && k < kids.size(); k++) r = kids.get(k).findTag(o); return r; }
    public void setClipChildren(boolean b) { clipChildren = b; invalidate(); }
    public void setClipToPadding(boolean b) { clipToPadding = b; invalidate(); }
    public void setDescendantFocusability(int m) { descend = m; }
    public void setMotionEventSplittingEnabled(boolean b) { }

    public static int childSpec(int spec, int pad, int dim) {
        int m = MeasureSpec.getMode(spec), s = Math.max(0, MeasureSpec.getSize(spec) - pad);
        if (dim >= 0) return MeasureSpec.makeMeasureSpec(dim, MeasureSpec.EXACTLY);
        if (m == MeasureSpec.EXACTLY) return MeasureSpec.makeMeasureSpec(s, dim == -1 ? MeasureSpec.EXACTLY : MeasureSpec.AT_MOST);
        if (m == MeasureSpec.AT_MOST) return MeasureSpec.makeMeasureSpec(s, MeasureSpec.AT_MOST);
        return MeasureSpec.makeMeasureSpec(s, MeasureSpec.UNSPECIFIED);
    }
    public static int getChildMeasureSpec(int spec, int pad, int dim) { return childSpec(spec, pad, dim); }

    @Override protected void dispatchDraw(Canvas c) {
        java.awt.Shape clip = null;
        boolean pad = clipToPadding && (pl | pt | pr | pb) != 0;
        if (pad) { clip = c.g.getClip(); c.clipRect(scrollX + pl, scrollY + pt, scrollX + getWidth() - pr, scrollY + getHeight() - pb); }
        for (int i = 0; i < kids.size(); i++) drawChild(c, kids.get(i));
        if (pad) c.g.setClip(clip);
    }

    protected void drawChild(Canvas c, View v) {
        if (v.getVisibility() != VISIBLE || v.alpha <= 0) return;
        double x = v.left + v.transX, y = v.top + v.transY, w = v.getWidth(), h = v.getHeight();
        if (w <= 0 || h <= 0) return;
        boolean clips = clipChildren && v.scaleX == 1 && v.scaleY == 1;
        if (clips || !(v instanceof ViewGroup)) {
            double mx = w * Math.max(0, v.scaleX - 1) / 2 + 2, my = h * Math.max(0, v.scaleY - 1) / 2 + 2;
            if (c.outside(x - mx, y - my, x + w + mx, y + h + my)) return;
        }
        java.awt.geom.AffineTransform t = c.g.getTransform();
        java.awt.Shape clip = c.g.getClip();
        java.awt.Composite comp = c.g.getComposite();
        c.g.translate(x, y);
        if (v.scaleX != 1 || v.scaleY != 1) { c.g.translate(w / 2, h / 2); c.g.scale(v.scaleX, v.scaleY); c.g.translate(-w / 2, -h / 2); }
        if (clips) c.g.clip(new java.awt.geom.Rectangle2D.Double(0, 0, w, h));
        if (v.alpha < 1) c.g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, v.alpha));
        v.draw(c);
        c.g.setTransform(t);
        c.g.setClip(clip);
        c.g.setComposite(comp);
    }

    // ---------------------------------------------------------------- Tasten und Fokus

    /** Kind auf dem Weg zum Fokus. */
    public View getFocusedChild() {
        Window.Decor d = decor();
        for (View v = d == null ? null : d.focus; v != null; v = v.parent) if (v.parent == this) return v;
        return null;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (isFocused()) return super.dispatchKeyEvent(e);
        View f = getFocusedChild();
        return f != null && f.dispatchKeyEvent(e);
    }
    @Override public void addFocusables(ArrayList<View> l, int dir) {
        if (getVisibility() != VISIBLE) return;
        int n = l.size();
        if (descend == FOCUS_BEFORE_DESCENDANTS) super.addFocusables(l, dir);
        if (descend != FOCUS_BLOCK_DESCENDANTS) for (View v : kids) if (v.getVisibility() == VISIBLE) v.addFocusables(l, dir);
        if (descend == FOCUS_AFTER_DESCENDANTS && l.size() == n || descend == FOCUS_BLOCK_DESCENDANTS) super.addFocusables(l, dir);
    }
    @Override public boolean requestFocus(int dir, Rect prev) {
        if (descend == FOCUS_BLOCK_DESCENDANTS) return takeFocus(dir, prev);
        if (descend == FOCUS_BEFORE_DESCENDANTS) return takeFocus(dir, prev) || inDescendants(dir, prev);
        return inDescendants(dir, prev) || takeFocus(dir, prev);
    }
    protected boolean inDescendants(int dir, Rect prev) {
        boolean fwd = (dir & FOCUS_FORWARD) != 0;
        for (int n = kids.size(), i = fwd ? 0 : n - 1; i >= 0 && i < n; i += fwd ? 1 : -1) {
            View v = kids.get(i);
            if (v.getVisibility() == VISIBLE && v.requestFocus(dir, prev)) return true;
        }
        return false;
    }
    public void requestChildFocus(View child, View focused) { if (parent != null) parent.requestChildFocus(this, focused); }
    /** Rechteck eines Nachkommen in eigene Koordinaten umrechnen. */
    public final void offsetDescendantRectToMyCoords(View d, Rect r) {
        for (View v = d; v != this && v.parent != null; v = v.parent) r.offset(v.left - v.parent.scrollX * (v.parent == this ? 0 : 1), v.top - v.parent.scrollY * (v.parent == this ? 0 : 1));
    }

    @Override public boolean mouse(int x, int y, boolean lng) {
        if (descend != FOCUS_BLOCK_DESCENDANTS || clickable) for (int i = kids.size() - 1; i >= 0; i--) {
            View v = kids.get(i);
            int cx = x + scrollX - v.left, cy = y + scrollY - v.top;
            if (v.getVisibility() == VISIBLE && cx >= 0 && cy >= 0 && cx < v.getWidth() && cy < v.getHeight() && v.mouse(cx, cy, lng)) return true;
        }
        return super.mouse(x, y, lng);
    }
    @Override public boolean wheel(int x, int y, int d) {
        for (int i = kids.size() - 1; i >= 0; i--) {
            View v = kids.get(i);
            int cx = x + scrollX - v.left, cy = y + scrollY - v.top;
            if (v.getVisibility() == VISIBLE && cx >= 0 && cy >= 0 && cx < v.getWidth() && cy < v.getHeight() && v.wheel(cx, cy, d)) return true;
        }
        return false;
    }
}
