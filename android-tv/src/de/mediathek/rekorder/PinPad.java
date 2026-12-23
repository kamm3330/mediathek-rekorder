package de.mediathek.rekorder;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Zahlenfeld 1–9 (3 × 3) für eine vierstellige PIN, bedienbar mit dem Steuerkreuz oder den Zifferntasten. */
final class PinPad extends LinearLayout {
    interface Done { void entered(String pin); }

    private static final int LENGTH = 4;
    private final TextView head, note;
    private final TextView[] dots = new TextView[LENGTH];
    private final Button[] keys = new Button[9];
    private final LinearLayout extra;
    private final StringBuilder pin = new StringBuilder();
    private final Handler h = new Handler(Looper.getMainLooper());
    private Done done;

    PinPad(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setClipChildren(false);
        setClipToPadding(false);
        head = Ui.text(c, "", 21, Ui.TEXT, true);
        head.setGravity(Gravity.CENTER);
        addView(head, Ui.lp(c, -1, -2, 0, 0, 0, 0, 10));
        LinearLayout d = Ui.row(c);
        d.setGravity(Gravity.CENTER);
        for (int i = 0; i < LENGTH; i++) {
            dots[i] = Ui.text(c, "", 26, Ui.TEXT, true);
            dots[i].setGravity(Gravity.CENTER);
            dots[i].setIncludeFontPadding(false);
            dots[i].setBackground(Ui.shape(c, Ui.PANEL, Ui.TILE_LINE));
            d.addView(dots[i], Ui.lp(c, 46, 46, 0, 5, 0, 5, 0));
        }
        addView(d, Ui.lp(c, -1, -2, 0, 0, 0, 0, 14));
        for (int row = 0; row < 3; row++) {
            LinearLayout r = Ui.row(c);
            r.setGravity(Gravity.CENTER);
            for (int k = 0; k < 3; k++) {
                int n = row * 3 + k;
                Button b = Ui.button(c, String.valueOf(n + 1), () -> digit(n + 1));
                b.setTextSize(24);
                b.setPadding(0, 0, 0, 0);
                b.setId(View.generateViewId());
                keys[n] = b;
                r.addView(b, Ui.lp(c, 76, 54, 0, 5, 5, 5, 5));
            }
            keys[row * 3 + 2].setNextFocusRightId(keys[row * 3 + 2].getId());
            addView(r, Ui.lp(c, -1, -2, 0, 0, 0, 0, 0));
        }
        extra = Ui.row(c);
        extra.setGravity(Gravity.CENTER);
        addView(extra, Ui.lp(c, -1, -2, 0, 0, 10, 0, 0));
        note = Ui.text(c, "", 14, Ui.MUTED, false);
        note.setGravity(Gravity.CENTER);
        addView(note, Ui.lp(c, -1, -2, 0, 0, 10, 0, 0));
    }

    /** Neue Eingabe beginnen. */
    void ask(String title, String text, Done d) {
        done = d;
        pin.setLength(0);
        head.setText(title);
        note(text, false);
        paint();
    }

    void note(String text, boolean bad) {
        note.setText(text);
        note.setTextColor(bad ? Ui.BAD : Ui.MUTED);
    }

    /** Zusätzliche Knöpfe unter dem Zahlenfeld. */
    void buttons(Button... b) {
        extra.removeAllViews();
        for (Button x : b) {
            x.setTextSize(13);
            extra.addView(x, Ui.lp(getContext(), -2, 38, 0, 5, 0, 5, 0));
        }
        if (b.length > 0) Ui.trapEnds(b[0], b[b.length - 1]);
    }

    void focus() { keys[4].requestFocus(); }

    /** Letzte Ziffer löschen; false = es war keine mehr da. */
    boolean delete() {
        if (pin.length() == 0) return false;
        pin.setLength(pin.length() - 1);
        paint();
        return true;
    }

    private void digit(int n) {
        if (pin.length() >= LENGTH || done == null) return;
        pin.append(n);
        paint();
        if (pin.length() < LENGTH) return;
        String p = pin.toString();
        h.postDelayed(() -> { // die vierte Ziffer noch kurz zeigen
            if (!p.contentEquals(pin)) return;
            pin.setLength(0);
            paint();
            done.entered(p);
        }, 150);
    }

    private void paint() { for (int i = 0; i < LENGTH; i++) dots[i].setText(i < pin.length() ? "●" : ""); }

    boolean key(int k) {
        if (k >= KeyEvent.KEYCODE_1 && k <= KeyEvent.KEYCODE_9) { digit(k - KeyEvent.KEYCODE_0); return true; }
        if (k >= KeyEvent.KEYCODE_NUMPAD_1 && k <= KeyEvent.KEYCODE_NUMPAD_9) { digit(k - KeyEvent.KEYCODE_NUMPAD_0); return true; }
        return k == KeyEvent.KEYCODE_DEL && delete();
    }
}
