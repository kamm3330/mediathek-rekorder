package android.os;

public class Bundle {
    private final java.util.Map<String, Object> m = new java.util.HashMap<>();
    public void putLong(String k, long v) { m.put(k, v); }
    public long getLong(String k, long d) { Object o = m.get(k); return o instanceof Long ? (Long) o : d; }
    public long getLong(String k) { return getLong(k, 0); }
    public void putInt(String k, int v) { m.put(k, v); }
    public int getInt(String k, int d) { Object o = m.get(k); return o instanceof Integer ? (Integer) o : d; }
    public int getInt(String k) { return getInt(k, 0); }
    public void putString(String k, String v) { m.put(k, v); }
    public String getString(String k) { return (String) m.get(k); }
    public String getString(String k, String d) { Object o = m.get(k); return o instanceof String ? (String) o : d; }
    public void putBoolean(String k, boolean v) { m.put(k, v); }
    public boolean getBoolean(String k, boolean d) { Object o = m.get(k); return o instanceof Boolean ? (Boolean) o : d; }
    public boolean getBoolean(String k) { return getBoolean(k, false); }
}
