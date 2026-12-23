package linux;

import android.graphics.Canvas;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.List;

/** Umbrochener Text (wie Androids StaticLayout). */
public final class TextBlock {
    public static final class Line { public int start, end; public float width; public String shown; }
    public final List<Line> lines = new ArrayList<>();
    public final CharSequence text;
    private final Fonts f;
    private final float step;
    public final boolean pad;
    public boolean cut;

    public TextBlock(CharSequence s, Fonts f, float w, int max, TextUtils.TruncateAt at, boolean pad, float mul, float add) {
        text = s;
        this.f = f;
        this.pad = pad;
        step = (f.ascent() + f.descent()) * mul + add;
        int n = s.length(), i = 0;
        do {
            Line l = new Line();
            l.start = i;
            float x = 0;
            int space = -1, j = i, next = -1;
            float spaceW = 0;
            while (j < n) {
                int c = Character.codePointAt(s, j), len = Character.charCount(c);
                if (c == '\n') { next = j + 1; break; }
                float a = f.width(s, j, j + len);
                if (x + a > w + 0.01f && j > i && c != ' ') {
                    if (space > i) { j = space; x = spaceW; }
                    next = j;
                    break;
                }
                x += a;
                j += len;
                if (c == ' ' || c == '-' || c == '/' || c == '–' || c >= 0x3000 && c < 0xA000) { space = j; spaceW = x; }
            }
            l.end = j;
            int e = j;
            while (e > i && s.charAt(e - 1) == ' ') e--;
            l.width = e < j ? f.width(s, i, e) : x;
            lines.add(l);
            if (lines.size() == max && next >= 0 && next <= n) {
                cut = next < n;
                if (at == TextUtils.TruncateAt.END && next < n) {
                    int eol = l.start;
                    while (eol < n && s.charAt(eol) != '\n') eol++;
                    String rest = s.subSequence(l.start, eol).toString();
                    l.shown = eol > l.end ? f.ellipsize(rest, w, at) : f.ellipsize(rest + "……", Math.min(w, f.width(rest) + f.width("…") * 1.5f), at);
                    l.width = f.width(l.shown);
                }
                break;
            }
            if (next < 0) break;
            i = next;
        } while (true);
    }

    public float height() { return lines.size() * step + (pad ? f.top() - f.ascent() + f.bottom() - f.descent() : 0); }

    public float maxWidth() { float w = 0; for (Line l : lines) w = Math.max(w, l.width); return w; }

    public float step() { return step; }

    public float top(int line) { return line * step + (pad ? f.top() - f.ascent() : 0); }

    public int lineOf(int pos) { for (int i = lines.size() - 1; i > 0; i--) if (pos >= lines.get(i).start) return i; return 0; }

    /** align: 0 links, 1 Mitte, 2 rechts. */
    public void draw(Canvas c, float x, float y, float w, int align, int color, Object unused) { draw(c, x, y, w, align, color, null, null); }

    /** shadow (Radius, x, y): nur den Schatten in color zeichnen. */
    public void draw(Canvas c, float x, float y, float w, int align, int color, Object unused, float[] shadow) {
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            float ly = y + top(i);
            if (c.outside(x - 50, ly - step, x + w + 50, ly + 2 * step)) continue;
            float lx = align == 0 ? x : align == 1 ? x + (w - l.width) / 2 : x + w - l.width, base = ly + f.ascent();
            CharSequence s = l.shown != null ? l.shown : text.subSequence(l.start, l.end);
            if (shadow != null) {
                c.g.setPaint(new java.awt.Color(color, true));
                float r = Math.max(1, shadow[0] / 3);
                for (int k = 0; k < 8; k++) f.draw(c.g, s, lx + shadow[1] + (float) Math.cos(k * Math.PI / 4) * r, base + shadow[2] + (float) Math.sin(k * Math.PI / 4) * r);
                continue;
            }
            if (text instanceof android.text.SpannableStringBuilder && ((android.text.SpannableStringBuilder) text).colored()) {
                android.text.Spanned sp = (android.text.Spanned) text;
                int a = 0;
                while (a < s.length()) {
                    int col = sp.colorAt(l.start + a, color), b = a + 1;
                    while (b < s.length() && sp.colorAt(l.start + b, color) == col) b++;
                    c.g.setPaint(new java.awt.Color(col, true));
                    f.draw(c.g, s.subSequence(a, b), lx, base);
                    lx += f.width(s, a, b);
                    a = b;
                }
            } else {
                c.g.setPaint(new java.awt.Color(color, true));
                f.draw(c.g, s, lx, base);
            }
        }
    }
}
