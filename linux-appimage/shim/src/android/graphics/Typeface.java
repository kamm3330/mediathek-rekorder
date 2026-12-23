package android.graphics;

public class Typeface {
    public static final int NORMAL = 0, BOLD = 1, ITALIC = 2;
    public static final Typeface DEFAULT = new Typeface(0), DEFAULT_BOLD = new Typeface(1), SANS_SERIF = DEFAULT, MONOSPACE = new Typeface(3), SERIF = DEFAULT;
    /** 0 normal, 1 fett, 2 leicht, 3 feste Breite. */
    public final int kind;
    private Typeface(int k) { kind = k; }
    public static Typeface create(String f, int style) { return style == BOLD ? DEFAULT_BOLD : f != null && f.contains("light") ? new Typeface(2) : "monospace".equals(f) ? MONOSPACE : DEFAULT; }
    public static Typeface create(Typeface f, int style) { return style == BOLD ? DEFAULT_BOLD : f == null ? DEFAULT : f; }
    public static Typeface defaultFromStyle(int s) { return s == BOLD ? DEFAULT_BOLD : DEFAULT; }
}
