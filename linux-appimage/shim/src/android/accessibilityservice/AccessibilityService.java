package android.accessibilityservice;

public class AccessibilityService extends android.app.Service {
    public static final int GLOBAL_ACTION_LOCK_SCREEN = 8, GLOBAL_ACTION_POWER_DIALOG = 6;
    public boolean performGlobalAction(int a) { return false; }
    public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent e) { }
    public void onInterrupt() { }
    protected void onServiceConnected() { }
    public boolean onUnbind(android.content.Intent i) { return false; }
}
