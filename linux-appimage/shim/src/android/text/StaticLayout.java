package android.text;

import linux.TextBlock;
public class StaticLayout extends Layout {
    private final TextBlock t;
    private final TextPaint p;
    private final Alignment a;
    private final int w;
    private StaticLayout(Builder b) {
        p = b.p; a = b.a; w = b.w;
        t = new TextBlock(b.s, p.font(), w, b.max, b.max < Integer.MAX_VALUE ? TextUtils.TruncateAt.END : null, false, b.mul, b.add);
    }
    public int getHeight() { return Math.round(t.height()); }
    public int getLineCount() { return t.lines.size(); }
    public void draw(android.graphics.Canvas c) {
        t.draw(c, 0, 0, w, a == Alignment.ALIGN_CENTER ? 1 : a == Alignment.ALIGN_OPPOSITE ? 2 : 0, p.getColor(), null);
    }
    public static class Builder {
        private CharSequence s; private TextPaint p; private int w, max = Integer.MAX_VALUE; private Alignment a = Alignment.ALIGN_NORMAL; private float add, mul = 1;
        public static Builder obtain(CharSequence s, int st, int en, TextPaint p, int w) {
            Builder b = new Builder(); b.s = st == 0 && en == s.length() ? s : s.subSequence(st, en); b.p = p; b.w = w; return b;
        }
        public Builder setAlignment(Alignment x) { a = x; return this; }
        public Builder setMaxLines(int n) { max = n; return this; }
        public Builder setEllipsize(TextUtils.TruncateAt t) { return this; }
        public Builder setIncludePad(boolean b) { return this; }
        public Builder setLineSpacing(float ad, float mu) { add = ad; mul = mu; return this; }
        public StaticLayout build() { return new StaticLayout(this); }
    }
}
