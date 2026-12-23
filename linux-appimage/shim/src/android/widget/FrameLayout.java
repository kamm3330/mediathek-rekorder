package android.widget;

import android.content.Context;
import android.view.*;
public class FrameLayout extends ViewGroup {
    public static class LayoutParams extends ViewGroup.MarginLayoutParams {
        public int gravity = -1;
        public LayoutParams(int w, int h) { super(w, h); }
        public LayoutParams(int w, int h, int g) { super(w, h); gravity = g; }
        public LayoutParams(ViewGroup.LayoutParams o) { super(o.width, o.height); if (o instanceof LayoutParams) gravity = ((LayoutParams) o).gravity; if (o instanceof ViewGroup.MarginLayoutParams) { ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) o; setMargins(m.leftMargin, m.topMargin, m.rightMargin, m.bottomMargin); } }
    }
    public FrameLayout(Context c) { super(c); }
    @Override protected ViewGroup.LayoutParams convert(ViewGroup.LayoutParams p) { return p == null ? new LayoutParams(-1, -1) : p instanceof LayoutParams ? p : new LayoutParams(p); }
    protected int childHeightSpec(int hs, int used, int h) { return childSpec(hs, used, h); }
    protected int childWidthSpec(int ws, int used, int w) { return childSpec(ws, used, w); }
    @Override protected void onMeasure(int ws, int hs) {
        int w = 0, h = 0;
        boolean exact = MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY && MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY;
        java.util.List<View> match = new java.util.ArrayList<>();
        for (View v : kids) {
            if (v.getVisibility() == GONE) continue;
            LayoutParams p = (LayoutParams) v.getLayoutParams();
            v.measure(childWidthSpec(ws, pl + pr + p.leftMargin + p.rightMargin, p.width), childHeightSpec(hs, pt + pb + p.topMargin + p.bottomMargin, p.height));
            w = Math.max(w, v.getMeasuredWidth() + p.leftMargin + p.rightMargin);
            h = Math.max(h, v.getMeasuredHeight() + p.topMargin + p.bottomMargin);
            if (!exact && (p.width == -1 || p.height == -1)) match.add(v);
        }
        w = Math.max(w + pl + pr, minW); h = Math.max(h + pt + pb, minH);
        setMeasuredDimension(resolveSize(w, ws), resolveSize(h, hs));
        if (this instanceof ScrollView || this instanceof HorizontalScrollView) return;
        for (View v : match) {
            LayoutParams p = (LayoutParams) v.getLayoutParams();
            int cw = p.width == -1 ? MeasureSpec.makeMeasureSpec(Math.max(0, getMeasuredWidth() - pl - pr - p.leftMargin - p.rightMargin), MeasureSpec.EXACTLY) : childSpec(ws, pl + pr + p.leftMargin + p.rightMargin, p.width);
            int ch = p.height == -1 ? MeasureSpec.makeMeasureSpec(Math.max(0, getMeasuredHeight() - pt - pb - p.topMargin - p.bottomMargin), MeasureSpec.EXACTLY) : childSpec(hs, pt + pb + p.topMargin + p.bottomMargin, p.height);
            v.measure(cw, ch);
        }
    }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        int W = r - l, H = b - t;
        for (View v : kids) {
            if (v.getVisibility() == GONE) continue;
            LayoutParams p = (LayoutParams) v.getLayoutParams();
            int g = p.gravity == -1 ? 0 : p.gravity, w = v.getMeasuredWidth(), h = v.getMeasuredHeight(), x, y;
            switch (Gravity.h(g)) {
                case 1: x = pl + (W - pl - pr - w) / 2 + p.leftMargin - p.rightMargin; break;
                case 2: x = W - pr - w - p.rightMargin; break;
                default: x = pl + p.leftMargin;
            }
            switch (Gravity.v(g)) {
                case 1: y = pt + (H - pt - pb - h) / 2 + p.topMargin - p.bottomMargin; break;
                case 2: y = H - pb - h - p.bottomMargin; break;
                default: y = pt + p.topMargin;
            }
            v.layout(x, y, x + w, y + h);
        }
    }
}
