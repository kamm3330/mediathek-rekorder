package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import de.mediathek.rekorder.core.Http;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Kartenkacheln verschiedener Anbieter. Nach den Nutzungsregeln: nur gerade sichtbare Kacheln laden, kein Vorausladen, höchstens zwei
 * Verbindungen je Anbieter, mindestens sieben Tage zwischenspeichern, eigene Kennung (User-Agent, siehe Http).
 */
final class Tiles {
    static final int MAX_ZOOM = 18;

    /** Eine Kartenart bzw. ein durchsichtiger Aufsatz. */
    static final class Layer {
        final String id, name, url, credit;
        /** Zusätzlich darüber gezeichnete Ebene (Radwege) oder null. */
        final Layer over;
        /** Zuletzt gewünschte Kachel zuerst; eigene Warteschlange, damit ein langsamer Anbieter die anderen nicht aufhält. */
        private final ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 2, 20, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() {
            @Override public boolean offer(Runnable r) { return offerFirst(r); }
        });

        Layer(String id, String name, String url, String credit, Layer over) {
            this.id = id; this.name = name; this.url = url; this.credit = credit; this.over = over;
            pool.allowCoreThreadTimeOut(true);
        }
    }

    private static final String OSM = "© OpenStreetMap-Mitwirkende · Karte: ";
    static final Layer STANDARD = new Layer("", "Standard", "https://tile.openstreetmap.de/%s.png", OSM + "openstreetmap.de", null);
    private static final Layer CYCLOSM = new Layer("cyclosm", "CyclOSM", "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/%s.png", OSM + "CyclOSM, OpenStreetMap France", null);
    private static final Layer ROUTES = new Layer("radwege", "Radwege", "https://tile.waymarkedtrails.org/cycling/%s.png", "", null);
    private static final Layer BIKE = new Layer("rad", "Radfahrerkarte", STANDARD.url, OSM + "openstreetmap.de · Radwege: waymarkedtrails.org (CC BY-SA)", ROUTES);
    private static final Layer TRAFFIC = new Layer("verkehr", "Verkehrskarte", "https://tileserver.memomaps.de/tilegen/%s.png", OSM + "memomaps.de (CC BY-SA)", null);
    /** Reihenfolge der Auswahl. */
    static final String[] IDS = {"standard", "cyclosm", "rad", "verkehr"}, NAMES = {"Standard", "CyclOSM", "Radfahrerkarte", "Verkehrskarte"};
    private static String tfKey = "";
    private static Layer tfBike, tfTraffic;

    /** Gewählte Kartenart. Mit eigenem Thunderforest-Schlüssel die Originale von openstreetmap.org (OpenCycleMap, Transport), sonst freie Karten gleicher Art. */
    static synchronized Layer layer(Context c) {
        String id = Prefs.sp(c).getString("mapLayer", "cyclosm"), key = Prefs.key(c, "thunderforestKey");
        if (!key.equals(tfKey)) {
            tfKey = key;
            String credit = "Karte © www.thunderforest.com, Daten © OpenStreetMap-Mitwirkende";
            tfBike = new Layer("tfrad", NAMES[2], "https://tile.thunderforest.com/cycle/%s.png?apikey=" + key, credit, null);
            tfTraffic = new Layer("tfverkehr", NAMES[3], "https://tile.thunderforest.com/transport/%s.png?apikey=" + key, credit, null);
        }
        if (id.equals(IDS[2])) return key.isEmpty() ? BIKE : tfBike;
        if (id.equals(IDS[3])) return key.isEmpty() ? TRAFFIC : tfTraffic;
        return id.equals(IDS[0]) ? STANDARD : CYCLOSM;
    }

    private static final long KEEP = 7L * 86400_000, LIMIT = 80L << 20;
    private static Tiles me;

    static synchronized Tiles get(Context c) {
        if (me == null) me = new Tiles(c.getApplicationContext());
        return me;
    }

    interface Done { void loaded(); }

    private final File dir;
    private final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(32 << 20) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private final Set<String> busy = new HashSet<>();
    private final Map<String, Long> failed = new HashMap<>();
    /** Anbieter + Zoomstufe → bis wann nicht mehr anfragen (nach mehreren Fehlern hintereinander), und die Zahl dieser Fehler. */
    private final Map<String, Long> paused = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String, Integer> strikes = new java.util.concurrent.ConcurrentHashMap<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    String error = "";

    private Tiles(Context c) {
        dir = new File(c.getCacheDir(), "karte");
        new Thread(this::clean, "karte-aufraeumen").start();
    }

    /** Der Aufsatz-Träger „rad“ zeigt die Standardkarte: deren Kacheln mitbenutzen. */
    private static Layer real(Layer l) { return l == BIKE ? STANDARD : l; }

    private static String key(Layer l, int z, int x, int y) { return l.id + ":" + z + "/" + x + "/" + y; }

    /** Antwortet dieser Anbieter in dieser Zoomstufe gerade nicht? Dann zeigt die Karte so lange die Standardkarte. */
    boolean down(Layer l, int z) {
        l = real(l);
        return l != STANDARD && strikes.getOrDefault(l.id + z, 0) > 0;
    }

    /** Nur im UI-Thread. null = kommt noch (dann ruft done zurück). wanted: wird die Kachel noch gebraucht? */
    Bitmap tile(Layer layer, int z, int x, int y, java.util.function.BooleanSupplier wanted, Done done) {
        Layer l = real(layer);
        String k = key(l, z, x, y);
        Bitmap b = mem.get(k);
        if (b != null || busy.contains(k)) return b;
        Long f = failed.get(k);
        if (f != null && System.currentTimeMillis() - f < 30_000) return null;
        busy.add(k);
        l.pool.execute(() -> {
            Bitmap r = null;
            boolean bad = false;
            if (wanted.getAsBoolean()) {
                try {
                    r = load(l, z, x, y);
                    if (l == STANDARD) error = "";
                } catch (Exception e) {
                    bad = true;
                    if (l == STANDARD) error = de.mediathek.rekorder.core.Sftp.explain(e);
                }
            }
            final Bitmap got = r;
            final boolean no = bad;
            ui.post(() -> {
                busy.remove(k);
                if (got != null) mem.put(k, got);
                if (no) failed.put(k, System.currentTimeMillis()); else failed.remove(k);
                done.loaded();
            });
        });
        return null;
    }

    /** Nur aus dem Speicher (z. B. gröbere Stufe als Platzhalter). */
    Bitmap cached(Layer l, int z, int x, int y) { return mem.get(key(real(l), z, x, y)); }

    private Bitmap load(Layer l, int z, int x, int y) throws Exception {
        String k = z + "/" + x + "/" + y, name = (l.id.isEmpty() ? "" : l.id + "_") + k.replace('/', '_'), group = l.id + z;
        File f = new File(dir, name + ".png");
        boolean have = f.isFile();
        if (have && System.currentTimeMillis() - f.lastModified() < KEEP) {
            Bitmap b = BitmapFactory.decodeFile(f.getPath());
            if (b != null) return b;
        }
        try {
            Long until = paused.get(group);
            if (until != null && System.currentTimeMillis() < until) throw new java.io.IOException("Server antwortet nicht");
            HttpURLConnection c;
            try {
                c = Http.open("GET", String.format(java.util.Locale.ROOT, l.url, k), -1, -1, l == STANDARD ? 30_000 : 12_000);
            } catch (Exception e) {
                // Überlasteter Anbieter: nach drei Fehlern drei Minuten in Ruhe lassen
                if (strikes.merge(group, 1, Integer::sum) >= 3 && l != STANDARD) {
                    paused.put(group, System.currentTimeMillis() + 180_000);
                    strikes.put(group, 1);
                }
                throw e;
            }
            strikes.remove(group);
            byte[] d;
            try (InputStream in = c.getInputStream()) { d = Http.readAll(in, 2 << 20); }
            Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length);
            if (b == null) throw new java.io.IOException("Kartenbild nicht lesbar");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File part = new File(dir, name + "." + Thread.currentThread().getId() + ".part");
            try (OutputStream o = new FileOutputStream(part)) { o.write(d); }
            //noinspection ResultOfMethodCallIgnored
            part.renameTo(f);
            return b;
        } catch (Exception e) {
            Bitmap b = have ? BitmapFactory.decodeFile(f.getPath()) : null; // lieber alt als gar nicht
            if (b != null) return b;
            throw e;
        }
    }

    /** Älteste Kacheln löschen, wenn der Zwischenspeicher zu groß wird. */
    private void clean() {
        File[] l = dir.listFiles();
        if (l == null) return;
        long sum = 0;
        long[] t = new long[l.length];
        Integer[] o = new Integer[l.length];
        for (int i = 0; i < l.length; i++) { o[i] = i; t[i] = l[i].lastModified(); sum += l[i].length(); }
        java.util.Arrays.sort(o, (x, y) -> Long.compare(t[x], t[y]));
        for (int i = 0; i < l.length && sum > LIMIT; i++) {
            sum -= l[o[i]].length();
            try { Files.deleteIfExists(l[o[i]].toPath()); } catch (Exception ignored) { }
        }
    }
}
