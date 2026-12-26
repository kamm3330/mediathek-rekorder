package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Farbauswahl per Fernbedienung (Farbfelder, Regler, Hex-Wert) und das eigene Farbschema. */
final class ColorDialog {
    private ColorDialog() {}

    static final int[] COLORS = {
            0xFF000000, 0xFF2B2B2B, 0xFF555555, 0xFF888888, 0xFFBBBBBB, 0xFFE6E6E6, 0xFFFFFFFF, 0xFFF6EFD9,
            0xFF7A1010, 0xFFC62828, 0xFFE8590C, 0xFFFFB300, 0xFFFFE066, 0xFF33691E, 0xFF2E9E44, 0xFF9CCC65,
            0xFF004D4D, 0xFF00A79D, 0xFF0A1726, 0xFF12283E, 0xFF1565C0, 0xFF12B2E7, 0xFF6A1B9A, 0xFFD81B60};

    private static View swatch(Activity a, int color, Runnable click) {
        View v = new View(a);
        GradientDrawable on = Ui.shape(a, color, 0), off = Ui.shape(a, color, 0);
        on.setStroke(Ui.dp(a, 4), Ui.on(color) == 0xFFFFFFFF ? 0xFFFFFFFF : 0xFFFF5722);
        off.setStroke(Ui.dp(a, 1), 0x88888888);
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{}, off);
        v.setBackground(s);
        v.setFocusable(true);
        v.setClickable(true);
        v.setContentDescription(String.format("#%06X", color & 0xFFFFFF));
        v.setOnFocusChangeListener((x, f) -> x.animate().scaleX(f ? 1.15f : 1).scaleY(f ? 1.15f : 1).setDuration(90));
        v.setOnClickListener(x -> click.run());
        return v;
    }

    /** Eine Farbe wählen. */
    static void pick(Activity a, String title, int start, IntConsumer ok) {
        int[] cur = {start | 0xFF000000};
        boolean[] busy = {false};
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 10), Ui.dp(a, 20), 0);
        LinearLayout top = Ui.row(a);
        TextView show = Ui.text(a, "Beispiel", 16, 0, true);
        show.setGravity(Gravity.CENTER);
        top.addView(show, Ui.lp(a, 0, 44, 1, 0, 0, 12, 0));
        top.addView(Ui.text(a, "#", 17, Ui.TEXT, false), Ui.lp(a, -2, -2, 0, 0, 0, 4, 0));
        EditText hex = Ui.edit(a, "RRGGBB", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        top.addView(hex, Ui.lp(a, 130, -2, 0, 0, 0, 0, 0));
        SeekBar[] bar = new SeekBar[3];
        TextView[] num = new TextView[3];
        Runnable paint = () -> {
            busy[0] = true;
            show.setBackground(Ui.shape(a, cur[0], 0x88888888));
            show.setTextColor(Ui.on(cur[0]));
            for (int i = 0; i < 3; i++) {
                int v = (cur[0] >> (16 - 8 * i)) & 255;
                bar[i].setProgress(v);
                num[i].setText(String.valueOf(v));
            }
            if (!hex.hasFocus()) hex.setText(String.format("%06X", cur[0] & 0xFFFFFF));
            busy[0] = false;
        };
        for (int r = 0; r < COLORS.length / 8; r++) {
            LinearLayout l = Ui.row(a);
            for (int i = 0; i < 8; i++) {
                int c = COLORS[r * 8 + i];
                l.addView(swatch(a, c, () -> { cur[0] = c; paint.run(); }), Ui.lp(a, 0, 34, 1, 4, 4, 4, 4));
            }
            box.addView(l);
        }
        String[] names = {"Rot", "Grün", "Blau"};
        int[] tint = {0xFFE53935, 0xFF43A047, 0xFF1E88E5};
        for (int i = 0; i < 3; i++) {
            int sh = 16 - 8 * i;
            LinearLayout l = Ui.row(a);
            l.addView(Ui.text(a, names[i], 14, Ui.TEXT, false), Ui.lp(a, 50, -2, 0, 0, 0, 0, 0));
            SeekBar b = bar[i] = new SeekBar(a);
            b.setMax(255);
            b.setKeyProgressIncrement(5);
            b.setProgressTintList(android.content.res.ColorStateList.valueOf(tint[i]));
            b.setThumbTintList(android.content.res.ColorStateList.valueOf(tint[i]));
            b.setBackground(Ui.focusBg(a, 0, 0x44888888, Ui.ACCENT));
            b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                    if (busy[0]) return;
                    cur[0] = cur[0] & ~(255 << sh) | v << sh;
                    paint.run();
                }
                @Override public void onStartTrackingTouch(SeekBar s) { }
                @Override public void onStopTrackingTouch(SeekBar s) { }
            });
            l.addView(b, Ui.lp(a, 0, 30, 1, 0, 0, 8, 0));
            num[i] = Ui.text(a, "", 14, Ui.TEXT, false);
            num[i].setGravity(Gravity.END);
            l.addView(num[i], Ui.lp(a, 34, -2, 0, 0, 0, 0, 0));
            box.addView(l, Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        }
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int i, int c, int n) { }
            @Override public void onTextChanged(CharSequence s, int i, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String t = e.toString().trim().replace("#", "");
                if (busy[0] || !t.matches("[0-9A-Fa-f]{6}")) return;
                cur[0] = 0xFF000000 | Integer.parseInt(t, 16);
                paint.run();
            }
        });
        box.addView(top, Ui.lp(a, -1, -2, 0, 0, 10, 0, 4));
        paint.run();
        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(sv)
                .setPositiveButton("Übernehmen", (x, w) -> ok.accept(cur[0])).setNegativeButton("Abbrechen", null).create();
        d.show();
        box.getChildAt(0).requestFocus();
    }

    /** Eigenes Farbschema: jede Farbe einzeln wählen, rechts die Vorschau. */
    static void scheme(Activity a, Runnable done) {
        int[] c = Prefs.hasOwnColors(a) ? Prefs.ownColors(a) : Ui.currentColors();
        LinearLayout body = Ui.row(a);
        body.setPadding(Ui.dp(a, 20), Ui.dp(a, 10), Ui.dp(a, 20), 0);
        LinearLayout left = Ui.col(a), right = Ui.col(a);
        body.addView(left, Ui.lp(a, 0, -2, 1, 0, 0, 16, 0));
        body.addView(right, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        right.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 12));
        Button[] b = new Button[c.length];
        Runnable paint = () -> {
            for (int i = 0; i < b.length; i++) {
                GradientDrawable g = Ui.shape(a, c[i], 0);
                g.setStroke(Ui.dp(a, 1), 0xFF888888);
                g.setSize(Ui.dp(a, 34), Ui.dp(a, 20));
                b[i].setCompoundDrawablesWithIntrinsicBounds(g, null, null, null);
            }
            right.removeAllViews();
            right.setBackground(Ui.shape(a, c[0], 0x66888888));
            right.addView(Ui.text(a, "Vorschau", 18, c[4], true));
            right.addView(sample(a, "Kachel oder Liste", c[1], c[4]), Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
            right.addView(sample(a, "Gewählter Eintrag", c[3], Ui.on(c[3])), Ui.lp(a, -1, -2, 0, 0, 4, 0, 0));
            right.addView(sample(a, "Knopf", c[2], c[4]), Ui.lp(a, -1, -2, 0, 0, 12, 0, 0));
            right.addView(Ui.text(a, "Nebentext, z. B. Hinweise", 13, c[5], false), Ui.lp(a, -1, -2, 0, 0, 10, 0, 0));
        };
        for (int i = 0; i < b.length; i++) {
            int k = i;
            b[i] = Ui.button(a, Ui.OWN_NAMES[i], () -> pick(a, Ui.OWN_NAMES[k], c[k], v -> { c[k] = v; paint.run(); }));
            b[i].setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            b[i].setCompoundDrawablePadding(Ui.dp(a, 12));
            left.addView(b[i], Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        }
        paint.run();
        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("Eigenes Farbschema").setView(sv)
                .setPositiveButton("Übernehmen", (x, w) -> { Prefs.setOwnColors(a, c); done.run(); })
                .setNeutralButton("Vom jetzigen Schema übernehmen", null).setNegativeButton("Abbrechen", null).create();
        d.show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            System.arraycopy(Ui.currentColors(), 0, c, 0, c.length);
            paint.run();
        });
        b[0].requestFocus();
    }

    private static TextView sample(Activity a, String t, int bg, int fg) {
        TextView v = Ui.text(a, t, 15, fg, false);
        v.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        v.setBackground(Ui.shape(a, bg, 0));
        return v;
    }
}
