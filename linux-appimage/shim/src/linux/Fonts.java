package linux;

import java.awt.*;
import java.util.*;

/** Schriften mit Ersatz für fehlende Zeichen; Breiten wie auf Android (ohne Unterschneidung). */
public final class Fonts {
    private static final String[][] FILES = {{"Roboto-Regular"}, {"Roboto-Bold"}, {"Roboto-Light"}, {"DejaVuSansMono"}};
    private static final String[] MORE = {"NotoSans-Regular", "DejaVuSans", "NotoSansSymbols-Regular", "NotoSansSymbols2-Regular", "Symbola_hint"};
    private static final Font[] BASE = new Font[4], EXTRA = new Font[MORE.length];
    private static final Map<String, Fonts> CACHE = new HashMap<>();
    private static final java.awt.font.FontRenderContext FRC = new java.awt.font.FontRenderContext(null, true, true);
    static {
        for (int i = 0; i < 4; i++) BASE[i] = load(FILES[i][0]);
        for (int i = 0; i < MORE.length; i++) EXTRA[i] = load(MORE[i]);
    }
    private static Font load(String n) {
        String dir = System.getProperty("app.fonts", "fonts");
        try { return Font.createFont(Font.TRUETYPE_FONT, new java.io.File(dir, n + ".ttf")); }
        catch (Exception e) { System.err.println("Schrift " + n + ": " + e); return new Font(Font.SANS_SERIF, Font.PLAIN, 1); }
    }

    private final Font main;
    private final Font[] extra = new Font[EXTRA.length];
    private final float size;
    private final Map<Integer, Float> adv = new HashMap<>();
    private final float[] ascii = new float[256];

    private Fonts(float s, int kind) {
        size = s;
        main = BASE[kind].deriveFont(s);
        for (int i = 0; i < extra.length; i++) extra[i] = EXTRA[i].deriveFont(i == 1 ? s * 0.92f : s);
    }

    public static synchronized Fonts get(float size, int kind) { return CACHE.computeIfAbsent(kind + "/" + size, k -> new Fonts(size, kind)); }

    /** Maße von Roboto auf Android. */
    public float ascent() { return size * 0.9277f; }
    public float descent() { return size * 0.2441f; }
    public float top() { return size * 1.0562f; }
    public float bottom() { return size * 0.2710f; }
    public float size() { return size; }

    private static boolean hidden(int c) { return c < 32 || c == 0x200B || c == 0x200D || c == 0xFE0F || c == 0xFE0E || c == 0xAD || c == 0xFEFF || c >= 0x202A && c <= 0x202E || c == 0x200E || c == 0x200F; }

    private Font fontFor(int c) {
        if (c < 0x250 || main.canDisplay(c)) return main;
        for (Font f : extra) if (f.canDisplay(c)) return f;
        return main;
    }

    private float adv(int c) {
        if (c < 256 && ascii[c] != 0) return ascii[c];
        synchronized (adv) {
            Float f = adv.get(c);
            if (f == null) {
                f = c == '\t' ? 4 * adv(' ') : hidden(c) ? 0f : (float) fontFor(c).createGlyphVector(FRC, new String(Character.toChars(c == 0xA0 ? ' ' : c))).getGlyphMetrics(0).getAdvance();
                adv.put(c, f);
                if (c < 256) ascii[c] = f;
            }
            return f;
        }
    }

    public float width(CharSequence s) { return width(s, 0, s.length()); }

    public float width(CharSequence s, int a, int b) {
        float w = 0;
        for (int i = a; i < b; ) {
            int c = Character.codePointAt(s, i);
            w += adv(c);
            i += Character.charCount(c);
        }
        return w;
    }

    public void draw(Graphics2D g, CharSequence s, float x, float y) {
        int n = s.length(), i = 0;
        while (i < n) {
            int c = Character.codePointAt(s, i);
            if (hidden(c)) { x += adv(c); i += Character.charCount(c); continue; }
            Font f = fontFor(c);
            int j = i;
            float w = 0;
            while (j < n) {
                int d = Character.codePointAt(s, j);
                if (hidden(d) || fontFor(d) != f) break;
                w += adv(d);
                j += Character.charCount(d);
            }
            g.setFont(f);
            g.drawString(s.subSequence(i, j).toString().replace('\u00A0', ' '), x, y);
            x += w;
            i = j;
        }
    }

    public String ellipsize(String s, float w, android.text.TextUtils.TruncateAt at) {
        if (width(s) <= w) return s;
        float e = adv('…');
        if (e > w) return "";
        if (at == android.text.TextUtils.TruncateAt.START) {
            int i = s.length();
            float x = e;
            while (i > 0) { int c = s.codePointBefore(i); if (x + adv(c) > w) break; x += adv(c); i -= Character.charCount(c); }
            return "…" + s.substring(i);
        }
        int i = 0;
        float x = e;
        while (i < s.length()) { int c = s.codePointAt(i); if (x + adv(c) > w) break; x += adv(c); i += Character.charCount(c); }
        return s.substring(0, i) + "…";
    }
}
