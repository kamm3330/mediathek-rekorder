package android.content;

import android.net.Uri;
import java.util.HashMap;
public class Intent implements android.os.Parcelable {
    public static final String ACTION_VIEW = "android.intent.action.VIEW", ACTION_MAIN = "android.intent.action.MAIN", ACTION_SCREEN_OFF = "android.intent.action.SCREEN_OFF",
            ACTION_BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED", ACTION_MY_PACKAGE_REPLACED = "android.intent.action.MY_PACKAGE_REPLACED",
            CATEGORY_LAUNCHER = "android.intent.category.LAUNCHER", CATEGORY_LEANBACK_LAUNCHER = "android.intent.category.LEANBACK_LAUNCHER", CATEGORY_BROWSABLE = "android.intent.category.BROWSABLE", CATEGORY_HOME = "android.intent.category.HOME", CATEGORY_DEFAULT = "android.intent.category.DEFAULT";
    public static final int FLAG_ACTIVITY_NEW_TASK = 0x10000000, FLAG_ACTIVITY_CLEAR_TOP = 0x4000000, FLAG_ACTIVITY_RESET_TASK_IF_NEEDED = 0x200000, FLAG_ACTIVITY_SINGLE_TOP = 0x20000000, FLAG_ACTIVITY_CLEAR_TASK = 0x8000, FLAG_GRANT_READ_URI_PERMISSION = 1;
    private String action, type, pkg;
    private Uri data;
    private Class<?> cls;
    private ComponentName comp;
    private final java.util.Set<String> cats = new java.util.HashSet<>();
    private final HashMap<String, Object> x = new HashMap<>();
    public Intent() { }
    public Intent(String a) { action = a; }
    public Intent(String a, Uri u) { action = a; data = u; }
    public Intent(Context c, Class<?> k) { cls = k; }
    public Intent(Intent o) { action = o.action; type = o.type; pkg = o.pkg; data = o.data; cls = o.cls; comp = o.comp; cats.addAll(o.cats); x.putAll(o.x); }
    public Class<?> target() { return cls; }
    public String getAction() { return action; }
    public Intent setAction(String a) { action = a; return this; }
    public Uri getData() { return data; }
    public Intent setData(Uri u) { data = u; return this; }
    public Intent setDataAndType(Uri u, String t) { data = u; type = t; return this; }
    public String getType() { return type; }
    public Intent setPackage(String p) { pkg = p; return this; }
    public String getPackage() { return pkg; }
    public Intent setComponent(ComponentName c) { comp = c; return this; }
    public ComponentName getComponent() { return comp; }
    public Intent addCategory(String c) { cats.add(c); return this; }
    public boolean hasCategory(String c) { return cats.contains(c); }
    public Intent addFlags(int f) { return this; }
    public Intent setFlags(int f) { return this; }
    public Intent putExtra(String k, int v) { x.put(k, v); return this; }
    public Intent putExtra(String k, long v) { x.put(k, v); return this; }
    public Intent putExtra(String k, boolean v) { x.put(k, v); return this; }
    public Intent putExtra(String k, String v) { x.put(k, v); return this; }
    public Intent putExtra(String k, String[] v) { x.put(k, v); return this; }
    public Intent putExtra(String k, android.os.Parcelable v) { x.put(k, v); return this; }
    public boolean hasExtra(String k) { return x.containsKey(k); }
    public void removeExtra(String k) { x.remove(k); }
    public String getStringExtra(String k) { Object o = x.get(k); return o instanceof String ? (String) o : null; }
    public int getIntExtra(String k, int d) { Object o = x.get(k); return o instanceof Integer ? (Integer) o : d; }
    public long getLongExtra(String k, long d) { Object o = x.get(k); return o instanceof Long ? (Long) o : d; }
    public boolean getBooleanExtra(String k, boolean d) { Object o = x.get(k); return o instanceof Boolean ? (Boolean) o : d; }
}
