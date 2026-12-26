package de.mediathek.rekorder;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PDF aus dem Internet im Vollbild; wird im Zwischenspeicher gehalten und nach 30 Tagen neu geladen. */
final class PdfDialog {
    private final Activity a;
    private final ExecutorService io = Executors.newSingleThreadExecutor(); // PdfRenderer ist nicht threadsicher
    private final ImageView img;
    private final ScrollView scroll;
    private final TextView info;
    private final Dialog d;
    private ParcelFileDescriptor fd;
    private PdfRenderer pdf;
    private int page, pages, gen;

    static void show(Activity a, String url, int page) { new PdfDialog(a, url, page); }

    private PdfDialog(Activity a, String url, int first) {
        this.a = a;
        page = Math.max(0, first - 1);
        FrameLayout f = new FrameLayout(a);
        f.setBackgroundColor(0xFF303030);
        img = new ImageView(a);
        img.setAdjustViewBounds(true);
        scroll = new ScrollView(a);
        scroll.setFocusable(false);
        scroll.addView(img, new ScrollView.LayoutParams(-1, -2));
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(a.getResources().getDisplayMetrics().widthPixels * 3 / 4, -1, Gravity.CENTER_HORIZONTAL);
        f.addView(scroll, l);
        info = Ui.text(a, "Lädt …", 13, Color.WHITE, false);
        info.setBackgroundColor(0xCC000000);
        info.setPadding(Ui.dp(a, 10), Ui.dp(a, 5), Ui.dp(a, 10), Ui.dp(a, 5));
        f.addView(info, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START));
        d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.setContentView(f);
        d.setOnKeyListener((x, k, e) -> e.getAction() == KeyEvent.ACTION_DOWN && key(k));
        d.setOnDismissListener(x -> {
            gen++;
            io.execute(this::close);
            io.shutdown();
        });
        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        d.show();
        io.execute(() -> load(url));
    }

    private void load(String url) {
        File f = new File(a.getCacheDir(), "web-" + Integer.toHexString(url.hashCode()) + ".pdf"), part = new File(f.getPath() + ".part");
        try {
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 30L * 86400_000) {
                try {
                    HttpURLConnection c = Http.open("GET", url, -1, -1);
                    try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(part)) {
                        byte[] b = new byte[65536];
                        long sum = 0;
                        for (int n; (n = in.read(b)) > 0; sum += n) {
                            if (sum > 60L << 20) throw new java.io.IOException("Datei ist zu groß");
                            o.write(b, 0, n);
                        }
                    }
                    if (!part.renameTo(f)) throw new java.io.IOException("Datei lässt sich nicht speichern");
                } catch (Exception e) {
                    if (!f.exists()) throw e; // sonst genügt die ältere Fassung
                }
            }
            fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            pdf = new PdfRenderer(fd);
            pages = pdf.getPageCount();
            page = Math.min(page, pages - 1);
            a.runOnUiThread(() -> go(page, false));
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            a.runOnUiThread(() -> { if (Ui.alive(a)) info.setText("Nicht abrufbar: " + Sftp.explain(e)); });
        }
    }

    private void close() {
        try { if (pdf != null) pdf.close(); if (fd != null) fd.close(); } catch (Exception ignored) { }
        pdf = null;
    }

    private void go(int no, boolean bottom) {
        if (pages == 0 || no < 0 || no >= pages || !d.isShowing()) return;
        page = no;
        int my = ++gen;
        info.setText("Seite " + (no + 1) + " / " + pages + "     ▲▼ scrollen, ◄ ► blättern, Kanal ▲▼ 10 Seiten");
        int w = a.getResources().getDisplayMetrics().widthPixels * 3 / 4;
        io.execute(() -> {
            if (my != gen || pdf == null) return;
            Bitmap b;
            try (PdfRenderer.Page p = pdf.openPage(no)) {
                float s = (float) w / p.getWidth();
                b = Bitmap.createBitmap(w, Math.max(1, Math.round(p.getHeight() * s)), Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.WHITE);
                Matrix m = new Matrix();
                m.setScale(s, s);
                p.render(b, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            }
            a.runOnUiThread(() -> {
                if (my != gen) return;
                img.setImageBitmap(b);
                scroll.post(() -> scroll.scrollTo(0, bottom ? 1 << 20 : 0));
            });
        });
    }

    private boolean key(int k) {
        int h = scroll.getHeight(), max = Math.max(0, img.getHeight() - h);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_DOWN: if (scroll.getScrollY() >= max - 2) go(page + 1, false); else scroll.smoothScrollBy(0, h / 3); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (scroll.getScrollY() <= 2) go(page - 1, true); else scroll.smoothScrollBy(0, -h / 3); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: go(page + 1, false); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: go(page - 1, false); return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: go(Math.min(pages - 1, page + 10), false); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: go(Math.max(0, page - 10), false); return true;
            default: return false;
        }
    }
}
