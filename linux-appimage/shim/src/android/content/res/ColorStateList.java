package android.content.res;

public class ColorStateList {
    private final int[][] s; private final int[] c;
    public ColorStateList(int[][] s, int[] c) { this.s = s; this.c = c; }
    public static ColorStateList valueOf(int c) { return new ColorStateList(new int[][]{{}}, new int[]{c}); }
    public int getColorForState(int[] st, int def) { for (int i = 0; i < s.length; i++) if (android.graphics.drawable.StateListDrawable.match(s[i], st)) return c[i]; return def; }
    public int getDefaultColor() { return getColorForState(new int[]{android.R.attr.state_enabled}, 0xFF000000); }
}
