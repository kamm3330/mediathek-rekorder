package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.SftpATTRS;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Vector;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bilder vom eingestellten Bilder-Ordner (SFTP). Alles bleibt im Arbeitsspeicher – auf dem Fernseher
 * werden keine Dateien angelegt.
 */
final class Pics {
    private Pics() {}

    static final class Entry {
        final String path, name;
        final boolean dir;
        final long mtime, size;

        Entry(String path, String name, boolean dir, long mtime, long size) {
            this.path = path;
            this.name = name;
            this.dir = dir;
            this.mtime = mtime;
            this.size = size;
        }
    }

    interface Done<T> { void ok(T v); default void fail(String msg) { } }
    interface Wanted { boolean still(); }

    private static final long MAX_FILE = 60L * 1024 * 1024;
    private static final String[] EXT = {".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".heic", ".heif"};

    /** Ein Hintergrund-Thread: ChannelSftp ist nicht threadsicher. Vorschaubilder haben einen eigenen. */
    private static final ExecutorService io = Executors.newSingleThreadExecutor(r -> new Thread(r, "pics"));
    private static final ExecutorService thumbIo = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "pics-thumb");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final Conn main = new Conn(), thumbs = new Conn();

    /** Vorschaubilder (max. 20 MB). */
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(20 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** Eine Verbindung je Thread, wird wiederverwendet. */
    private static final class Conn {
        Sftp s;
        String key = "";

        Sftp get(Context c) throws Exception {
            SftpConfig cfg = Prefs.configPics(c);
            String k = cfg.host + "|" + cfg.port + "|" + cfg.user + "|" + cfg.pass;
            if (s != null && (!k.equals(key) || !s.session.isConnected())) close();
            if (s == null) {
                s = Sftp.open(cfg);
                key = k;
            }
            return s;
        }

        void close() {
            if (s != null) try { s.close(); } catch (Exception ignored) { }
            s = null;
        }
    }

    private interface Job<T> { T run(Sftp s) throws Exception; }

    private static <T> T with(Context c, Conn conn, Job<T> job) throws Exception {
        try {
            return job.run(conn.get(c));
        } catch (Exception e) {
            if (Sftp.isFatal(e)) throw e;
            conn.close();
            return job.run(conn.get(c));
        }
    }

    static void disconnect() {
        io.execute(main::close);
        thumbIo.execute(thumbs::close);
    }

    static boolean isImage(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        for (String e : EXT) if (l.endsWith(e)) return true;
        return false;
    }

    static String root(Context c) { return Prefs.configPics(c).cleanDir(); }

    // ------------------------------------------------------------------ Listen

    /** Inhalt eines Ordners: zuerst Unterordner (A–Z), dann Bilder (neueste zuerst). */
    static void list(Context ctx, String dir, Done<List<Entry>> done) {
        Context c = ctx.getApplicationContext();
        io.execute(() -> {
            try {
                List<Entry> r = with(c, main, s -> ls(s, dir));
                ui.post(() -> done.ok(r));
            } catch (Throwable e) {
                String m = Sftp.explain(e);
                ui.post(() -> done.fail(m));
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Entry> ls(Sftp s, String dir) throws Exception {
        List<Entry> dirs = new ArrayList<>(), files = new ArrayList<>();
        for (ChannelSftp.LsEntry e : (Vector<ChannelSftp.LsEntry>) s.ch.ls(Sftp.esc(dir))) {
            String n = e.getFilename();
            if (n.startsWith(".") || n.startsWith("@") || n.equals("#recycle")) continue;
            SftpATTRS a = e.getAttrs();
            String p = dir.equals("/") ? "/" + n : dir + "/" + n;
            if (a.isDir()) dirs.add(new Entry(p, n, true, a.getMTime() & 0xFFFFFFFFL, 0));
            else if (isImage(n) && a.getSize() > 0 && a.getSize() <= MAX_FILE)
                files.add(new Entry(p, n, false, a.getMTime() & 0xFFFFFFFFL, a.getSize()));
        }
        dirs.sort((x, y) -> x.name.compareToIgnoreCase(y.name));
        files.sort((x, y) -> x.mtime != y.mtime ? Long.compare(y.mtime, x.mtime) : x.name.compareToIgnoreCase(y.name));
        dirs.addAll(files);
        return dirs;
    }

    /** Alle Bilder unter dir (bis 5 Ebenen, höchstens 20000) – für die Diashow. */
    static void all(Context ctx, String dir, Done<List<Entry>> done) {
        Context c = ctx.getApplicationContext();
        io.execute(() -> {
            try {
                List<Entry> out = new ArrayList<>();
                with(c, main, s -> {
                    out.clear();
                    walk(s, dir, 5, out);
                    return null;
                });
                ui.post(() -> done.ok(out));
            } catch (Throwable e) {
                String m = Sftp.explain(e);
                ui.post(() -> done.fail(m));
            }
        });
    }

    private static void walk(Sftp s, String dir, int depth, List<Entry> out) throws Exception {
        List<Entry> l;
        try {
            l = ls(s, dir);
        } catch (Exception e) {
            if (out.isEmpty() && depth == 5) throw e;
            return;
        }
        for (Entry e : l) {
            if (out.size() >= 20000) return;
            if (!e.dir) out.add(e);
        }
        if (depth > 0) for (Entry e : l) if (e.dir) walk(s, e.path, depth - 1, out);
    }

    // ------------------------------------------------------------------ Bilder

    /** Bild in Bildschirmgröße laden (Diashow). */
    static void load(Context ctx, Entry p, int maxW, int maxH, Wanted wanted, Done<Bitmap> done) {
        Context c = ctx.getApplicationContext();
        io.execute(() -> {
            if (wanted != null && !wanted.still()) return;
            try {
                byte[] data = with(c, main, s -> read(s, p));
                Bitmap bm = decode(data, maxW, maxH);
                if (bm == null) throw new Exception("Bildformat nicht lesbar: " + p.name);
                ui.post(() -> done.ok(bm));
            } catch (Throwable e) {
                String m = Sftp.explain(e);
                ui.post(() -> done.fail(m));
            }
        });
    }

    static Bitmap cached(Entry p) { return cache.get(p.path); }

    /** Vorschaubild (ca. 360 px), wird im Speicher gehalten. */
    static void thumb(Context ctx, Entry p, Wanted wanted, Done<Bitmap> done) {
        Bitmap b = cache.get(p.path);
        if (b != null) { done.ok(b); return; }
        Context c = ctx.getApplicationContext();
        thumbIo.execute(() -> {
            if (wanted != null && !wanted.still()) return;
            try {
                Bitmap have = cache.get(p.path);
                Bitmap bm = have != null ? have : decode(with(c, thumbs, s -> read(s, p)), 360, 240);
                if (bm == null) throw new Exception("nicht lesbar");
                cache.put(p.path, bm);
                ui.post(() -> done.ok(bm));
            } catch (Throwable e) {
                String m = Sftp.explain(e);
                ui.post(() -> done.fail(m));
            }
        });
    }

    private static byte[] read(Sftp s, Entry p) throws Exception {
        try (InputStream in = s.ch.get(Sftp.esc(p.path))) {
            int cap = (int) Math.min(Math.max(p.size, 64 * 1024), MAX_FILE);
            byte[] buf = new byte[cap + 1];
            int n = 0;
            while (true) {
                if (n == buf.length) {
                    if (buf.length >= MAX_FILE) throw new Exception("Datei zu groß");
                    buf = java.util.Arrays.copyOf(buf, (int) Math.min((long) buf.length * 2, MAX_FILE + 1));
                }
                int r = in.read(buf, n, buf.length - n);
                if (r < 0) break;
                n += r;
            }
            return n == buf.length ? buf : java.util.Arrays.copyOf(buf, n);
        }
    }

    /** Dekodiert passend zu maxW x maxH und beachtet die EXIF-Drehung. */
    static Bitmap decode(byte[] data, int maxW, int maxH) {
        int rot = 0;
        boolean flip = false;
        try {
            ExifInterface ex = new ExifInterface(new ByteArrayInputStream(data));
            switch (ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                case ExifInterface.ORIENTATION_ROTATE_90: rot = 90; break;
                case ExifInterface.ORIENTATION_ROTATE_180: rot = 180; break;
                case ExifInterface.ORIENTATION_ROTATE_270: rot = 270; break;
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: flip = true; break;
                case ExifInterface.ORIENTATION_TRANSPOSE: rot = 90; flip = true; break;
                case ExifInterface.ORIENTATION_TRANSVERSE: rot = 270; flip = true; break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: rot = 180; flip = true; break;
                default: break;
            }
        } catch (Throwable ignored) { }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int w = o.outWidth, h = o.outHeight;
        if (rot == 90 || rot == 270) { int t = w; w = h; h = t; }
        int sample = 1;
        while (w / (sample * 2) >= maxW || h / (sample * 2) >= maxH) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap bm = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (bm == null) return null;
        int bw = bm.getWidth(), bh = bm.getHeight();
        if (rot == 90 || rot == 270) { int t = bw; bw = bh; bh = t; }
        float scale = Math.min(1f, Math.min((float) maxW / bw, (float) maxH / bh));
        if (scale < 0.95f || rot != 0 || flip) {
            Matrix m = new Matrix();
            m.postScale(flip ? -scale : scale, scale);
            m.postRotate(rot);
            Bitmap r = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
            if (r != bm) bm.recycle();
            bm = r;
        }
        return bm;
    }
}
