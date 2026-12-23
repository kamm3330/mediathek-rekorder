package android.app;

import android.content.*;
import android.os.Bundle;
import android.view.*;
public class Activity extends Context implements Window.Callback {
    private Window win;
    private Intent intent;
    private Context base;
    private int theme;
    public boolean finishing, destroyed, started, resumed;
    public Bundle saved;
    public final java.util.List<Dialog> dialogs = new java.util.ArrayList<>();

    /** Vom Rahmen aufgerufen. */
    public final void init(Intent i) { intent = i; attachBaseContext(new Context(new android.content.res.Configuration())); win = new Window(this); win.cb = this; }
    protected void attachBaseContext(Context c) { base = c; res = c.getResources(); }
    @Override public android.content.res.Resources getResources() { return res; }
    public void setTheme(int t) { theme = t; linux.App.theme(t); }
    public int themeId() { return theme; }
    public Window getWindow() { return win; }
    public Intent getIntent() { return intent; }
    public void setIntent(Intent i) { intent = i; }
    public void setContentView(View v) { win.setContentView(v, null); }
    public void setContentView(View v, ViewGroup.LayoutParams p) { win.setContentView(v, p); }
    public <T extends View> T findViewById(int id) { return win.decor.findViewById(id); }
    public View getCurrentFocus() { return win.decor.focused(); }
    public final void runOnUiThread(Runnable r) { if (java.awt.EventQueue.isDispatchThread()) r.run(); else new android.os.Handler().post(r); }
    public void finish() { linux.App.finish(this); }
    public void finishAndRemoveTask() { finish(); }
    public void finishAffinity() { finish(); }
    public boolean isFinishing() { return finishing; }
    public boolean isDestroyed() { return destroyed; }
    public void recreate() { linux.App.recreate(this); }
    public void requestPermissions(String[] p, int c) { }
    public void onRequestPermissionsResult(int c, String[] p, int[] r) { }
    public void setTitle(CharSequence s) { }
    public void setRequestedOrientation(int o) { }
    public void overridePendingTransition(int a, int b) { }
    public void startActivityForResult(Intent i, int c) { startActivity(i); }

    protected void onCreate(Bundle b) { }
    protected void onStart() { }
    protected void onRestart() { }
    protected void onResume() { }
    protected void onPause() { }
    protected void onStop() { }
    protected void onDestroy() { }
    protected void onNewIntent(Intent i) { }
    protected void onSaveInstanceState(Bundle b) { }
    public void onWindowFocusChanged(boolean f) { }
    protected void onUserLeaveHint() { }
    public final void call(int what, Object arg) {
        switch (what) {
            case 0: onCreate((Bundle) arg); break;
            case 1: onStart(); break;
            case 2: onResume(); break;
            case 3: onPause(); break;
            case 4: onStop(); break;
            case 5: onDestroy(); break;
            case 6: onNewIntent((Intent) arg); break;
            default: onSaveInstanceState((Bundle) arg);
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (win.decor.superKey(e)) return true;
        return e.getAction() == KeyEvent.ACTION_DOWN ? onKeyDown(e.getKeyCode(), e) : onKeyUp(e.getKeyCode(), e);
    }
    public boolean onKeyDown(int k, KeyEvent e) { return k == KeyEvent.KEYCODE_BACK; }
    public boolean onKeyUp(int k, KeyEvent e) { if (k == KeyEvent.KEYCODE_BACK && e.tracking) { onBackPressed(); return true; } return false; }
    public void onBackPressed() { finish(); }
}
