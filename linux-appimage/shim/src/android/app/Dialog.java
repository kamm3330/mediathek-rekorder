package android.app;

import android.content.*;
import android.view.*;
public class Dialog implements DialogInterface, Window.Callback {
    protected final Context ctx;
    protected final Window win;
    private boolean cancelable = true;
    private OnCancelListener onCancel; private OnDismissListener onDismiss; private DialogInterface.OnKeyListener onKey; private OnShowListener onShow;
    public Dialog(Context c) { this(c, 0); }
    public Dialog(Context c, int style) {
        ctx = c;
        win = new Window(c);
        win.cb = this;
        win.dialog = true;
        if (style == android.R.style.Theme_Black_NoTitleBar_Fullscreen) { win.height = -1; win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000)); }
        else win.width = win.height = -2;
    }
    public Context getContext() { return ctx; }
    public Window getWindow() { return win; }
    public void setContentView(View v) { win.setContentView(v, win.width == -1 ? new ViewGroup.LayoutParams(-1, -1) : new ViewGroup.LayoutParams(-1, -2)); }
    public void setContentView(View v, ViewGroup.LayoutParams p) { win.setContentView(v, p); }
    public <T extends View> T findViewById(int id) { return win.decor.findViewById(id); }
    public void setTitle(CharSequence s) { }
    public void setCancelable(boolean b) { cancelable = b; }
    public void setCanceledOnTouchOutside(boolean b) { }
    public void setOnCancelListener(OnCancelListener l) { onCancel = l; }
    public void setOnDismissListener(OnDismissListener l) { onDismiss = l; }
    public void setOnShowListener(OnShowListener l) { onShow = l; }
    public void setOnKeyListener(DialogInterface.OnKeyListener l) { onKey = l; }
    public boolean isShowing() { return win.shown; }
    public void show() { if (!win.shown) { linux.App.show(this); if (onShow != null) onShow.onShow(this); } }
    public void hide() { dismiss(); }
    @Override public void cancel() { if (win.shown && onCancel != null) onCancel.onCancel(this); dismiss(); }
    @Override public void dismiss() {
        if (!java.awt.EventQueue.isDispatchThread()) { new android.os.Handler().post(this::dismiss); return; }
        if (!win.shown) return;
        linux.App.hide(this);
        if (onDismiss != null) onDismiss.onDismiss(this);
    }
    public void onBackPressed() { if (cancelable) cancel(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (onKey != null && onKey.onKey(this, e.getKeyCode(), e)) return true;
        if (win.decor.superKey(e)) return true;
        if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return false;
        if (e.getAction() == KeyEvent.ACTION_UP && e.tracking) onBackPressed();
        return true;
    }
}
