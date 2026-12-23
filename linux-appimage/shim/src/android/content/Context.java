package android.content;

import android.content.res.*;
import java.io.File;
public class Context {
    public static final int MODE_PRIVATE = 0;
    public static final String WIFI_SERVICE = "wifi", INPUT_METHOD_SERVICE = "input_method", NOTIFICATION_SERVICE = "notification", POWER_SERVICE = "power", ALARM_SERVICE = "alarm", DEVICE_POLICY_SERVICE = "device_policy", AUDIO_SERVICE = "audio", ACTIVITY_SERVICE = "activity", WINDOW_SERVICE = "window";
    protected Resources res;
    private static final java.util.Map<Object, Object> SERVICES = new java.util.HashMap<>();
    public Context() { }
    public Context(Configuration c) { res = new Resources(c); }
    public Context getApplicationContext() { return linux.App.context(); }
    public Resources getResources() { if (res == null) res = new Resources(new Configuration()); return res; }
    public AssetManager getAssets() { return new AssetManager(); }
    public Context createConfigurationContext(Configuration c) { return new Context(c); }
    public File getFilesDir() { return linux.App.dir("files"); }
    public File getCacheDir() { return linux.App.cache(); }
    public File getExternalFilesDir(String t) { return linux.App.dir("files"); }
    public String getPackageName() { return "de.mediathek.rekorder"; }
    public android.content.pm.PackageManager getPackageManager() { return new android.content.pm.PackageManager(); }
    public android.content.pm.ApplicationInfo getApplicationInfo() { return new android.content.pm.ApplicationInfo(); }
    public ContentResolver getContentResolver() { return new ContentResolver(); }
    public SharedPreferences getSharedPreferences(String n, int m) { return linux.PrefsFile.get(linux.App.dir("prefs"), n); }
    public String getString(int id) { return getResources().getString(id); }
    public Object getSystemService(String n) {
        switch (n) {
            case WIFI_SERVICE: return getSystemService(android.net.wifi.WifiManager.class);
            case INPUT_METHOD_SERVICE: return getSystemService(android.view.inputmethod.InputMethodManager.class);
            case NOTIFICATION_SERVICE: return getSystemService(android.app.NotificationManager.class);
            case POWER_SERVICE: return getSystemService(android.os.PowerManager.class);
            case ALARM_SERVICE: return getSystemService(android.app.AlarmManager.class);
            case DEVICE_POLICY_SERVICE: return getSystemService(android.app.admin.DevicePolicyManager.class);
            default: return null;
        }
    }
    public <T> T getSystemService(Class<T> c) {
        synchronized (SERVICES) {
            Object o = SERVICES.get(c);
            if (o == null) try { SERVICES.put(c, o = c.getDeclaredConstructor().newInstance()); } catch (ReflectiveOperationException e) { return null; }
            return c.cast(o);
        }
    }
    public void startActivity(Intent i) { linux.App.start(i); }
    public ComponentName startService(Intent i) { linux.App.service(i); return new ComponentName("", ""); }
    public ComponentName startForegroundService(Intent i) { return startService(i); }
    public boolean stopService(Intent i) { return linux.App.stopService(i.target()); }
    public Intent registerReceiver(BroadcastReceiver r, IntentFilter f) { return null; }
    public Intent registerReceiver(BroadcastReceiver r, IntentFilter f, int x) { return null; }
    public void unregisterReceiver(BroadcastReceiver r) { }
    public void sendBroadcast(Intent i) { }
    public int checkSelfPermission(String p) { return 0; }
}
