package android.view;

public class WindowManager {
    public static class LayoutParams extends ViewGroup.LayoutParams {
        public static final int FLAG_KEEP_SCREEN_ON = 128, FLAG_FULLSCREEN = 1024, FLAG_DIM_BEHIND = 2, SOFT_INPUT_STATE_ALWAYS_HIDDEN = 3, SOFT_INPUT_STATE_HIDDEN = 2, SOFT_INPUT_STATE_VISIBLE = 4,
                SOFT_INPUT_STATE_ALWAYS_VISIBLE = 5, SOFT_INPUT_ADJUST_RESIZE = 16, SOFT_INPUT_ADJUST_PAN = 32, SOFT_INPUT_ADJUST_NOTHING = 48;
        public LayoutParams() { super(-1, -1); }
    }
}
