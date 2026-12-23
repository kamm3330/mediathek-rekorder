package android.view.inputmethod;

public class InputMethodManager {
    public static final int SHOW_IMPLICIT = 1, SHOW_FORCED = 2;
    public boolean hideSoftInputFromWindow(android.os.IBinder b, int f) { linux.Osk.close(); return true; }
    public boolean showSoftInput(android.view.View v, int f) { if (v instanceof android.widget.EditText) linux.Osk.open((android.widget.EditText) v); return true; }
}
