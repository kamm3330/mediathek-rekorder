package de.mediathek.rekorder.mdk;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Alle Adressen für „mdk“/„HBV“. Vorgabe: assets/mdk-urls.txt im APK; vom URL-Update geänderte Werte stehen in einer
 * eigenen Datei auf dem Gerät und gehen vor.
 */
public final class Urls {
    private static final Map<String, String> defaults = new LinkedHashMap<>();
    private static final Map<String, String> override = new LinkedHashMap<>();
    private static File overrideFile;

    private Urls() {}

    /** Einmal beim Start: Vorgabe-Datei lesen, eigene Kopie (falls vorhanden) darüberlegen. */
    public static synchronized void init(InputStream defaultFile, File overrideFile) throws IOException {
        defaults.clear();
        override.clear();
        parse(defaultFile, defaults);
        Urls.overrideFile = overrideFile;
        if (overrideFile != null && overrideFile.isFile()) {
            try (InputStream in = new FileInputStream(overrideFile)) {
                parse(in, override);
            }
        }
    }

    static void parse(InputStream in, Map<String, String> into) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            into.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
        }
    }

    public static synchronized String get(String key) {
        String v = override.get(key);
        if (v == null) v = defaults.get(key);
        if (v == null) throw new IllegalStateException("Adresse fehlt in mdk-urls.txt: " + key);
        return v;
    }

    public static synchronized boolean isDefault(String key) {
        String o = override.get(key);
        return o == null || o.equals(defaults.get(key));
    }

    public static synchronized String defaultValue(String key) { return defaults.get(key); }

    /** Neue Werte übernehmen und die eigene Kopie schreiben (nur Abweichungen von der Vorgabe). */
    public static synchronized void store(Map<String, String> changes) throws IOException {
        for (Map.Entry<String, String> e : changes.entrySet()) {
            if (e.getValue().equals(defaults.get(e.getKey()))) override.remove(e.getKey());
            else override.put(e.getKey(), e.getValue());
        }
        writeOverride();
    }

    /** Eigene Kopie löschen: wieder die Werte aus dem APK. */
    public static synchronized void reset() throws IOException {
        override.clear();
        writeOverride();
    }

    public static synchronized int overrideCount() { return override.size(); }

    private static void writeOverride() throws IOException {
        if (overrideFile == null) return;
        if (override.isEmpty()) {
            if (overrideFile.exists() && !overrideFile.delete()) throw new IOException("Kann " + overrideFile + " nicht löschen");
            return;
        }
        File tmp = new File(overrideFile.getPath() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            w.write("# Vom URL-Update geänderte Adressen (gehen vor assets/mdk-urls.txt)\n");
            for (Map.Entry<String, String> e : override.entrySet()) w.write(e.getKey() + " = " + e.getValue() + "\n");
        }
        if (!tmp.renameTo(overrideFile)) throw new IOException("Kann " + overrideFile + " nicht schreiben");
    }
}
