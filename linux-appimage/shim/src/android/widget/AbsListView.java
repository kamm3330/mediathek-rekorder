package android.widget;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import java.util.*;

/** Gemeinsamer Kern von ListView (1 Spalte) und GridView. */
public abstract class AbsListView extends AdapterView<ListAdapter> {
    public interface OnScrollListener { int SCROLL_STATE_IDLE = 0; void onScrollStateChanged(AbsListView v, int s); void onScroll(AbsListView v, int first, int n, int total); }
    public static class LayoutParams extends ViewGroup.LayoutParams { public LayoutParams(int w, int h) { super(w, h); } }

    protected ListAdapter ad;
    protected int first, sel = -1, cols = 1, colW, hs, vs, x0;
    private int anchor = -1, anchorTop;
    private boolean changed = true, inLayout;
    private Drawable selector;
    private boolean onTop;
    private OnScrollListener scroll;
    private int told = -2;
    private final Map<Integer, ArrayDeque<View>> scrap = new HashMap<>();
    private final Map<View, Integer> types = new WeakHashMap<>();
    private final Runnable observer = () -> { changed = true; if (hasFocus() && !canFocus0()) clearFocus(); requestLayout(); invalidate(); };

    AbsListView(Context c) { super(c); focusable = clickable = true; setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS); }

    // ---------------------------------------------------------------- Einstellungen

    public void setAdapter(ListAdapter a) {
        if (ad != null) ad.unregisterObserver(observer);
        ad = a;
        dropAll(); scrap.clear();
        first = 0; anchor = -1; told = -2;
        sel = a != null && a.getCount() > 0 ? next(0, 1) : -1;
        if (a != null) a.registerObserver(observer);
        changed = true;
        requestLayout();
    }
    public ListAdapter getAdapter() { return ad; }
    public int getCount() { return ad == null ? 0 : ad.getCount(); }
    public Object getItemAtPosition(int i) { return ad == null || i < 0 ? null : ad.getItem(i); }
    public int getSelectedItemPosition() { return sel; }
    public Object getSelectedItem() { return sel < 0 || sel >= getCount() ? null : ad.getItem(sel); }
    public View getSelectedView() { return sel >= 0 && !kids.isEmpty() ? getChildAt(sel - first) : null; }
    public int getFirstVisiblePosition() { return first; }
    public int getLastVisiblePosition() { return first + kids.size() - 1; }
    public void setSelector(Drawable d) { selector = d; }
    public void setSelector(int r) { selector = new ColorDrawable(0); }
    public Drawable getSelector() { return selector; }
    public void setDrawSelectorOnTop(boolean b) { onTop = b; }
    public void setOnScrollListener(OnScrollListener l) { scroll = l; }
    public void setChoiceMode(int m) { }
    public void setFastScrollEnabled(boolean b) { }
    public void setCacheColorHint(int c) { }
    public void setSelection(int i) { setSelectionFromTop(i, 0); }
    public void setSelectionFromTop(int i, int y) {
        int n = getCount();
        if (i < 0 || i >= n) return;
        sel = i;
        anchor = i / cols; anchorTop = pt + y;
        requestLayout();
        invalidate();
    }
    public void smoothScrollToPosition(int i) { ensure(i, 0); }
    private boolean canFocus0() { return getCount() > 0; }
    @Override public boolean isFocusable() { return super.isFocusable() && canFocus0(); }
    @Override public void addFocusables(ArrayList<View> l, int dir) { if (canFocus0()) super.addFocusables(l, dir); }
    @Override public boolean requestFocus(int dir, Rect prev) { return canFocus0() && super.requestFocus(dir, prev); }

    // ---------------------------------------------------------------- Einträge

    private View obtain(int i) {
        int t = ad.getItemViewType(i);
        ArrayDeque<View> q = scrap.get(t);
        View old = q == null || q.isEmpty() ? null : q.pop(), v = ad.getView(i, old, this);
        if (v.getLayoutParams() == null) v.setLayoutParams(new LayoutParams(-1, -2));
        types.put(v, t);
        return v;
    }
    private void drop(View v) { detachKid(v); scrap.computeIfAbsent(types.getOrDefault(v, 0), k -> new ArrayDeque<>()).push(v); }
    private void dropAll() { while (!kids.isEmpty()) drop(kids.get(kids.size() - 1)); }
    private void size(View v) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        v.measure(MeasureSpec.makeMeasureSpec(colW, MeasureSpec.EXACTLY), p.height > 0 ? MeasureSpec.makeMeasureSpec(p.height, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
    }
    protected abstract void columns(int w);

    @Override protected void onMeasure(int ws, int hs0) {
        int W = MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED ? 400 : MeasureSpec.getSize(ws), hm = MeasureSpec.getMode(hs0), H = MeasureSpec.getSize(hs0);
        columns(W - pl - pr);
        if (hm != MeasureSpec.EXACTLY) {
            int h = pt + pb, n = getCount(), max = hm == MeasureSpec.AT_MOST ? H : 1 << 24;
            for (int i = 0; i < n && h < max; i += cols) {
                View v = obtain(i);
                attachKid(v, -1);
                size(v);
                h += v.getMeasuredHeight() + (i > 0 ? vs : 0);
                drop(v);
            }
            changed = true;
            H = Math.min(h, max);
        }
        setMeasuredDimension(W, H);
    }

    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) { fill(); }

    /** Sichtbare Einträge aufbauen. */
    private void fill() {
        if (inLayout) return;
        inLayout = true;
        try {
            int n = getCount(), rows = (n + cols - 1) / cols, bot = getHeight() - pb;
            columns(getWidth() - pl - pr);
            if (sel >= n) sel = n - 1;
            if (sel < 0 && n > 0) sel = next(0, 1);
            if (n == 0) { dropAll(); first = 0; anchor = -1; changed = false; notifySel(); return; }
            Map<Integer, View> have = new HashMap<>();
            int row = anchor, top = anchorTop;
            if (row < 0) { row = first / cols; top = kids.isEmpty() ? pt : kids.get(0).getTop(); }
            if (row >= rows) { row = rows - 1; top = pt; }
            anchor = -1;
            if (changed) dropAll(); else for (int i = 0; i < kids.size(); i++) have.put(first + i, kids.get(i));
            changed = false;
            ArrayDeque<int[]> list = new ArrayDeque<>(); // Zeile, oben, Höhe
            TreeMap<Integer, View> now = new TreeMap<>();
            int y = top, a = row;
            while (a < rows && y < bot) { int h = row(a, n, have, now); list.addLast(new int[]{a, y, h}); y += h + vs; a++; }
            int end = list.isEmpty() ? top : y - vs, up = row - 1;
            if (list.isEmpty()) { end = top; }
            int start = top;
            while (up >= 0 && (start - vs > 0 || end < bot && start - vs > pt - (bot - end))) { int h = row(up, n, have, now); start -= vs + h; list.addFirst(new int[]{up, start, h}); up--; }
            int shift = 0;
            if (end < bot) shift = up < 0 ? Math.min(bot - end, Math.max(0, pt - start)) : bot - end;
            if (up < 0 && start + shift > pt) shift = pt - start;
            if (shift != 0) for (int[] x : list) x[1] += shift;
            while (!list.isEmpty()) { int[] z = list.peekLast(); y = z[1] + z[2] + vs; if (z[0] + 1 >= rows || y >= bot) break; int h = row(z[0] + 1, n, have, now); list.addLast(new int[]{z[0] + 1, y, h}); }
            // Nicht mehr Sichtbares zurücklegen
            while (list.size() > 1 && list.peekFirst()[1] + list.peekFirst()[2] <= 0) drop(list.pollFirst()[0], n, now);
            while (list.size() > 1 && list.peekLast()[1] >= getHeight()) drop(list.pollLast()[0], n, now);
            for (Map.Entry<Integer, View> e : have.entrySet()) if (!now.containsKey(e.getKey())) drop(e.getValue());
            kids.clear();
            kids.addAll(now.values());
            first = list.isEmpty() ? 0 : list.peekFirst()[0] * cols;
            boolean f = isFocused();
            for (int[] x : list) for (int c = 0; c < cols && x[0] * cols + c < n; c++) {
                View v = now.get(x[0] * cols + c);
                int left = x0 + c * (colW + hs);
                v.setSelected(f && x[0] * cols + c == sel);
                v.layout(left, x[1], left + v.getMeasuredWidth(), x[1] + v.getMeasuredHeight());
            }
            invalidate();
            notifySel();
            if (scroll != null) scroll.onScroll(this, first, kids.size(), n);
        } finally { inLayout = false; }
    }
    private void drop(int row, int n, Map<Integer, View> now) { for (int c = 0; c < cols && row * cols + c < n; c++) { View v = now.remove(row * cols + c); if (v != null && kids.contains(v)) drop(v); } }
    /** Zeile bereitstellen; liefert ihre Höhe. */
    private int row(int r, int n, Map<Integer, View> have, Map<Integer, View> now) {
        int h = 0;
        for (int c = 0; c < cols && r * cols + c < n; c++) {
            int i = r * cols + c;
            View v = now.get(i);
            if (v == null) {
                v = have.remove(i);
                if (v == null) { v = obtain(i); attachKid(v, -1); }
                now.put(i, v);
            }
            size(v);
            h = Math.max(h, v.getMeasuredHeight());
        }
        return h;
    }

    /** Auswahl melden (nach dem Anordnen, wie auf Android). */
    private void notifySel() {
        if (told == sel) return;
        told = sel;
        removeCallbacks(tell);
        post(tell);
    }
    private final Runnable tell = () -> {
        if (onSel == null) return;
        if (sel < 0 || sel >= getCount()) onSel.onNothingSelected(this);
        else onSel.onItemSelected(this, getSelectedView(), sel, ad.getItemId(sel));
    };

    /** Nächster wählbarer Eintrag ab i in Richtung d; -1 = keiner. */
    private int next(int i, int d) {
        int n = getCount();
        if (ad == null || ad.areAllItemsEnabled()) return i >= 0 && i < n ? i : -1;
        for (; i >= 0 && i < n; i += d) if (ad.isEnabled(i)) return i;
        return -1;
    }

    /** Eintrag ganz sichtbar machen; d &gt; 0: am unteren Rand, d &lt; 0: am oberen. */
    private void ensure(int i, int d) {
        View v = getChildAt(i - first);
        int row = i / cols, bot = getHeight() - pb;
        if (v != null && v.getTop() >= pt && v.getBottom() <= bot) { invalidate(); }
        else if (v != null ? v.getTop() < pt : i < first) { anchor = row; anchorTop = pt; }
        else {
            if (v == null) { v = obtain(i); attachKid(v, -1); size(v); int h = v.getMeasuredHeight(); drop(v); anchor = row; anchorTop = Math.max(pt, bot - h); }
            else { anchor = row; anchorTop = Math.max(pt, bot - v.getHeight()); }
        }
        fill();
    }

    private boolean move(int i, int d) {
        i = next(i, d);
        if (i < 0 || i == sel) return false;
        sel = i;
        ensure(i, d);
        return true;
    }

    // ---------------------------------------------------------------- Tasten

    private boolean lng;
    private final Runnable longPress = () -> {
        if (!pressed || lclick == null || sel < 0) return;
        if (lclick.onItemLongClick(this, getSelectedView(), sel, ad.getItemId(sel))) lng = true;
    };
    @Override public void unpress() { removeCallbacks(longPress); super.unpress(); lng = false; }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (ad == null || !enabled) return false;
        if (changed || isLayoutRequested()) linux.App.layoutNow();
        int n = getCount();
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return sel - cols >= 0 && move(sel - cols, -1);
            case KeyEvent.KEYCODE_DPAD_DOWN: return sel / cols < (n - 1) / cols && move(Math.min(n - 1, sel + cols), 1);
            case KeyEvent.KEYCODE_DPAD_LEFT: return cols > 1 && sel % cols > 0 && move(sel - 1, -1);
            case KeyEvent.KEYCODE_DPAD_RIGHT: return cols > 1 && sel % cols < cols - 1 && sel + 1 < n && move(sel + 1, 1);
            case KeyEvent.KEYCODE_PAGE_UP: return move(Math.max(0, sel - Math.max(1, kids.size() - cols)), -1);
            case KeyEvent.KEYCODE_PAGE_DOWN: return move(Math.min(n - 1, sel + Math.max(1, kids.size() - cols)), 1);
            case KeyEvent.KEYCODE_MOVE_HOME: return move(0, 1);
            case KeyEvent.KEYCODE_MOVE_END: return move(n - 1, -1);
            default:
                if (!KeyEvent.confirm(k)) return false;
                if (e.getRepeatCount() == 0 && n > 0) { pressed = true; lng = false; removeCallbacks(longPress); postDelayed(longPress, 500); }
                return true;
        }
    }
    @Override public boolean onKeyUp(int k, KeyEvent e) {
        if (!KeyEvent.confirm(k)) return false;
        boolean p = pressed, l = lng;
        unpress();
        if (p && !l) performItemClick(getSelectedView(), sel, sel < 0 ? -1 : ad.getItemId(sel));
        return true;
    }
    public boolean performItemClick(View v, int i, long id) { if (click == null || i < 0 || i >= getCount() || !ad.isEnabled(i)) return false; click.onItemClick(this, v, i, id); return true; }

    @Override protected void onFocusChanged(boolean f, int dir, Rect prev) {
        if (f && sel < 0 && getCount() > 0) sel = 0;
        if (f && prev != null && !kids.isEmpty() && !changed) {
            // Von außen hereingekommen: nächstgelegenen Eintrag wählen
            int best = -1; long min = Long.MAX_VALUE;
            int[] me = new int[2];
            getLocationInWindow(me);
            int px = prev.centerX() - me[0], py = prev.centerY() - me[1];
            for (int i = 0; i < kids.size(); i++) {
                View v = kids.get(i);
                if (!ad.isEnabled(first + i) || v.getBottom() <= pt || v.getTop() >= getHeight() - pb) continue;
                if (cols > 1) { // nur Einträge am zugewandten Rand
                    int c = (first + i) % cols;
                    if (dir == FOCUS_RIGHT && c != 0 || dir == FOCUS_LEFT && c != cols - 1 && first + i != getCount() - 1) continue;
                }
                long dx = v.getLeft() + v.getWidth() / 2 - px, dy = v.getTop() + v.getHeight() / 2 - py, q = dx * dx + dy * dy;
                if (q < min) { min = q; best = i; }
            }
            if (best >= 0) { sel = first + best; ensure(sel, 0); }
        }
        for (int i = 0; i < kids.size(); i++) kids.get(i).setSelected(f && first + i == sel);
        super.onFocusChanged(f, dir, prev);
    }
    @Override public void getFocusedRect(Rect r) {
        View v = getSelectedView();
        if (v != null) r.set(v.getLeft(), v.getTop(), v.getRight(), v.getBottom()); else super.getFocusedRect(r);
    }

    @Override protected void dispatchDraw(Canvas c) {
        if (!onTop) drawSel(c);
        super.dispatchDraw(c);
        if (onTop) drawSel(c);
    }
    private void drawSel(Canvas c) {
        View v = getSelectedView();
        if (v == null) return;
        if (selector == null) selector = linux.App.listSelector(ctx);
        java.awt.Shape clip = c.g.getClip();
        c.clipRect(0, 0, getWidth(), getHeight());
        selector.setState(isFocused() ? getDrawableState() : new int[0]);
        selector.setBounds(v.getLeft(), v.getTop(), v.getRight(), v.getBottom());
        selector.draw(c);
        c.g.setClip(clip);
    }

    // ---------------------------------------------------------------- Maus

    @Override public boolean mouse(int x, int y, boolean l) {
        for (int i = 0; i < kids.size(); i++) {
            View v = kids.get(i);
            if (x < v.getLeft() || x >= v.getRight() || y < v.getTop() || y >= v.getBottom()) continue;
            requestFocus();
            sel = first + i;
            fill();
            if (l && lclick != null) lclick.onItemLongClick(this, v, sel, ad.getItemId(sel)); else performItemClick(v, sel, ad.getItemId(sel));
            return true;
        }
        return requestFocus();
    }
    @Override public boolean wheel(int x, int y, int d) {
        if (kids.isEmpty()) return false;
        anchor = first / cols; anchorTop = kids.get(0).getTop() - d * getHeight() / 6;
        fill();
        return true;
    }
}
