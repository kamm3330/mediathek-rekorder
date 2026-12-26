package de.mediathek.rekorder;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import de.mediathek.rekorder.core.Http;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lädt Bilder (Vorschaubilder, Picons, Senderlogos) im Hintergrund; nur im Speicher zwischengespeichert. */
final class Img {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(28 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    /** Adressen, die nicht ladbar waren (nicht ständig erneut versuchen). */
    private static final java.util.Set<String> BAD = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private static final ExecutorService RUN = Executors.newFixedThreadPool(4);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    /** Breite für große Darstellung (Vollbild-Text, Radio-Logo); wird getrennt von den Vorschaubildern gemerkt. */
    static final int BIG = 1280;

    private Img() {}

    /** Bild in die Ansicht laden; fallback (Ressource, 0 = leer) solange/falls es nicht geht. */
    static void load(ImageView v, String url, int fallback) { load(v, url, fallback, 480, null); }

    interface Done { void done(boolean ok); }

    static void load(ImageView v, String url, int fallback, int maxW, Done done) {
        v.setTag(R.id.img_url, url);
        if (url == null || url.isEmpty() || BAD.contains(url)) {
            if (fallback != 0) v.setImageResource(fallback); else v.setImageDrawable(null);
            if (done != null) done.done(false);
            return;
        }
        String id = maxW >= BIG ? url + "#gross" : url;
        Bitmap b = CACHE.get(id);
        if (b != null) {
            v.setImageBitmap(b);
            if (done != null) done.done(true);
            return;
        }
        if (fallback != 0) v.setImageResource(fallback); else v.setImageDrawable(null);
        RUN.execute(() -> {
            Bitmap r = fetch(url, maxW);
            if (r == null) BAD.add(url); else CACHE.put(id, r);
            UI.post(() -> {
                if (!url.equals(v.getTag(R.id.img_url))) return; // Zeile wurde inzwischen wiederverwendet
                if (r != null) v.setImageBitmap(r);
                if (done != null) done.done(r != null);
            });
        });
    }

    /** Bild schon in den Speicher holen, damit es beim Weiterblättern sofort da ist. */
    static void preload(String url, int maxW) {
        if (url == null || url.isEmpty() || BAD.contains(url) || CACHE.get(url) != null) return;
        RUN.execute(() -> {
            if (CACHE.get(url) != null) return;
            Bitmap r = fetch(url, maxW);
            if (r != null) CACHE.put(url, r);
        });
    }

    /** Großes Bild zum Drucken (im Hintergrund aufrufen); null = nicht ladbar. */
    static Bitmap get(String url) {
        Bitmap b = CACHE.get(url + "#gross");
        return b != null ? b : url.isEmpty() ? null : fetch(url, BIG);
    }

    private static Bitmap fetch(String url, int maxW) {
        try {
            HttpURLConnection c = Http.open("GET", url, -1, -1);
            byte[] data;
            try (InputStream in = c.getInputStream()) {
                data = Http.readAll(in, 8 * 1024 * 1024);
            } finally {
                c.disconnect();
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth <= 0) return null;
            int s = 1;
            while (o.outWidth / (s * 2) >= maxW || (long) (o.outWidth / s) * (o.outHeight / s) > 5_000_000) s *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = s;
            return BitmapFactory.decodeByteArray(data, 0, data.length, d);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }
}
