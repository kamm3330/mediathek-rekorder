package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import de.mediathek.rekorder.core.Ipp;
import de.mediathek.rekorder.core.Sftp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Drucken: Drucker im Netz suchen, Auftrag einstellen und das PDF per IPP senden. */
final class Printing {
    private Printing() {}

    private static final String KEY = "printer";

    static Ipp.Printer saved(Context c) {
        String s = Prefs.sp(c).getString(KEY, "");
        return s.isEmpty() ? null : Ipp.Printer.parse(s);
    }

    /** Liefert (im Hintergrund aufgerufen) das zu druckende PDF; die Datei wird danach gelöscht. */
    interface Source {
        File pdf() throws Exception;
        /** Text dazu für die Zwischenablage oder null (nur als Bild). */
        default CharSequence text() { return null; }
    }

    static Source source(Source s, CharSequence text) {
        return new Source() {
            @Override public File pdf() throws Exception { return s.pdf(); }
            @Override public CharSequence text() { return text; }
        };
    }

    private static final String CLIP = "In die Zwischenablage drucken (für Note, DIN A4)";

    // ------------------------------------------------------------------ Drucker suchen

    /** Drucker suchen und auswählen (wird gemerkt). */
    static void choose(Activity a, Consumer<Ipp.Printer> done) {
        AlertDialog wait = new AlertDialog.Builder(a).setTitle("Drucker").setMessage("Suche Drucker im Netz …").setNegativeButton("Abbrechen", null).create();
        wait.show();
        List<Ipp.Printer> found = new ArrayList<>();
        Runnable stop = discover(a, found);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            stop.run();
            if (!Ui.alive(a) || !wait.isShowing()) return; // abgebrochen
            wait.dismiss();
            String[] t = new String[found.size() + 2];
            for (int i = 0; i < found.size(); i++) t[i] = found.get(i).name + "   (" + found.get(i).host + ")";
            t[t.length - 2] = "Adresse eingeben …";
            t[t.length - 1] = "Noch einmal suchen";
            Ui.menu(a, found.isEmpty() ? "Kein Drucker gefunden (ist er eingeschaltet?)" : "Welcher Drucker?", t, i -> {
                if (i < found.size()) use(a, found.get(i), done);
                else if (i == found.size()) address(a, done);
                else choose(a, done);
            });
        }, 5000);
    }

    private static void use(Activity a, Ipp.Printer p, Consumer<Ipp.Printer> done) {
        Prefs.sp(a).edit().putString(KEY, p.id()).apply();
        done.accept(p);
    }

    private static void address(Activity a, Consumer<Ipp.Printer> done) {
        EditText e = Ui.edit(a, "192.168.0.42 oder ipp://192.168.0.42:631/printers/Name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        Ipp.Printer old = saved(a);
        if (old != null) e.setText(old.address());
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(e);
        new AlertDialog.Builder(a).setTitle("Adresse des Druckers (IPP)").setView(box).setPositiveButton("Übernehmen", (x, w) -> {
            Ipp.Printer p = Ipp.Printer.parse(e.getText().toString());
            if (p == null) Ui.message(a, "Ungültige Adresse", "Beispiel: 192.168.0.42 oder ipp://192.168.0.42:631/printers/Name");
            else use(a, p, done);
        }).setNegativeButton("Abbrechen", null).show();
        e.requestFocus();
    }

    /** Suche per mDNS (_ipp._tcp). Alles im UI-Thread; Android löst immer nur einen Namen gleichzeitig auf. */
    private static Runnable discover(Activity a, List<Ipp.Printer> found) {
        NsdManager nsd = (NsdManager) a.getSystemService(Context.NSD_SERVICE);
        Handler h = new Handler(Looper.getMainLooper());
        WifiManager wm = (WifiManager) a.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock lock = wm == null ? null : wm.createMulticastLock("drucker");
        if (lock != null) { lock.setReferenceCounted(false); lock.acquire(); }
        ArrayDeque<NsdServiceInfo> queue = new ArrayDeque<>();
        boolean[] busy = {false}, over = {false};
        Runnable[] next = new Runnable[1];
        next[0] = () -> {
            if (busy[0] || over[0] || queue.isEmpty()) return;
            busy[0] = true;
            nsd.resolveService(queue.poll(), new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo i, int code) { h.post(() -> { busy[0] = false; next[0].run(); }); }
                @Override public void onServiceResolved(NsdServiceInfo i) {
                    h.post(() -> {
                        busy[0] = false;
                        Ipp.Printer p = printer(i);
                        if (p != null && !over[0]) {
                            boolean known = false;
                            for (Ipp.Printer x : found) if (x.address().equals(p.address())) known = true;
                            if (!known) { found.add(p); lookup(i, p, h); }
                        }
                        next[0].run();
                    });
                }
            });
        };
        NsdManager.DiscoveryListener l = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo i) { h.post(() -> { queue.add(i); next[0].run(); }); }
            @Override public void onServiceLost(NsdServiceInfo i) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onStartDiscoveryFailed(String t, int code) { }
            @Override public void onStopDiscoveryFailed(String t, int code) { }
        };
        try { nsd.discoverServices("_ipp._tcp", NsdManager.PROTOCOL_DNS_SD, l); } catch (Exception ignored) { /* Adresse lässt sich eingeben */ }
        return () -> {
            over[0] = true;
            try { nsd.stopServiceDiscovery(l); } catch (Exception ignored) { }
            if (lock != null) lock.release();
        };
    }

    private static Ipp.Printer printer(NsdServiceInfo i) {
        java.net.InetAddress host = i.getHost();
        // IPv4 bevorzugen: verbindungslokale IPv6-Adressen (fe80…) taugen nicht zum Merken
        if (android.os.Build.VERSION.SDK_INT >= 34) for (java.net.InetAddress x : i.getHostAddresses()) if (x instanceof java.net.Inet4Address) { host = x; break; }
        if (host == null) return null;
        Ipp.Printer p = new Ipp.Printer();
        p.host = host.getHostAddress();
        p.port = i.getPort();
        byte[] rp = i.getAttributes().get("rp");
        if (rp != null && rp.length > 0) p.path = new String(rp, StandardCharsets.UTF_8);
        p.name = i.getServiceName().replace("\\032", " ").replace('|', ' ').replace('_', ' ').trim();
        return p;
    }

    /** Manche Geräte melden nur IPv6: IPv4 über den Rechnernamen in der Verwaltungs-Adresse (http://name.local:631/…) nachschlagen. */
    private static void lookup(NsdServiceInfo i, Ipp.Printer p, Handler h) {
        byte[] url = i.getAttributes().get("adminurl");
        if (!p.host.contains(":") || url == null) return;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("//([^/:]+\\.local)\\b").matcher(new String(url, StandardCharsets.UTF_8));
        if (!m.find()) return;
        new Thread(() -> {
            String v4 = de.mediathek.rekorder.core.Mdns.ipv4(m.group(1));
            if (v4 != null) h.post(() -> p.host = v4);
        }, "mdns").start();
    }

    // ------------------------------------------------------------------ Auftrag

    /** page = angezeigte Seite (1-basiert), pages = 0: Text ohne feste Seiten. */
    static void start(Activity a, String title, int page, int pages, Source src) {
        Ipp.Printer p = saved(a);
        if (p == null) { // die Zwischenablage geht auch ohne Drucker
            Ui.menu(a, "Drucken – " + title, new String[]{"Drucker suchen …", CLIP, "Abbrechen"}, i -> {
                if (i == 0) choose(a, x -> ask(a, title, page, pages, src, x));
                else if (i == 1) Clip.print(a, title, src, 0, 0);
            });
        }
        else ask(a, title, page, pages, src, p);
    }

    private static void ask(Activity a, String title, int page, int pages, Source src, Ipp.Printer p) {
        AlertDialog wait = new AlertDialog.Builder(a).setTitle("Drucken").setMessage("Frage „" + p.name + "“ ab …").setNegativeButton("Abbrechen", null)
                .setNeutralButton("Zwischenablage", (x, w) -> Clip.print(a, title, src, 0, 0)).create();
        wait.show();
        new Thread(() -> {
            Ipp.Info r = null;
            String err = null;
            try {
                r = Ipp.info(p);
                if (!r.pdf) err = "„" + p.name + "“ nimmt keine PDF-Dateien direkt an. Ein Druckserver (CUPS) im Netz kann das übernehmen.";
                else if (!r.accepting) err = "„" + p.name + "“ nimmt zurzeit keine Aufträge an.";
            } catch (Exception e) { err = Sftp.explain(e); }
            final Ipp.Info info = r;
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a) || !wait.isShowing()) return;
                wait.dismiss();
                if (error == null) { menu(a, title, page, pages, src, p, info, new Ipp.Options(), 0); return; }
                Ui.show(new AlertDialog.Builder(a).setTitle("Drucken nicht möglich").setMessage(error)
                        .setPositiveButton("Anderer Drucker …", (x, w) -> choose(a, n -> ask(a, title, page, pages, src, n))).setNegativeButton("Schließen", null)
                        .setNeutralButton("Zwischenablage", (x, w) -> Clip.print(a, title, src, 0, 0)));
            });
        }, "drucker").start();
    }

    private static void menu(Activity a, String title, int page, int pages, Source src, Ipp.Printer p, Ipp.Info can, Ipp.Options o, int sel) {
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        java.util.function.IntConsumer again = i -> menu(a, title, page, pages, src, p, can, o, i);
        String what = o.from == 0 ? pages > 0 ? "alle " + pages + " Seiten" : "ganzes Dokument" : o.from == o.to ? "Seite " + o.from : "Seiten " + o.from + "–" + o.to;
        if (pages == 1) what = "1 Seite";
        t.add("▶ Jetzt drucken: " + what + (o.copies > 1 ? ", " + o.copies + " Exemplare" : ""));
        r.add(() -> send(a, title, src, p, can, o));
        if (pages > 1 && can.pages) {
            t.add("Seiten: " + (o.from == 0 ? "alle" : o.from == o.to ? String.valueOf(o.from) : o.from + "–" + o.to));
            r.add(() -> Ui.menu(a, "Welche Seiten?", new String[]{"Alle Seiten", "Nur die angezeigte Seite (" + page + ")", "Von – bis …"}, i -> {
                if (i == 2) { range(a, pages, o, () -> again.accept(1)); return; }
                o.from = o.to = i == 0 ? 0 : page;
                again.accept(0);
            }));
        }
        t.add(CLIP);
        r.add(() -> Clip.print(a, title, src, o.from, o.to));
        int shot = t.size();
        t.add("Screenshot drucken (Bildschirm, nach 2 Sekunden)");
        r.add(() -> screenshot(a, p, can, o));
        t.add("Exemplare: " + o.copies);
        int c = shot + 1;
        r.add(() -> {
            String[] n = new String[10];
            for (int i = 0; i < n.length; i++) n[i] = String.valueOf(i + 1);
            Ui.choose(a, "Exemplare", n, o.copies - 1, i -> { o.copies = i + 1; again.accept(c); });
        });
        if (can.duplex) {
            t.add("Doppelseitig: " + (o.duplex ? "ja" : "nein"));
            int k = t.size() - 1;
            r.add(() -> { o.duplex = !o.duplex; again.accept(k); });
        }
        if (can.color) {
            t.add("Farbe: " + (o.gray ? "schwarzweiß" : "farbig"));
            int k = t.size() - 1;
            r.add(() -> { o.gray = !o.gray; again.accept(k); });
        }
        t.add("Anderer Drucker …");
        r.add(() -> choose(a, n -> ask(a, title, page, pages, src, n)));
        t.add("Abbrechen");
        r.add(() -> { });
        Ui.menu(a, p.name + (can.state == 5 ? " (angehalten!)" : "") + " – " + title, t.toArray(new String[0]), sel, i -> r.get(i).run());
    }

    private static void range(Activity a, int pages, Ipp.Options o, Runnable done) {
        EditText f = Ui.edit(a, "von", InputType.TYPE_CLASS_NUMBER), l = Ui.edit(a, "bis", InputType.TYPE_CLASS_NUMBER);
        f.setText(String.valueOf(Math.max(1, o.from)));
        l.setText(String.valueOf(o.to == 0 ? pages : o.to));
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(Ui.text(a, "Von Seite", 13, Ui.MUTED, false));
        box.addView(f);
        box.addView(Ui.text(a, "bis Seite (von " + pages + ")", 13, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        box.addView(l);
        new AlertDialog.Builder(a).setTitle("Seiten").setView(box).setPositiveButton("OK", (x, w) -> {
            try {
                int from = Integer.parseInt(f.getText().toString().trim()), to = Integer.parseInt(l.getText().toString().trim());
                if (from >= 1 && to >= from && from <= pages) {
                    o.from = from;
                    o.to = Math.min(to, pages);
                } else {
                    Toast.makeText(a, "Ungültiger Seitenbereich", Toast.LENGTH_LONG).show();
                }
            } catch (NumberFormatException e) {
                Toast.makeText(a, "Ungültiger Seitenbereich", Toast.LENGTH_LONG).show();
            }
            done.run();
        }).setNegativeButton("Abbrechen", (x, w) -> done.run()).show();
        f.requestFocus();
    }

    private static void send(Activity a, String title, Source src, Ipp.Printer p, Ipp.Info can, Ipp.Options o) {
        Toast.makeText(a, "Wird an „" + p.name + "“ gesendet …", Toast.LENGTH_LONG).show();
        new Thread(() -> {
            String err = null;
            int job = 0;
            File f = null;
            try {
                f = src.pdf();
                job = Ipp.print(p, f, title, o, can);
            } catch (Exception | OutOfMemoryError e) {
                err = e instanceof Exception ? Sftp.explain((Exception) e) : "Dokument ist zu groß";
            } finally {
                if (f != null) //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
            final String error = err;
            final int id = job;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) Ui.message(a, "Nicht gedruckt", error);
                else Toast.makeText(a, "Druckauftrag" + (id > 0 ? " " + id : "") + " von „" + p.name + "“ angenommen", Toast.LENGTH_LONG).show();
            });
        }, "drucken").start();
    }

    // ------------------------------------------------------------------ Inhalt eines Bereichs, Screenshot

    /** Neue Datei für einen Auftrag; Reste abgebrochener Aufträge werden dabei gelöscht. */
    private static File temp(Context c) throws java.io.IOException {
        File d = new File(c.getCacheDir(), "druck");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        File[] old = d.listFiles();
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 3600_000L) //noinspection ResultOfMethodCallIgnored
            f.delete();
        return File.createTempFile("druck", ".pdf", d);
    }

    /**
     * Text und Bild drucken (WIKI, BOOK, MATH, MAPS …): erst das PDF erzeugen, damit die Seitenzahl für die Auswahl bekannt ist.
     * full = Bild auf einer eigenen ersten Seite, pic bzw. image (Adresse) = Bild über dem Text; alles außer title darf null sein.
     */
    static void document(Activity a, String title, String text, Bitmap full, Bitmap pic, String image) { document(a, title, text, full, pic, image, true); }

    /** head = Titel als Überschrift über dem Text (steht sonst nur klein am Seitenende); text darf formatiert sein. */
    static void document(Activity a, String title, CharSequence text, Bitmap full, Bitmap pic, String image, boolean head) {
        Toast.makeText(a, "Druck wird vorbereitet …", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            File f = null;
            int n = 0;
            String err = null;
            try {
                f = temp(a);
                n = pdf(title, text == null ? "" : text, full, pic != null ? pic : image == null ? null : Img.get(image), head, head ? 11 : NotePanel.POINTS, f);
            } catch (Exception | OutOfMemoryError e) {
                err = e instanceof Exception ? Sftp.explain((Exception) e) : "Zu wenig Speicher";
            }
            final File file = f;
            final int pages = n;
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) Ui.message(a, "Drucken nicht möglich", error);
                else start(a, title, 1, pages, source(() -> file, clipText(title, text, head)));
            });
        }, "druck-vorbereiten").start();
    }

    private static CharSequence clipText(String title, CharSequence text, boolean head) {
        if (text == null || text.length() == 0 || !head) return text;
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(title).append("\n\n").append(text); // erst zusammensetzen, sonst wächst das Format mit
        NoteStore.set(b, NoteStore.BOLD, true, 0, title.length());
        NoteStore.set(b, NoteStore.SIZE, 1.5, 0, title.length());
        return b;
    }

    /** Dialog ist schon zu: 2 Sekunden warten, Bildschirm aufnehmen und mit den gewählten Einstellungen drucken. */
    private static void screenshot(Activity a, Ipp.Printer p, Ipp.Info can, Ipp.Options o) {
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(() -> {
            if (!Ui.alive(a)) return;
            capture(a, h, b -> {
                if (!Ui.alive(a)) return;
                if (b == null) { Ui.message(a, "Screenshot nicht möglich", "Der Bildschirm lässt sich gerade nicht aufnehmen."); return; }
                Ipp.Options x = new Ipp.Options();
                x.copies = o.copies;
                x.gray = o.gray;
                send(a, "Screenshot", () -> {
                    File f = temp(a);
                    pdf("Screenshot", "", b, null, false, 11, f);
                    return f;
                }, p, can, x);
            });
        }, 2000);
    }

    /** Fensterinhalt samt Video- und 3D-Flächen, die in eigenen Ebenen unter dem Fenster liegen. */
    static void capture(Activity a, Handler h, Consumer<Bitmap> done) {
        android.view.View root = a.getWindow().getDecorView();
        int w = root.getWidth(), ht = root.getHeight();
        if (w <= 0 || ht <= 0) { done.accept(null); return; }
        List<android.view.SurfaceView> layers = new ArrayList<>();
        surfaces(root, layers);
        Bitmap all = Bitmap.createBitmap(w, ht, Bitmap.Config.ARGB_8888);
        all.eraseColor(0xFF000000);
        android.graphics.Canvas c = new android.graphics.Canvas(all);
        layer(a, h, layers, 0, c, () -> {
            Bitmap win = Bitmap.createBitmap(w, ht, Bitmap.Config.ARGB_8888);
            try {
                android.view.PixelCopy.request(a.getWindow(), win, res -> {
                    if (res != android.view.PixelCopy.SUCCESS) { done.accept(null); return; }
                    c.drawBitmap(win, 0, 0, null);
                    done.accept(all);
                }, h);
            } catch (IllegalArgumentException e) { done.accept(null); } // Fenster gerade nicht sichtbar
        });
    }

    private static void layer(Activity a, Handler h, List<android.view.SurfaceView> l, int i, android.graphics.Canvas c, Runnable next) {
        if (i >= l.size()) { next.run(); return; }
        android.view.SurfaceView v = l.get(i);
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        int[] at = new int[2];
        v.getLocationInWindow(at);
        try {
            android.view.PixelCopy.request(v, b, res -> {
                if (res == android.view.PixelCopy.SUCCESS) c.drawBitmap(b, at[0], at[1], null);
                layer(a, h, l, i + 1, c, next);
            }, h);
        } catch (IllegalArgumentException e) { layer(a, h, l, i + 1, c, next); } // z. B. geschütztes Video
    }

    private static void surfaces(android.view.View v, List<android.view.SurfaceView> l) {
        if (v.getVisibility() != android.view.View.VISIBLE) return;
        if (v instanceof android.view.SurfaceView && v.getWidth() > 0 && v.getHeight() > 0 && ((android.view.SurfaceView) v).getHolder().getSurface().isValid()) l.add((android.view.SurfaceView) v);
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) surfaces(((android.view.ViewGroup) v).getChildAt(i), l);
    }

    /**
     * Ansicht fürs Papier zeichnen: k-fach vergrößert und umgekehrt (dunkler Grund wird weiß, helle Schrift schwarz), Farbtöne bleiben.
     * light über 1 hellt auf, damit ein dunkelgrauer Grund ganz weiß wird.
     */
    static Bitmap paper(android.view.View v, float k, float light) {
        int w = Math.round(v.getWidth() * k), h = Math.round(v.getHeight() * k);
        if (w <= 0 || h <= 0) return null;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFF000000);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        c.scale(k, k);
        v.draw(c);
        // umkehren und den Farbkreis um 180° zurückdrehen
        float r = 2 * .213f, g = 2 * .715f, u = 2 * .072f, z = 255 * light, m = -light;
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix(new float[]{
                m * (r - 1), m * g, m * u, 0, z,
                m * r, m * (g - 1), m * u, 0, z,
                m * r, m * g, m * (u - 1), 0, z,
                0, 0, 0, 1, 0});
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint();
        p.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        new android.graphics.Canvas(out).drawBitmap(b, 0, 0, p);
        b.recycle();
        return out;
    }

    // ------------------------------------------------------------------ Text als PDF

    /** Textdokument (Word, Excel …) als A4-PDF, schwarz auf weiß. */
    static void textPdf(String title, String text, File out) throws Exception { pdf(title, text, null, null, false, 11, out); }

    /** A4-PDF; Rückgabe = Seitenzahl. full: eigene erste Seite, Querformat gedreht; pic: über dem Text; head: Titel als Überschrift. */
    private static int pdf(String title, CharSequence text, Bitmap full, Bitmap pic, boolean head, float points, File out) throws Exception {
        int w = 595, h = 842, m = 50, tw = w - 2 * m, no = 0;
        PdfDocument d = new PdfDocument();
        Paint img = new Paint(Paint.FILTER_BITMAP_FLAG);
        try {
            if (full != null) {
                PdfDocument.Page p = d.startPage(new PdfDocument.PageInfo.Builder(w, h, ++no).create());
                android.graphics.Canvas c = p.getCanvas();
                boolean turn = full.getWidth() > full.getHeight();
                int e = 28, bw = turn ? full.getHeight() : full.getWidth(), bh = turn ? full.getWidth() : full.getHeight();
                float k = Math.min((w - 2f * e) / bw, (h - 2f * e) / bh);
                c.translate(w / 2f, h / 2f);
                if (turn) c.rotate(90);
                c.scale(k, k);
                c.drawBitmap(full, -full.getWidth() / 2f, -full.getHeight() / 2f, img);
                d.finishPage(p);
            }
            if (text.length() > 0 || pic != null) {
                TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setTextSize(points);
                tp.setColor(0xFF000000);
                TextPaint hp = new TextPaint(tp);
                hp.setTextSize(17);
                hp.setFakeBoldText(true);
                Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
                small.setTextSize(8);
                small.setColor(0xFF555555);
                StaticLayout l = layout(text, tp, tw, 1.15f), hl = head ? layout(title, hp, tw, 1) : null;
                boolean first = true;
                for (int line = 0; first || line < l.getLineCount(); first = false) {
                    PdfDocument.Page p = d.startPage(new PdfDocument.PageInfo.Builder(w, h, ++no).create());
                    android.graphics.Canvas c = p.getCanvas();
                    c.drawText(TextUtils.ellipsize(title.replace('\n', ' '), new TextPaint(small), tw - 40, TextUtils.TruncateAt.END) + "  ·  " + no, m, h - 25, small);
                    int y = m;
                    if (first && hl != null) {
                        c.save();
                        c.translate(m, y);
                        hl.draw(c);
                        c.restore();
                        y += hl.getHeight() + 10;
                    }
                    if (first && pic != null) {
                        float k = Math.min((float) tw / pic.getWidth(), 300f / pic.getHeight());
                        android.graphics.RectF to = new android.graphics.RectF(m, y, m + pic.getWidth() * k, y + pic.getHeight() * k);
                        c.drawBitmap(pic, null, to, img);
                        y = Math.round(to.bottom) + 12;
                    }
                    if (l.getLineCount() == 0 || text.length() == 0) { d.finishPage(p); break; }
                    int top = l.getLineTop(line), end = line, room = h - m - y;
                    while (end < l.getLineCount() && l.getLineBottom(end) - top <= room) end++;
                    if (!first || end > line) end = Math.max(end, line + 1);
                    if (end > line) {
                        c.translate(m, y - top);
                        c.clipRect(0, top, tw, l.getLineTop(end));
                        l.draw(c);
                    }
                    d.finishPage(p);
                    line = end;
                }
            }
            try (OutputStream o = new FileOutputStream(out)) { d.writeTo(o); }
            return no;
        } finally {
            d.close();
        }
    }

    private static StaticLayout layout(CharSequence t, TextPaint p, int w, float space) {
        return StaticLayout.Builder.obtain(t, 0, t.length(), p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0, space).build();
    }
}
