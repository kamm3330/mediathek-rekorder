package android.view;

public class KeyEvent {
    public static final int KEYCODE_NUMPAD_1 = 145, KEYCODE_NUMPAD_2 = 146, KEYCODE_NUMPAD_3 = 147, KEYCODE_NUMPAD_4 = 148, KEYCODE_NUMPAD_5 = 149, KEYCODE_NUMPAD_6 = 150, KEYCODE_NUMPAD_7 = 151, KEYCODE_NUMPAD_8 = 152;
    public static final int ACTION_DOWN = 0, ACTION_UP = 1;
    public static final int META_SHIFT_ON = 1, META_SHIFT_LEFT_ON = 64, META_ALT_ON = 2, META_CTRL_ON = 4096;
    public static final int KEYCODE_UNKNOWN = 0, KEYCODE_HOME = 3, KEYCODE_BACK = 4, KEYCODE_0 = 7, KEYCODE_1 = 8, KEYCODE_2 = 9, KEYCODE_3 = 10, KEYCODE_4 = 11, KEYCODE_5 = 12, KEYCODE_6 = 13,
            KEYCODE_7 = 14, KEYCODE_8 = 15, KEYCODE_9 = 16, KEYCODE_STAR = 17, KEYCODE_POUND = 18, KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22, KEYCODE_DPAD_CENTER = 23,
            KEYCODE_VOLUME_UP = 24, KEYCODE_VOLUME_DOWN = 25, KEYCODE_POWER = 26, KEYCODE_A = 29, KEYCODE_Z = 54, KEYCODE_COMMA = 55, KEYCODE_PERIOD = 56, KEYCODE_TAB = 61, KEYCODE_SPACE = 62, KEYCODE_ENTER = 66, KEYCODE_DEL = 67,
            KEYCODE_MINUS = 69, KEYCODE_EQUALS = 70, KEYCODE_PLUS = 81, KEYCODE_MENU = 82, KEYCODE_SEARCH = 84, KEYCODE_MEDIA_PLAY_PAUSE = 85, KEYCODE_MEDIA_STOP = 86, KEYCODE_MEDIA_NEXT = 87, KEYCODE_MEDIA_PREVIOUS = 88,
            KEYCODE_MEDIA_REWIND = 89, KEYCODE_MEDIA_FAST_FORWARD = 90, KEYCODE_PAGE_UP = 92, KEYCODE_PAGE_DOWN = 93, KEYCODE_BUTTON_A = 96, KEYCODE_ESCAPE = 111, KEYCODE_FORWARD_DEL = 112, KEYCODE_MOVE_HOME = 122, KEYCODE_MOVE_END = 123,
            KEYCODE_MEDIA_PLAY = 126, KEYCODE_MEDIA_PAUSE = 127, KEYCODE_MEDIA_CLOSE = 128, KEYCODE_MEDIA_RECORD = 130, KEYCODE_NUMPAD_0 = 144, KEYCODE_NUMPAD_9 = 153, KEYCODE_NUMPAD_ENTER = 160, KEYCODE_INFO = 165, KEYCODE_CHANNEL_UP = 166,
            KEYCODE_CHANNEL_DOWN = 167, KEYCODE_GUIDE = 172, KEYCODE_BOOKMARK = 174, KEYCODE_CAPTIONS = 175, KEYCODE_SETTINGS = 176, KEYCODE_PROG_RED = 183, KEYCODE_PROG_GREEN = 184, KEYCODE_PROG_YELLOW = 185, KEYCODE_PROG_BLUE = 186, KEYCODE_LAST_CHANNEL = 229;
    private final int action, code, repeat, meta;
    /** Eingegebenes Zeichen (echte Tastatur), 0 = keins. */
    public char typed;
    /** Taste wurde im selben Fenster gedrückt, in dem sie losgelassen wird. */
    public boolean tracking;
    public KeyEvent(int action, int code) { this(0, 0, action, code, 0, 0); }
    public KeyEvent(long a, long b, int action, int code, int repeat) { this(a, b, action, code, repeat, 0); }
    public KeyEvent(long a, long b, int action, int code, int repeat, int meta) { this.action = action; this.code = code; this.repeat = repeat; this.meta = meta; }
    public int getAction() { return action; }
    public int getKeyCode() { return code; }
    public int getRepeatCount() { return repeat; }
    public int getMetaState() { return meta; }
    public boolean isShiftPressed() { return (meta & 1) != 0; }
    public boolean isLongPress() { return false; }
    public int getUnicodeChar() { return typed; }
    public boolean isTracking() { return tracking; }
    public boolean isCanceled() { return false; }
    public static boolean confirm(int k) { return k == KEYCODE_DPAD_CENTER || k == KEYCODE_ENTER || k == KEYCODE_NUMPAD_ENTER || k == KEYCODE_SPACE; }
}
