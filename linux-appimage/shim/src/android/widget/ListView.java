package android.widget;

import android.graphics.drawable.Drawable;
public class ListView extends AbsListView {
    public static final int CHOICE_MODE_SINGLE = 1;
    private Drawable div;
    public ListView(android.content.Context c) { super(c); }
    @Override protected void columns(int w) { cols = 1; colW = Math.max(0, w); hs = 0; x0 = pl; }
    public void setDivider(Drawable d) { div = d; if (d == null) vs = 0; }
    public void setDividerHeight(int h) { vs = h; requestLayout(); }
    public void setItemsCanFocus(boolean b) { }
    public void addHeaderView(android.view.View v) { throw new UnsupportedOperationException(); }
}
