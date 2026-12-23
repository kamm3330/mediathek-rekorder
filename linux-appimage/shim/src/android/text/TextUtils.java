package android.text;

public class TextUtils {
    public enum TruncateAt { START, MIDDLE, END, MARQUEE }
    public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
    public static boolean equals(CharSequence a, CharSequence b) { return a == b || a != null && b != null && a.toString().equals(b.toString()); }
    public static String join(CharSequence d, Iterable<?> l) { StringBuilder s = new StringBuilder(); for (Object o : l) { if (s.length() > 0) s.append(d); s.append(o); } return s.toString(); }
    public static CharSequence ellipsize(CharSequence s, TextPaint p, float w, TruncateAt at) {
        return p.font().ellipsize(s.toString(), w, at);
    }
}
