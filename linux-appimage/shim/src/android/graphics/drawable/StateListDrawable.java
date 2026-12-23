package android.graphics.drawable;

import java.util.*;
public class StateListDrawable extends Drawable {
    private final List<int[]> sets = new ArrayList<>();
    private final List<Drawable> ds = new ArrayList<>();
    public void addState(int[] s, Drawable d) { sets.add(s); ds.add(d); }
    @Override public boolean isStateful() { return true; }
    public static boolean match(int[] want, int[] have) {
        for (int w : want) {
            boolean neg = w < 0, f = false;
            for (int h : have) if (h == Math.abs(w)) { f = true; break; }
            if (f == neg) return false;
        }
        return true;
    }
    private Drawable cur() { for (int i = 0; i < sets.size(); i++) if (match(sets.get(i), state)) return ds.get(i); return null; }
    @Override public int getIntrinsicWidth() { Drawable d = cur(); return d == null ? -1 : d.getIntrinsicWidth(); }
    @Override public int getIntrinsicHeight() { Drawable d = cur(); return d == null ? -1 : d.getIntrinsicHeight(); }
    @Override public void draw(android.graphics.Canvas c) { Drawable d = cur(); if (d != null) { d.setBounds(b.left, b.top, b.right, b.bottom); d.draw(c); } }
}
