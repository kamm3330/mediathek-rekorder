package android.widget;

public class GridView extends AbsListView {
    public static final int AUTO_FIT = -1, NO_STRETCH = 0, STRETCH_SPACING = 1, STRETCH_COLUMN_WIDTH = 2, STRETCH_SPACING_UNIFORM = 3;
    private int want = AUTO_FIT, cw, h0, mode = STRETCH_COLUMN_WIDTH;
    public GridView(android.content.Context c) { super(c); }
    public void setNumColumns(int n) { want = n; requestLayout(); }
    public int getNumColumns() { return cols; }
    public void setColumnWidth(int w) { cw = w; requestLayout(); }
    public void setHorizontalSpacing(int s) { h0 = s; requestLayout(); }
    public void setVerticalSpacing(int s) { vs = s; requestLayout(); }
    public void setStretchMode(int m) { mode = m; requestLayout(); }
    @Override protected void columns(int w) {
        int old = cols;
        cols = Math.max(1, want == AUTO_FIT ? cw > 0 ? (w + h0) / (cw + h0) : 2 : want);
        int left = w - cols * cw - (cols - 1) * h0;
        colW = cw; hs = h0; x0 = pl;
        if (mode == STRETCH_COLUMN_WIDTH) colW += left / cols;
        else if (mode == STRETCH_SPACING && cols > 1) hs += left / (cols - 1);
        else if (mode == STRETCH_SPACING_UNIFORM) { hs += left / (cols + 1); x0 = pl + left / (cols + 1); }
        if (old != cols) first = first / cols * cols;
    }
}
