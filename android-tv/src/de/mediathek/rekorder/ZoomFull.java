package de.mediathek.rekorder;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Vollbild für Dokumentseiten und Bilder: ▲▼ verschieben (am Rand: vorige/nächste Seite), ◄ ► Seite bzw. verschieben,
 * OK: Zoom 1× → 1,5× → 2× → 3×, Kanal ▲▼: Seite, Zurück: schließen.
 */
final class ZoomFull {
    private ZoomFull() {}

    /** Seiten liefern; render läuft im Hintergrund. */
    interface Pager {
        int count();
        Drawable render(int page, int widthPx) throws Exception;
        /** Wird beim Schließen mit der zuletzt gezeigten Seite gerufen. */
        default void closed(int page) { }
        /** Beim Zoomen schärfer neu zeichnen (Dokumentseiten); Bilder nicht neu laden. */
        default boolean rerender() { return true; }
    }

    static Dialog show(Activity a, String title, Pager p, int start) {
        Dialog dlg = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout page = Ui.col(a);
        page.setBackgroundColor(Color.BLACK);
        FrameLayout box = new FrameLayout(a);
        ZoomView z = new ZoomView(a);
        z.fitPage = true; // Zoom 1 = ganze Seite sichtbar
        box.addView(z, new FrameLayout.LayoutParams(-1, -1));
        page.addView(box, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        TextView hint = Ui.line(a, 12, 0xFF8A8A8A, false);
        page.addView(hint, Ui.lp(a, -1, -2, 0, 40, 4, 40, 8));
        int[] cur = {Math.max(0, Math.min(start, p.count() - 1))};
        int[] gen = {0};
        Runnable showHint = () -> hint.setText(title + (p.count() > 1 ? "      Seite " + (cur[0] + 1) + " / " + p.count() : "")
                + "      Zoom " + zoomText(z.zoom()) + "      ▲▼ ◄►: bewegen / blättern      OK: Zoom      Kanal ▲▼: Seite      Zurück: schließen");
                java.util.function.BiConsumer<Integer, Integer> load = (pg, mode) -> { // mode 0: oben, 1: unten, 2: Stelle behalten
            final int my = ++gen[0];
            cur[0] = pg;
            showHint.run();
            int w = Math.min(2400, Math.round(Math.max(800, a.getResources().getDisplayMetrics().widthPixels) * z.zoom()));
            new Thread(() -> {
                Drawable d;
                try {
                    d = p.render(pg, w);
                } catch (Exception | OutOfMemoryError e) {
                    d = null;
                    String m = e.getMessage();
                    a.runOnUiThread(() -> hint.setText("Seite nicht darstellbar: " + m));
                }
                final Drawable dr = d;
                a.runOnUiThread(() -> {
                    if (my != gen[0] || dr == null || !dlg.isShowing()) return;
                    float zoom = z.zoom();
                    z.set(dr);
                    z.setZoom(zoom);
                    if (mode == 1) z.bottom(); else if (mode == 0) z.top();
                });
            }, "seite").start();
        };
        dlg.setContentView(page);
        dlg.setOnKeyListener((x, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) {
                return k != KeyEvent.KEYCODE_BACK;
            }
            int step = Math.max(40, z.getHeight() / 5), side = Math.max(40, z.getWidth() / 5);
            int n = p.count();
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (!z.scroll(0, step) && cur[0] < n - 1 && e.getRepeatCount() == 0) load.accept(cur[0] + 1, 0);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (!z.scroll(0, -step) && cur[0] > 0 && e.getRepeatCount() == 0) load.accept(cur[0] - 1, 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (!(z.wider() && z.scroll(-side, 0)) && cur[0] > 0) load.accept(cur[0] - 1, 0);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (!(z.wider() && z.scroll(side, 0)) && cur[0] < n - 1) load.accept(cur[0] + 1, 0);
                    return true;
                case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    if (cur[0] < n - 1) load.accept(cur[0] + 1, 0);
                    return true;
                case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_MEDIA_REWIND:
                    if (cur[0] > 0) load.accept(cur[0] - 1, 0);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    z.cycleZoom();
                    showHint.run();
                    if (z.zoom() > 1.01f && p.rerender()) load.accept(cur[0], 2); // schärfer neu zeichnen
                    return true;
                default:
                    return false;
            }
        });
        dlg.setOnDismissListener(x -> {
            gen[0]++;
            z.set(null);
            p.closed(cur[0]);
        });
        dlg.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        dlg.show();
        z.requestFocus();
        load.accept(cur[0], 0);
        return dlg;
    }

    static String zoomText(float z) {
        return (z == Math.rint(z) ? String.valueOf((int) z) : String.valueOf(z).replace('.', ',')) + "×";
    }
}
