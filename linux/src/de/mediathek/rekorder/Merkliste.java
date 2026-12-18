package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Film;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Gemerkte Filme, neueste zuerst. Liegt in den Einstellungen und zusätzlich als Merkliste.txt im Aufnahme-Ordner. */
final class Merkliste {
    private static List<Film> cache;
    private static Set<String> keys;

    private Merkliste() {}

    static String key(Film f) {
        String k = f.key;
        if (k == null) f.key = k = (f.channel + "|" + f.topic + "|" + f.title + "|" + f.timestamp).toLowerCase(Locale.GERMAN);
        return k;
    }

    private static synchronized void load() {
        if (cache != null) return;
        cache = new ArrayList<>();
        keys = new HashSet<>();
        try {
            JSONArray a = new JSONArray(Prefs.str("merkliste", "[]"));
            for (int i = 0; i < a.length(); i++) {
                Film f = Film.fromJson(a.getJSONObject(i));
                if (keys.add(key(f))) cache.add(f);
            }
        } catch (Exception ignored) { }
    }

    private static synchronized void store() {
        JSONArray a = new JSONArray();
        try {
            for (Film f : cache) a.put(new JSONObject(f.toJson()));
        } catch (Exception ignored) { }
        Prefs.set("merkliste", a.toString());
    }

    static synchronized List<Film> all() { load(); return new ArrayList<>(cache); }

    static synchronized int size() { load(); return cache.size(); }

    static synchronized boolean contains(Film f) { load(); return keys.contains(key(f)); }

    static void add(Film f) {
        synchronized (Merkliste.class) {
            load();
            if (!keys.add(key(f))) return;
            cache.add(0, f);
            store();
        }
        TxtSync.changed(TxtSync.WATCH);
    }

    static void remove(Film f) {
        synchronized (Merkliste.class) {
            load();
            String k = key(f);
            if (!keys.remove(k)) return;
            cache.removeIf(x -> key(x).equals(k));
            store();
        }
        TxtSync.changed(TxtSync.WATCH);
    }

    static boolean toggle(Film f) {
        if (contains(f)) { remove(f); return false; }
        add(f);
        return true;
    }

    static synchronized void setAll(List<Film> list) {
        cache = new ArrayList<>();
        keys = new HashSet<>();
        for (Film f : list) if (keys.add(key(f))) cache.add(f);
        store();
    }
}
