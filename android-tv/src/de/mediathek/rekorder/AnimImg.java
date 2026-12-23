package de.mediathek.rekorder;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import de.mediathek.rekorder.core.Http;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;

/** Bild aus dem Netz als Drawable, animierte GIF/WebP laufen (ab Android 9); ohne Zwischenspeicher (Wetter, Kurse ändern sich). */
final class AnimImg {
    private AnimImg() {}

    /** Im Hintergrund aufrufen. maxW: größere Bilder werden verkleinert (nur Standbilder). */
    static Drawable fetch(Resources res, String url, int maxW) throws Exception {
        java.io.File cacheDir = new java.io.File(System.getProperty("java.io.tmpdir", "/data/local/tmp"));
        byte[] data;
        HttpURLConnection c = Http.open("GET", url, -1, -1);
        try (InputStream in = c.getInputStream()) {
            data = Http.readAll(in, 30 * 1024 * 1024);
        } finally {
            c.disconnect();
        }
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                // Android 9: Quelle aus byte[]/ByteBuffer liest beim Animieren per JNI im Render-Thread -> SIGABRT
                // ("Failed to get JNIEnv", GT-King). Über eine Datei liest Skia direkt vom Dateideskriptor.
                ImageDecoder.Source source;
                java.io.File tmp = null;
                if (Build.VERSION.SDK_INT == 28) {
                    tmp = java.io.File.createTempFile("anim", ".img", cacheDir);
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) { out.write(data); }
                    source = ImageDecoder.createSource(tmp);
                } else {
                    source = ImageDecoder.createSource(ByteBuffer.wrap(data));
                }
                try {
                return ImageDecoder.decodeDrawable(source, (d, info, src) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE); // kleiner Grafikspeicher auf TV-Geräten
                    int w = info.getSize().getWidth();
                    if (!info.isAnimated() && w > maxW) d.setTargetSampleSize(Math.max(1, w / maxW));
                });
                } finally {
                    if (tmp != null) tmp.delete(); // Deskriptor bleibt offen, Datei verschwindet
                }
            } catch (Exception | OutOfMemoryError ignored) { /* unten als Standbild versuchen */ }
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0) throw new java.io.IOException("Kein Bild (" + url.replaceFirst("^https?://", "") + ")");
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = 1;
        while (o.outWidth / (d.inSampleSize * 2) >= maxW) d.inSampleSize *= 2;
        Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, d);
        if (b == null) throw new java.io.IOException("Bild nicht lesbar");
        return new BitmapDrawable(res, b);
    }

    /** Adresse ohne Zwischenspeicher bei Proxies/CDN (Bild ändert sich alle paar Minuten). */
    static String fresh(String url) {
        long slot = System.currentTimeMillis() / 300_000; // 5 Minuten
        return url + (url.contains("?") ? "&" : "?") + "_t=" + slot;
    }
}
