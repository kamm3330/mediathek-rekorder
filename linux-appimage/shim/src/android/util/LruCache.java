package android.util;

import java.util.*;
public class LruCache<K, V> {
    private final LinkedHashMap<K, V> m = new LinkedHashMap<>(16, 0.75f, true);
    private final int max;
    private int size;
    public LruCache(int max) { this.max = max; }
    protected int sizeOf(K k, V v) { return 1; }
    protected void entryRemoved(boolean evicted, K k, V o, V n) { }
    public synchronized V get(K k) { return m.get(k); }
    public synchronized V put(K k, V v) {
        size += sizeOf(k, v);
        V old = m.put(k, v);
        if (old != null) size -= sizeOf(k, old);
        Iterator<Map.Entry<K, V>> it = m.entrySet().iterator();
        while (size > max && it.hasNext()) {
            Map.Entry<K, V> e = it.next();
            size -= sizeOf(e.getKey(), e.getValue());
            it.remove();
            entryRemoved(true, e.getKey(), e.getValue(), null);
        }
        return old;
    }
    public synchronized V remove(K k) { V o = m.remove(k); if (o != null) size -= sizeOf(k, o); return o; }
    public synchronized void evictAll() { m.clear(); size = 0; }
}
