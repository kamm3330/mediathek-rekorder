package de.mediathek.rekorder;

import android.content.Context;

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

    /** Erkennungsmerkmal eines Films für den Abgleich mit der Trefferliste. */
    static String key(Film f) {
        String k = f.key;
        if (k == null) f.key = k = (f.channel + "|" + f.topic + "|" + f.title + "|" + f.timestamp).toLowerCase(Locale.GERMAN);
        return k;
    }

    private static synchronized void load(Context c) {
        if (cache != null) return;
        cache = new ArrayList<>();
        keys = new HashSet<>();
        try {
            JSONArray a = new JSONArray(Prefs.sp(c).getString("merkliste", "[]"));
            for (int i = 0; i < a.length(); i++) {
                Film f = Film.fromJson(a.getJSONObject(i));
                if (keys.add(key(f))) cache.add(f);
            }
        } catch (Exception ignored) { /* noch leer */ }
    }

    private static synchronized void store(Context c) {
        JSONArray a = new JSONArray();
        try {
            for (Film f : cache) a.put(new JSONObject(f.toJson()));
        } catch (Exception ignored) { }
        Prefs.sp(c).edit().putString("merkliste", a.toString()).apply();
    }

    static synchronized List<Film> all(Context c) {
        load(c);
        return new ArrayList<>(cache);
    }

    static synchronized int size(Context c) {
        load(c);
        return cache.size();
    }

    static synchronized boolean contains(Context c, Film f) {
        load(c);
        return keys.contains(key(f));
    }

    static void add(Context c, Film f) {
        synchronized (Merkliste.class) {
            load(c);
            if (!keys.add(key(f))) return;
            cache.add(0, f);
            store(c);
        }
        TxtSync.changed(c, TxtSync.WATCH);
    }

    static void remove(Context c, Film f) {
        synchronized (Merkliste.class) {
            load(c);
            String k = key(f);
            if (!keys.remove(k)) return;
            cache.removeIf(x -> key(x).equals(k));
            store(c);
        }
        TxtSync.changed(c, TxtSync.WATCH);
    }

    /** Merken bzw. vergessen. Rückgabe: jetzt gemerkt? */
    static boolean toggle(Context c, Film f) {
        if (contains(c, f)) { remove(c, f); return false; }
        add(c, f);
        return true;
    }

    /** Vom Abgleich mit der Textdatei (ohne erneutes Schreiben). */
    static synchronized void setAll(Context c, List<Film> list) {
        cache = new ArrayList<>();
        keys = new HashSet<>();
        for (Film f : list) if (keys.add(key(f))) cache.add(f);
        store(c);
    }
}
