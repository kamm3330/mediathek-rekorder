package de.mediathek.rekorder;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.text.SpannableStringBuilder;
import android.widget.Toast;

import de.mediathek.rekorder.core.Sftp;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * „Drucken in die Zwischenablage“: der letzte Druck als PDF und, wenn bekannt, als Text (files/clip). Note fügt ihn als Text oder
 * als Bild der DIN-A4-Seiten ein; den Text bekommt auch die Zwischenablage von Android.
 */
final class Clip {
    /** DIN A4 mit 150 dpi. */
    static final int W = 1240, H = 1754, MAX_PAGES = 20;

    String title;
    int from, to;
    /** Text mit Formatierungen oder null. */
    SpannableStringBuilder text;

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "clip");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    private static File pdf(Context c) { return new File(dir(c), "druck.pdf"); }

    private static File info(Context c) { return new File(dir(c), "druck.json"); }

    /** Letzter Druck in die Zwischenablage oder null. */
    static Clip last(Context c) {
        if (!pdf(c).isFile() || !info(c).isFile()) return null;
        try {
            JSONObject o = new JSONObject(NoteStore.load(info(c)));
            Clip r = new Clip();
            r.title = o.getString("title");
            r.from = o.getInt("from");
            r.to = o.getInt("to");
            if (o.has("note")) r.text = NoteStore.read(o.getString("note"));
            return r;
        } catch (Exception e) { return null; }
    }

    /** from 0 = alle Seiten. */
    static void print(Activity a, String title, Printing.Source src, int from, int to) {
        new Thread(() -> {
            String err = null;
            File f = null;
            CharSequence t = src.text();
            try {
                f = src.pdf();
                //noinspection ResultOfMethodCallIgnored
                info(a).delete(); // erst ungültig machen, dann beide Teile ersetzen
                try (InputStream in = new FileInputStream(f); OutputStream o = new FileOutputStream(pdf(a))) {
                    byte[] b = new byte[65536];
                    for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                }
                JSONObject o = new JSONObject().put("title", title).put("from", from).put("to", to);
                if (t != null && t.toString().trim().length() > 0) o.put("note", NoteStore.write(new SpannableStringBuilder(t)));
                NoteStore.save(info(a), o.toString());
            } catch (Exception | OutOfMemoryError e) {
                err = e instanceof Exception ? Sftp.explain((Exception) e) : "Dokument ist zu groß";
            } finally {
                if (f != null) //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) { Ui.message(a, "Nicht in die Zwischenablage gedruckt", error); return; }
                if (t != null && t.toString().trim().length() > 0) copy(a, plain(t));
                Toast.makeText(a, "In der Zwischenablage. In Note mit dem Symbol „Einfügen“ einsetzen.", Toast.LENGTH_LONG).show();
            });
        }, "zwischenablage").start();
    }

    /** Text ohne die Platzhalter eingefügter Bilder. */
    static String plain(CharSequence t) { return t.toString().replace(NoteStore.OBJ, "").trim(); }

    // ------------------------------------------------------------------ Zwischenablage von Android

    static void copy(Context c, String s) {
        if (s.length() > 200_000) s = s.substring(0, 200_000); // mehr nimmt Android nicht an
        try { ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Mediathek", s)); } catch (RuntimeException ignored) { /* zu groß oder gesperrt */ }
    }

    static String text(Context c) {
        try {
            ClipData d = ((ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip();
            CharSequence s = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(c);
            return s == null ? "" : s.toString();
        } catch (RuntimeException e) { return ""; }
    }

    // ------------------------------------------------------------------ Seiten als Bild

    /** Gewählte Seiten als DIN-A4-Bilder für Notizen speichern (im Hintergrund aufrufen); Rückgabe: Bildnamen. */
    List<String> pages(Context c) throws IOException {
        List<String> r = new ArrayList<>();
        try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(pdf(c), ParcelFileDescriptor.MODE_READ_ONLY); PdfRenderer d = new PdfRenderer(fd)) {
            int a = from > 0 ? from - 1 : 0, b = from > 0 ? Math.min(to, d.getPageCount()) : d.getPageCount();
            for (int i = a; i < b && r.size() < MAX_PAGES; i++) {
                Bitmap m = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                m.eraseColor(0xFFFFFFFF);
                try (PdfRenderer.Page p = d.openPage(i)) {
                    float k = Math.min((float) W / p.getWidth(), (float) H / p.getHeight());
                    Matrix x = new Matrix();
                    x.setScale(k, k);
                    x.postTranslate((W - p.getWidth() * k) / 2, (H - p.getHeight() * k) / 2);
                    p.render(m, null, x, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                }
                r.add(NoteStore.picture(c, m));
                m.recycle();
            }
        }
        return r;
    }

    int count(Context c) {
        if (from > 0) return to - from + 1;
        try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(pdf(c), ParcelFileDescriptor.MODE_READ_ONLY); PdfRenderer d = new PdfRenderer(fd)) { return d.getPageCount(); }
        catch (Exception e) { return 1; }
    }
}
