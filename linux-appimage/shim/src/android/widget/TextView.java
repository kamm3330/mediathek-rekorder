package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import linux.*;
public class TextView extends View {
    public enum BufferType { NORMAL, SPANNABLE, EDITABLE }
    public interface OnEditorActionListener { boolean onEditorAction(TextView v, int action, KeyEvent e); }
    protected CharSequence text = "";
    protected float size;
    protected Typeface face = Typeface.DEFAULT;
    protected ColorStateList color = ColorStateList.valueOf(0xFFFFFFFF);
    protected int gravity = Gravity.TOP | Gravity.LEFT, maxLines = Integer.MAX_VALUE, maxWidth = Integer.MAX_VALUE, minTextW, minTextH, minLines, lines;
    protected boolean single, incPad = true, caps;
    protected TextUtils.TruncateAt ell;
    protected float add, mul = 1;
    private float[] shadow;
    private TextBlock block; private float blockW = -1;
    public TextView(Context c) { super(c); size = 14 * c.getResources().getDisplayMetrics().scaledDensity; }
    public void setText(CharSequence s) {
        if (s == null) s = "";
        if (caps) s = s.toString().toUpperCase();
        boolean same = s.getClass() == String.class && text.getClass() == String.class && s.equals(text);
        if (same) return;
        text = s instanceof SpannableStringBuilder ? new SpannableStringBuilder(s) : s.toString();
        dirtyText();
    }
    public void setText(CharSequence s, BufferType t) { setText(s); }
    public void setText(int id) { setText(getResources().getString(id)); }
    protected void dirtyText() { block = null; requestLayout(); invalidate(); }
    public void append(CharSequence s) { SpannableStringBuilder b = new SpannableStringBuilder(text); b.append(s); setText(b); }
    public CharSequence getText() { return text; }
    public int length() { return text.length(); }
    public void setTextSize(float sp) { setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); }
    public void setTextSize(int unit, float v) { float s = TypedValue.applyDimension(unit, v, getResources().getDisplayMetrics()); if (s != size) { size = s; dirtyText(); } }
    public float getTextSize() { return size; }
    public void setTextColor(int c) { color = ColorStateList.valueOf(c); invalidate(); }
    public void setTextColor(ColorStateList c) { color = c; invalidate(); }
    public int getCurrentTextColor() { return color.getColorForState(getDrawableState(), 0xFFFFFFFF); }
    public void setTypeface(Typeface t) { face = t == null ? Typeface.DEFAULT : t; dirtyText(); }
    public void setTypeface(Typeface t, int style) { setTypeface(Typeface.create(t, style)); }
    public void setGravity(int g) { if ((g & 7) == 0) g |= Gravity.LEFT; if ((g & 112) == 0) g |= Gravity.TOP; gravity = g; invalidate(); }
    public void setSingleLine(boolean b) { single = b; maxLines = b ? 1 : Integer.MAX_VALUE; dirtyText(); }
    public void setSingleLine() { setSingleLine(true); }
    public void setMaxLines(int n) { maxLines = n; dirtyText(); }
    public void setMinLines(int n) { minLines = n; dirtyText(); }
    public void setLines(int n) { maxLines = minLines = n; dirtyText(); }
    public void setEllipsize(TextUtils.TruncateAt t) { ell = t; dirtyText(); }
    public void setMaxWidth(int w) { maxWidth = w; requestLayout(); }
    public void setMinWidth(int w) { minTextW = w; requestLayout(); }
    public void setMinHeight(int h) { minTextH = h; requestLayout(); }
    public void setIncludeFontPadding(boolean b) { incPad = b; dirtyText(); }
    public void setLineSpacing(float a, float m) { add = a; mul = m; dirtyText(); }
    public void setShadowLayer(float r, float x, float y, int c) { shadow = r <= 0 ? null : new float[]{r, x, y, 0}; shadowColor = c; invalidate(); }
    private int shadowColor;
    public void setAllCaps(boolean b) { caps = b; }
    public void setTextIsSelectable(boolean b) { if (b) focusable = true; }
    public void setLinkTextColor(int c) { }
    public void setAutoLinkMask(int m) { }
    public void setHyphenationFrequency(int f) { }
    public void setBreakStrategy(int f) { }
    public void setCompoundDrawablePadding(int p) { }
    public Fonts font() { return Fonts.get(size, face.kind); }
    public int getLineHeight() { return Math.round((font().ascent() + font().descent()) * mul + add); }
    public int getLineCount() { return block == null ? 0 : block.lines.size(); }
    protected CharSequence shownText() { return text; }
    protected TextBlock block(float w) {
        w = Math.max(0, w);
        if (block != null && blockW == w) return block;
        CharSequence s = shownText();
        blockW = w;
        if (single) {
            String x = s.toString().replace('\n', ' ');
            boolean colored = s instanceof SpannableStringBuilder && ((SpannableStringBuilder) s).colored();
            if (ell != null && font().width(x) > w + 0.5f) { s = font().ellipsize(x, w, ell); colored = false; }
            else if (!colored) s = x;
            return block = new TextBlock(s, font(), Float.MAX_VALUE / 4, 1, null, incPad, mul, add);
        }
        return block = new TextBlock(s, font(), w, maxLines, ell, incPad, mul, add);
    }
    @Override protected void onMeasure(int ws, int hs) {
        int wm = MeasureSpec.getMode(ws), w = MeasureSpec.getSize(ws), min = Math.max(minTextW, minW), max = maxWidth;
        if (wm != MeasureSpec.EXACTLY) {
            int want = 0;
            Fonts f = font();
            if (single) want = (int) Math.ceil(f.width(shownText().toString().replace('\n', ' ')));
            else for (String l : shownText().toString().split("\n", -1)) want = Math.max(want, (int) Math.ceil(f.width(l)));
            want = Math.max(Math.min(want + extraW() + pl + pr, max), min);
            w = wm == MeasureSpec.AT_MOST ? Math.min(w, want) : want;
        }
        TextBlock b = block(w - pl - pr);
        float th = b.height();
        if (b.lines.size() < minLines) th += (minLines - b.lines.size()) * b.step();
        int h = Math.max(Math.round(th) + pt + pb, Math.max(minTextH, minH));
        setMeasuredDimension(w, resolveSize(h, hs));
    }
    protected int extraW() { return 0; }
    protected float textTop(TextBlock b) {
        int g = Gravity.v(gravity), room = getHeight() - pt - pb;
        return pt + (g == 1 ? (room - b.height()) / 2 : g == 2 ? room - b.height() : 0);
    }
    @Override protected void onDraw(Canvas c) {
        if (text.length() == 0) return;
        TextBlock b = block(getWidth() - pl - pr);
        float over = b.height() - (getHeight() - pt - pb);
        java.awt.Shape clip = c.g.getClip();
        if (over > 2 || single) c.clipRect(0, 0, getWidth(), getHeight());
        // Schatten: Farbe getrennt, weil float die 32 Bit nicht genau halten kann
        if (shadow != null) b.draw(c, pl, textTop(b), getWidth() - pl - pr, Gravity.h(gravity), shadowColor, null, shadow);
        b.draw(c, pl, textTop(b), getWidth() - pl - pr, Gravity.h(gravity), getCurrentTextColor(), null);
        c.g.setClip(clip);
    }
    public void bringToFront() { if (getParent() != null) ((ViewGroup) getParent()).bringChildToFront(this); }
}
