package android.graphics;

import linux.Fonts;
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1, FILTER_BITMAP_FLAG = 2, DITHER_FLAG = 4;
    public enum Align { LEFT, CENTER, RIGHT }
    public enum Style { FILL, STROKE, FILL_AND_STROKE }
    public enum Join { MITER, ROUND, BEVEL }
    public enum Cap { BUTT, ROUND, SQUARE }
    private int color = 0xFF000000;
    private float size = 12;
    private boolean bold;
    private Typeface face = Typeface.DEFAULT;
    public Style style = Style.FILL;
    public Align align = Align.LEFT;
    public Shader shader;
    private float width;
    private Join join = Join.MITER;
    private Cap cap = Cap.BUTT;
    private PathEffect effect;
    private Fonts font;
    public Paint() { }
    public Paint(int f) { }
    public Fonts font() { if (font == null) font = Fonts.get(size, bold ? 1 : face.kind); return font; }
    public float getTextSize() { return size; }
    public void setTextSize(float s) { size = s; font = null; }
    public void setTypeface0(Typeface t) { face = t == null ? Typeface.DEFAULT : t; font = null; }
    public Typeface setTypeface(Typeface t) { setTypeface0(t); return t; }
    public void setFakeBoldText(boolean b) { bold = b; font = null; }
    public void setColor(int c) { color = c; }
    public int getColor() { return color; }
    public void setAlpha(int a) { color = color & 0xFFFFFF | a << 24; }
    public void setAntiAlias(boolean b) { }
    public void setStyle(Style s) { style = s; }
    public void setStrokeWidth(float w) { width = w; }
    public void setStrokeJoin(Join j) { join = j; }
    public void setStrokeCap(Cap c) { cap = c; }
    public PathEffect setPathEffect(PathEffect e) { effect = e; return e; }
    public Shader setShader(Shader s) { shader = s; return s; }
    public void setTextAlign(Align a) { align = a; }
    public float measureText(String s) { return font().width(s); }
    public float ascent() { return -font().ascent(); }
    public float descent() { return font().descent(); }
    public int breakText(String s, boolean fwd, float max, float[] w) {
        float x = 0; int n = 0;
        for (; n < s.length(); n++) { float a = font().width(s.substring(n, n + 1)); if (x + a > max) break; x += a; }
        if (w != null && w.length > 0) w[0] = x;
        return n;
    }
    public void getTextBounds(String s, int a, int b, Rect r) { r.set(0, Math.round(-font().ascent() * 0.77f), Math.round(font().width(s.substring(a, b))), 0); }
    public java.awt.Stroke stroke() {
        int j = join == Join.ROUND ? java.awt.BasicStroke.JOIN_ROUND : join == Join.BEVEL ? java.awt.BasicStroke.JOIN_BEVEL : java.awt.BasicStroke.JOIN_MITER;
        int c = cap == Cap.ROUND ? java.awt.BasicStroke.CAP_ROUND : cap == Cap.SQUARE ? java.awt.BasicStroke.CAP_SQUARE : java.awt.BasicStroke.CAP_BUTT;
        float w = Math.max(1, width);
        return effect instanceof DashPathEffect ? new java.awt.BasicStroke(w, c, j, 10, ((DashPathEffect) effect).on, ((DashPathEffect) effect).phase) : new java.awt.BasicStroke(w, c, j, 10);
    }
}
