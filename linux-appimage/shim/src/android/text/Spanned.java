package android.text;

public interface Spanned extends CharSequence {
    int SPAN_EXCLUSIVE_EXCLUSIVE = 33, SPAN_INCLUSIVE_EXCLUSIVE = 17, SPAN_EXCLUSIVE_INCLUSIVE = 34, SPAN_INCLUSIVE_INCLUSIVE = 18;
    /** Farbe an der Stelle oder def. */
    int colorAt(int i, int def);
}
