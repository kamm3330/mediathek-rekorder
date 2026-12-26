package de.mediathek.rekorder;

import android.content.Context;
import android.text.Editable;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AlignmentSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Notizen: je Notiz eine Datei files/notes/&lt;Zeit&gt;.json mit Text und Formatierungen [Art, Anfang, Ende, Wert].
 * Eigene Unterklassen der Formatierungen, damit Unterstreichungen der Tastatur nicht mitgespeichert werden.
 */
final class NoteStore {
    private NoteStore() {}

    static final String NAME = "\\d{1,19}\\.json";
    /** Arten: fett, kursiv, unterstrichen, durchgestrichen, Größe, Farbe, Ausrichtung. */
    static final String BOLD = "b", ITALIC = "i", UNDER = "u", STRIKE = "s", SIZE = "z", COLOR = "c", ALIGN = "a";
    /** Bild (Wert: Dateiname); steht im Text auf dem Platzhalter OBJ. */
    static final String PIC = "p", OBJ = "\uFFFC";
    static final String PIC_NAME = "\\d{1,19}(-\\d{1,4})?\\.jpg";
    private static File pics;
    static final String[] CHARS = {BOLD, ITALIC, UNDER, STRIKE, SIZE, COLOR};

    interface Mark { String kind(); Object value(); }

    private static final class Style extends StyleSpan implements Mark {
        private final String k;
        Style(String k) { super(k.equals(BOLD) ? android.graphics.Typeface.BOLD : android.graphics.Typeface.ITALIC); this.k = k; }
        @Override public String kind() { return k; }
        @Override public Object value() { return true; }
    }

    private static final class Under extends UnderlineSpan implements Mark {
        @Override public String kind() { return UNDER; }
        @Override public Object value() { return true; }
    }

    private static final class Strike extends StrikethroughSpan implements Mark {
        @Override public String kind() { return STRIKE; }
        @Override public Object value() { return true; }
    }

    private static final class Size extends RelativeSizeSpan implements Mark {
        Size(float f) { super(f); }
        @Override public String kind() { return SIZE; }
        @Override public Object value() { return (double) getSizeChange(); }
    }

    private static final class Color extends ForegroundColorSpan implements Mark {
        Color(int c) { super(c); }
        @Override public String kind() { return COLOR; }
        @Override public Object value() { return getForegroundColor(); }
    }

    private static final class Align extends AlignmentSpan.Standard implements Mark {
        private final String v;
        Align(String v) { super(v.equals("c") ? Layout.Alignment.ALIGN_CENTER : Layout.Alignment.ALIGN_OPPOSITE); this.v = v; }
        @Override public String kind() { return ALIGN; }
        @Override public Object value() { return v; }
    }

    /** Eingefügtes Bild. Größe im Verhältnis zur Schrift (Blatt: 12 Punkt), damit Bildschirm und Druck gleich aussehen. */
    private static final class Pic extends android.text.style.ReplacementSpan implements Mark {
        private static final android.util.LruCache<String, android.graphics.Bitmap> CACHE = new android.util.LruCache<String, android.graphics.Bitmap>(30 << 20) {
            @Override protected int sizeOf(String k, android.graphics.Bitmap b) { return b.getByteCount(); }
        };
        private final String name;
        private final float w, h;

        Pic(String name) {
            this.name = name.matches(PIC_NAME) ? name : "";
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            if (!this.name.isEmpty()) android.graphics.BitmapFactory.decodeFile(new File(pics, name).getPath(), o);
            float r = o.outWidth > 0 && o.outHeight > 0 ? (float) o.outWidth / o.outHeight : 1240f / 1754, high = Math.min(620, 490 / r);
            h = high;
            w = high * r;
        }

        private android.graphics.Bitmap bitmap() {
            android.graphics.Bitmap b = name.isEmpty() ? null : CACHE.get(name);
            if (b != null || name.isEmpty()) return b;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
            b = android.graphics.BitmapFactory.decodeFile(new File(pics, name).getPath(), o);
            if (b != null) CACHE.put(name, b);
            return b;
        }

        @Override public int getSize(android.graphics.Paint p, CharSequence t, int s, int e, android.graphics.Paint.FontMetricsInt m) {
            float k = p.getTextSize() / NotePanel.POINTS;
            if (m != null) {
                m.ascent = m.top = -Math.round(h * k);
                m.descent = m.bottom = 0;
            }
            return Math.round(w * k);
        }

        @Override public void draw(android.graphics.Canvas c, CharSequence t, int s, int e, float x, int top, int y, int bottom, android.graphics.Paint p) {
            float k = p.getTextSize() / NotePanel.POINTS;
            android.graphics.RectF r = new android.graphics.RectF(x, y - h * k, x + w * k, y);
            android.graphics.Bitmap b = bitmap();
            android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
            if (b != null) c.drawBitmap(b, null, r, q);
            q.setStyle(android.graphics.Paint.Style.STROKE);
            q.setStrokeWidth(Math.max(0.5f, k * 0.6f));
            q.setColor(0xFFBBBBBB);
            c.drawRect(r, q);
        }

        @Override public String kind() { return PIC; }
        @Override public Object value() { return name; }
    }

    private static Object span(String k, Object v) {
        switch (k) {
            case BOLD: case ITALIC: return new Style(k);
            case UNDER: return new Under();
            case STRIKE: return new Strike();
            case SIZE: return new Size(((Number) v).floatValue());
            case COLOR: return new Color(((Number) v).intValue());
            case PIC: return new Pic(String.valueOf(v));
            case ALIGN: return new Align(String.valueOf(v));
            default: return null;
        }
    }

    /** Wert einer Art auf ganz [s, e) setzen; v null = Formatierung entfernen. */
    static void set(Editable t, String k, Object v, int s, int e) {
        int flags = k.equals(ALIGN) ? Spanned.SPAN_INCLUSIVE_INCLUSIVE : k.equals(PIC) ? Spanned.SPAN_EXCLUSIVE_EXCLUSIVE : Spanned.SPAN_EXCLUSIVE_INCLUSIVE;
        for (Mark m : t.getSpans(s, e, Mark.class)) {
            if (!m.kind().equals(k)) continue;
            int a = t.getSpanStart(m), b = t.getSpanEnd(m);
            if (a < b && (b <= s || a >= e) && s < e) continue; // berührt nur den Rand
            t.removeSpan(m);
            if (a < s) t.setSpan(span(k, m.value()), a, s, flags);
            if (b > e) t.setSpan(span(k, m.value()), e, b, flags);
        }
        if (v != null && (s < e || k.equals(ALIGN))) t.setSpan(span(k, v), s, e, flags);
    }

    /** Wert am Zeichen i; null = keiner. */
    static Object at(Spanned t, String k, int i) {
        if (i < 0 || i >= t.length()) return null;
        for (Mark m : t.getSpans(i, i + 1, Mark.class)) if (m.kind().equals(k) && t.getSpanStart(m) <= i && t.getSpanEnd(m) > i) return m.value();
        return null;
    }

    static String write(Spanned t) {
        JSONArray l = new JSONArray();
        for (Mark m : t.getSpans(0, t.length(), Mark.class)) {
            int a = t.getSpanStart(m), b = t.getSpanEnd(m);
            if (a < b) l.put(new JSONArray(Arrays.asList(m.kind(), a, b, m.value())));
        }
        try { return new JSONObject().put("text", t.toString()).put("format", l).toString(); } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static SpannableStringBuilder read(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        SpannableStringBuilder t = new SpannableStringBuilder(o.getString("text"));
        JSONArray l = o.optJSONArray("format");
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONArray m = l.getJSONArray(i);
            int a = m.getInt(1), b = m.getInt(2);
            if (a >= 0 && a < b && b <= t.length()) set(t, m.getString(0), m.get(3), a, b);
        }
        return t;
    }

    // ------------------------------------------------------------------ Dateien

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "notes");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        pics = d;
        return d;
    }

    /** Bild speichern; Rückgabe: Name. */
    static String picture(Context c, android.graphics.Bitmap b) throws IOException {
        long n = System.currentTimeMillis();
        File f;
        for (int i = 0; (f = new File(dir(c), n + "-" + i + ".jpg")).exists(); ) i++;
        try (FileOutputStream o = new FileOutputStream(f)) {
            if (!b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, o)) throw new IOException("Bild lässt sich nicht speichern");
        }
        return f.getName();
    }

    /** Bilder löschen, die in keiner Notiz mehr vorkommen (nur solange noch nichts rückgängig zu machen ist). */
    static void clean(Context c) throws IOException {
        File[] l = dir(c).listFiles((d, n) -> n.matches(PIC_NAME));
        if (l == null || l.length == 0) return;
        StringBuilder all = new StringBuilder();
        for (File f : all(c)) all.append(load(f));
        for (File f : l) if (all.indexOf("\"" + f.getName() + "\"") < 0) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** Die eine Notiz bis Version 3.7 (note.txt) übernehmen; die alte Datei bleibt als note.alt liegen. */
    static void migrate(Context c) throws IOException {
        File old = new File(c.getFilesDir(), "note.txt");
        if (!old.isFile()) return;
        String t = new String(new AtomicFile(old).readFully(), StandardCharsets.UTF_8);
        if (!t.trim().isEmpty()) save(new File(dir(c), old.lastModified() + ".json"), write(new SpannableStringBuilder(t)));
        if (!old.renameTo(new File(c.getFilesDir(), "note.alt"))) throw new IOException("Alte Notiz lässt sich nicht umbenennen");
    }

    /** Neueste zuerst. */
    static List<File> all(Context c) {
        File[] f = dir(c).listFiles((d, n) -> n.matches(NAME));
        List<File> l = new ArrayList<>(f == null ? new ArrayList<>() : Arrays.asList(f));
        l.sort((x, y) -> Long.compare(id(y), id(x)));
        return l;
    }

    static long id(File f) { return Long.parseLong(f.getName().replace(".json", "")); }

    static File fresh(Context c) {
        long n = System.currentTimeMillis();
        while (new File(dir(c), n + ".json").exists()) n++;
        return new File(dir(c), n + ".json");
    }

    static String load(File f) throws IOException { return new String(new AtomicFile(f).readFully(), StandardCharsets.UTF_8); }

    static void save(File f, String json) throws IOException {
        AtomicFile a = new AtomicFile(f);
        FileOutputStream o = a.startWrite();
        try {
            o.write(json.getBytes(StandardCharsets.UTF_8));
            a.finishWrite(o);
        } catch (IOException e) {
            a.failWrite(o);
            throw e;
        }
    }

    /** Erste Zeile mit Text. */
    static String title(CharSequence t) {
        for (String l : t.toString().replace(OBJ, "").split("\n", 50)) {
            String x = l.replaceFirst("^\\s*(•|\\d+\\.)\\s*", "").trim();
            if (!x.isEmpty()) return x.length() > 60 ? x.substring(0, 60) + "…" : x;
        }
        return t.toString().contains(OBJ) ? "Bild" : "Neue Notiz";
    }
}
