package android.view;

public class Gravity {
    public static final int NO_GRAVITY = 0, CENTER_HORIZONTAL = 1, LEFT = 3, RIGHT = 5, FILL_HORIZONTAL = 7, CENTER_VERTICAL = 16, CENTER = 17, TOP = 48, BOTTOM = 80,
            FILL_VERTICAL = 112, FILL = 119, START = 0x800003, END = 0x800005, HORIZONTAL_GRAVITY_MASK = 7, VERTICAL_GRAVITY_MASK = 112;
    /** 0 Anfang, 1 Mitte, 2 Ende. */
    public static int h(int g) { int x = g & 7; return x == 5 ? 2 : x == 1 ? 1 : 0; }
    public static int v(int g) { int x = g & 112; return x == 80 ? 2 : x == 16 ? 1 : 0; }
}
