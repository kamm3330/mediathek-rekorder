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
        Bitmap b = CACHE.get(url);
        if (b != null) {
            v.setImageBitmap(b);
            if (done != null) done.done(true);
            return;
        }
        if (fallback != 0) v.setImageResource(fallback); else v.setImageDrawable(null);
        RUN.execute(() -> {
            Bitmap r = fetch(url, maxW);
            if (r == null) BAD.add(url); else CACHE.put(url, r);
            UI.post(() -> {
                if (!url.equals(v.getTag(R.id.img_url))) return; // Zeile wurde inzwischen wiederverwendet
                if (r != null) v.setImageBitmap(r);
                if (done != null) done.done(r != null);
            });
        });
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
            while (o.outWidth / (s * 2) >= maxW) s *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = s;
            return BitmapFactory.decodeByteArray(data, 0, data.length, d);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }
}
