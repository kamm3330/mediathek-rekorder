package android.text;

import java.util.ArrayList;
import java.util.List;
public class SpannableStringBuilder implements Spannable, Editable {
    private final StringBuilder b = new StringBuilder();
    private final List<Object[]> spans = new ArrayList<>();
    public SpannableStringBuilder() { }
    public SpannableStringBuilder(CharSequence s) { append(s); }
    @Override public SpannableStringBuilder append(CharSequence s) {
        int o = b.length();
        b.append(s);
        if (s instanceof SpannableStringBuilder) for (Object[] x : ((SpannableStringBuilder) s).spans) spans.add(new Object[]{x[0], (Integer) x[1] + o, (Integer) x[2] + o});
        return this;
    }
    public SpannableStringBuilder append(char c) { b.append(c); return this; }
    public SpannableStringBuilder append(CharSequence s, Object what, int fl) { int o = b.length(); append(s); setSpan(what, o, b.length(), fl); return this; }
    @Override public void setSpan(Object o, int s, int e, int f) { spans.add(new Object[]{o, s, e}); }
    @Override public int colorAt(int i, int def) {
        for (Object[] x : spans) if (i >= (Integer) x[1] && i < (Integer) x[2] && x[0] instanceof android.text.style.ForegroundColorSpan) def = ((android.text.style.ForegroundColorSpan) x[0]).color;
        return def;
    }
    public boolean colored() { return !spans.isEmpty(); }
    @Override public int length() { return b.length(); }
    @Override public char charAt(int i) { return b.charAt(i); }
    @Override public CharSequence subSequence(int s, int e) { return b.subSequence(s, e); }
    @Override public String toString() { return b.toString(); }
    @Override public void clear() { b.setLength(0); spans.clear(); }
    @Override public SpannableStringBuilder replace(int st, int en, CharSequence s) { b.replace(st, en, s.toString()); return this; }
}
