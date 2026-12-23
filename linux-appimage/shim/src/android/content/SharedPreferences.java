package android.content;

import java.util.*;
public interface SharedPreferences {
    interface Editor {
        Editor putString(String k, String v); Editor putInt(String k, int v); Editor putLong(String k, long v); Editor putBoolean(String k, boolean v); Editor putFloat(String k, float v);
        Editor putStringSet(String k, Set<String> v); Editor remove(String k); Editor clear(); void apply(); boolean commit();
    }
    Editor edit(); boolean contains(String k); String getString(String k, String d); int getInt(String k, int d); long getLong(String k, long d); boolean getBoolean(String k, boolean d); float getFloat(String k, float d);
    Set<String> getStringSet(String k, Set<String> d); Map<String, ?> getAll();
}
