package linux;

import android.content.SharedPreferences;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;
/** Einstellungen als JSON-Datei (nur für den Benutzer lesbar), Schreiben im Hintergrund und unteilbar. */
public final class PrefsFile implements SharedPreferences {
    private static final Map<String, PrefsFile> ALL = new HashMap<>();
    private final Path f;
    private final Map<String, Object> m = new LinkedHashMap<>();
    private boolean dirty;
    public static synchronized PrefsFile get(File dir, String n) { return ALL.computeIfAbsent(n, k -> new PrefsFile(new File(dir, k + ".json").toPath())); }
    private PrefsFile(Path p) {
        f = p;
        try {
            if (!Files.exists(f)) return;
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next(), v = o.getString(k);
                String s = v.substring(1);
                switch (v.charAt(0)) {
                    case 'i': m.put(k, Integer.parseInt(s)); break;
                    case 'l': m.put(k, Long.parseLong(s)); break;
                    case 'b': m.put(k, Boolean.parseBoolean(s)); break;
                    case 'f': m.put(k, Float.parseFloat(s)); break;
                    case 'a': { Set<String> t = new LinkedHashSet<>(); JSONArray a = new JSONArray(s); for (int i = 0; i < a.length(); i++) t.add(a.getString(i)); m.put(k, t); break; }
                    default: m.put(k, s);
                }
            }
        } catch (Exception e) {
            System.err.println("Einstellungen unlesbar: " + e);
            try { Files.copy(f, f.resolveSibling(f.getFileName() + ".defekt"), StandardCopyOption.REPLACE_EXISTING); } catch (IOException ignored) { }
        }
    }
    private synchronized boolean write() {
        if (!dirty) return true;
        dirty = false;
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Object> e : m.entrySet()) {
                Object v = e.getValue();
                o.put(e.getKey(), v instanceof Integer ? "i" + v : v instanceof Long ? "l" + v : v instanceof Boolean ? "b" + v : v instanceof Float ? "f" + v
                        : v instanceof Set ? "a" + new JSONArray((Collection<?>) v) : "s" + v);
            }
            Path t = f.resolveSibling(f.getFileName() + ".neu");
            Files.deleteIfExists(t);
            Files.createFile(t, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")));
            Files.write(t, o.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(t, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (Exception e) { System.err.println("Einstellungen nicht gespeichert: " + e); return false; }
    }
    private static final java.util.concurrent.ScheduledExecutorService RUN = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "prefs"); t.setDaemon(true); return t; });
    public static synchronized void flush() { for (PrefsFile p : ALL.values()) p.write(); }
    private final class Ed implements Editor {
        private final Map<String, Object> n = new LinkedHashMap<>(); private boolean all;
        private Editor p(String k, Object v) { n.put(k, v); return this; }
        public Editor putString(String k, String v) { return p(k, v); }
        public Editor putInt(String k, int v) { return p(k, v); }
        public Editor putLong(String k, long v) { return p(k, v); }
        public Editor putBoolean(String k, boolean v) { return p(k, v); }
        public Editor putFloat(String k, float v) { return p(k, v); }
        public Editor putStringSet(String k, Set<String> v) { return p(k, v == null ? null : new LinkedHashSet<>(v)); }
        public Editor remove(String k) { return p(k, null); }
        public Editor clear() { all = true; return this; }
        private void take() { synchronized (PrefsFile.this) { if (all) m.clear(); for (Map.Entry<String, Object> e : n.entrySet()) if (e.getValue() == null) m.remove(e.getKey()); else m.put(e.getKey(), e.getValue()); dirty = true; } }
        public void apply() { take(); RUN.schedule(PrefsFile.this::write, 100, java.util.concurrent.TimeUnit.MILLISECONDS); }
        public boolean commit() { take(); return write(); }
    }
    @Override public Editor edit() { return new Ed(); }
    @SuppressWarnings("unchecked") private synchronized <T> T g(String k, Class<T> c, T d) { Object o = m.get(k); if (o == null) return d; return c.cast(o); }
    @Override public synchronized boolean contains(String k) { return m.containsKey(k); }
    @Override public String getString(String k, String d) { return g(k, String.class, d); }
    @Override public int getInt(String k, int d) { return g(k, Integer.class, d); }
    @Override public long getLong(String k, long d) { return g(k, Long.class, d); }
    @Override public boolean getBoolean(String k, boolean d) { return g(k, Boolean.class, d); }
    @Override public float getFloat(String k, float d) { return g(k, Float.class, d); }
    @SuppressWarnings("unchecked") @Override public Set<String> getStringSet(String k, Set<String> d) { return (Set<String>) g(k, Set.class, d); }
    @Override public synchronized Map<String, ?> getAll() { return new LinkedHashMap<>(m); }
}
