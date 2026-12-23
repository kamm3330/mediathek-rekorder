package android.widget;

import android.content.Context;
import android.view.*;
public class LinearLayout extends ViewGroup {
    public static final int HORIZONTAL = 0, VERTICAL = 1;
    public static class LayoutParams extends ViewGroup.MarginLayoutParams {
        public float weight; public int gravity = -1;
        public LayoutParams(int w, int h) { super(w, h); }
        public LayoutParams(int w, int h, float g) { super(w, h); weight = g; }
    }
    private boolean vert;
    private int gravity = Gravity.TOP | Gravity.LEFT, total;
    public LinearLayout(Context c) { super(c); }
    public void setOrientation(int o) { vert = o == VERTICAL; requestLayout(); }
    public int getOrientation() { return vert ? VERTICAL : HORIZONTAL; }
    public void setGravity(int g) { if ((g & 7) == 0) g |= Gravity.LEFT; if ((g & 112) == 0) g |= Gravity.TOP; gravity = g; requestLayout(); }
    public void setBaselineAligned(boolean b) { }
    public void setWeightSum(float f) { }
    @Override protected ViewGroup.LayoutParams convert(ViewGroup.LayoutParams p) {
        if (p instanceof LayoutParams) return p;
        LayoutParams n = p == null ? new LayoutParams(vert ? -1 : -2, -2) : new LayoutParams(p.width, p.height);
        if (p instanceof ViewGroup.MarginLayoutParams) { ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) p; n.setMargins(m.leftMargin, m.topMargin, m.rightMargin, m.bottomMargin); }
        return n;
    }
    private static LayoutParams p(View v) { return (LayoutParams) v.getLayoutParams(); }
    private int mainM(LayoutParams p) { return vert ? p.topMargin + p.bottomMargin : p.leftMargin + p.rightMargin; }
    private int crossM(LayoutParams p) { return vert ? p.leftMargin + p.rightMargin : p.topMargin + p.bottomMargin; }
    private void meas(View v, int mainSpec, int crossSpec) { if (vert) v.measure(crossSpec, mainSpec); else v.measure(mainSpec, crossSpec); }
    private int main(View v) { return vert ? v.getMeasuredHeight() : v.getMeasuredWidth(); }
    private int cross(View v) { return vert ? v.getMeasuredWidth() : v.getMeasuredHeight(); }

    @Override protected void onMeasure(int ws, int hs) {
        int ms = vert ? hs : ws, cs = vert ? ws : hs, padM = vert ? pt + pb : pl + pr, padC = vert ? pl + pr : pt + pb;
        boolean exact = MeasureSpec.getMode(ms) == MeasureSpec.EXACTLY, crossExact = MeasureSpec.getMode(cs) == MeasureSpec.EXACTLY;
        int len = 0, max = 0;
        float weights = 0;
        boolean match = false;
        for (View v : kids) {
            if (v.getVisibility() == GONE) continue;
            LayoutParams p = p(v);
            int dim = vert ? p.height : p.width, cd = vert ? p.width : p.height;
            weights += p.weight;
            if (cd == -1 && !crossExact) match = true;
            int crossSpec = childSpec(cs, padC + crossM(p), cd);
            if (dim == 0 && p.weight > 0 && exact) { len += mainM(p); continue; }
            meas(v, childSpec(ms, padM + mainM(p) + (weights == 0 ? len : 0), dim == 0 && p.weight > 0 ? -2 : dim), crossSpec);
            len += main(v) + mainM(p);
            max = Math.max(max, cross(v) + crossM(p));
        }
        int size = resolveSize(Math.max(len + padM, vert ? minH : minW), ms), left = size - len - padM;
        if (weights > 0 && (exact || left != 0 && MeasureSpec.getMode(ms) != MeasureSpec.UNSPECIFIED)) {
            max = 0; len = 0;
            float w = weights;
            for (View v : kids) {
                if (v.getVisibility() == GONE) continue;
                LayoutParams p = p(v);
                if (p.weight > 0) {
                    int share = (int) (p.weight * left / w);
                    w -= p.weight;
                    left -= share;
                    int dim = vert ? p.height : p.width, s = Math.max(0, dim == 0 && exact ? share : main(v) + share);
                    meas(v, MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), childSpec(cs, padC + crossM(p), vert ? p.width : p.height));
                }
                len += main(v) + mainM(p);
                max = Math.max(max, cross(v) + crossM(p));
            }
        }
        total = len;
        int c = resolveSize(Math.max(max + padC, vert ? minW : minH), cs);
        if (match) for (View v : kids) {
            if (v.getVisibility() == GONE) continue;
            LayoutParams p = p(v);
            if ((vert ? p.width : p.height) == -1) meas(v, MeasureSpec.makeMeasureSpec(main(v), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, c - padC - crossM(p)), MeasureSpec.EXACTLY));
        }
        if (vert) setMeasuredDimension(c, size); else setMeasuredDimension(size, c);
    }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        int W = r - l, H = b - t;
        int g = vert ? Gravity.v(gravity) : Gravity.h(gravity), room = (vert ? H - pt - pb : W - pl - pr) - total;
        int pos = (vert ? pt : pl) + (g == 1 ? room / 2 : g == 2 ? room : 0);
        for (View v : kids) {
            if (v.getVisibility() == GONE) continue;
            LayoutParams p = p(v);
            int w = v.getMeasuredWidth(), h = v.getMeasuredHeight(), own = p.gravity == -1 ? gravity : p.gravity;
            if (vert) {
                pos += p.topMargin;
                int a = Gravity.h(own), x = a == 1 ? pl + (W - pl - pr - w) / 2 + p.leftMargin - p.rightMargin : a == 2 ? W - pr - w - p.rightMargin : pl + p.leftMargin;
                v.layout(x, pos, x + w, pos + h);
                pos += h + p.bottomMargin;
            } else {
                pos += p.leftMargin;
                int a = Gravity.v(own), y = a == 1 ? pt + (H - pt - pb - h) / 2 + p.topMargin - p.bottomMargin : a == 2 ? H - pb - h - p.bottomMargin : pt + p.topMargin;
                v.layout(pos, y, pos + w, y + h);
                pos += w + p.rightMargin;
            }
        }
    }
}
