package android.app.admin;

/** „Bildschirm aus“ des Off-Timers: Fernseher per HDMI-CEC in Bereitschaft (falls möglich) und Bildschirm abschalten. */
public class DevicePolicyManager {
    public static final String ACTION_ADD_DEVICE_ADMIN = "add", EXTRA_DEVICE_ADMIN = "a", EXTRA_ADD_EXPLANATION = "b";
    public boolean isAdminActive(android.content.ComponentName c) { return true; }
    public void removeActiveAdmin(android.content.ComponentName c) { }
    public void lockNow() { linux.App.screenOff(); }
}
