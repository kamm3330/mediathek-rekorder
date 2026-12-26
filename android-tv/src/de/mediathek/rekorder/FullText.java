package de.mediathek.rekorder;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Vollbild-Leseansicht: schwarzer Hintergrund, weißer Text, Bild in normalen Farben; Titel, Bild und Text scrollen gemeinsam. */
final class FullText {
    private FullText() {}

    /** Knopf mit Vollbild-Symbol. */
    static ImageView button(Activity a, Runnable r) {
        ImageView b = new ImageView(a);
        b.setId(View.generateViewId());
        b.setImageResource(R.drawable.ic_fullscreen);
        b.setImageTintList(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{Ui.ON_ACCENT, Ui.TEXT}));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setContentDescription("Vollbild");
        int p = Ui.dp(a, 8);
        b.setPadding(p, p, p, p);
        b.setBackground(Ui.focusBg(a, Ui.BTN, Ui.ACCENT, 0));
        b.setDefaultFocusHighlightEnabled(false);
        b.setFocusable(true);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    /** image: Adresse oder null. */
    static Dialog show(Activity a, String title, String text, String image) { return show(a, title, text, image, null); }

    /** next: am Textende noch einmal ▼ (z. B. nächstes Kapitel) oder null. */
    static Dialog show(Activity a, String title, String text, String image, Runnable next) {
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout page = Ui.col(a);
        page.setBackgroundColor(Color.BLACK);
        page.setClipChildren(true); // Text nicht über die Hinweiszeile zeichnen

        LinearLayout col = Ui.col(a);
        col.setPadding(Ui.dp(a, 70), Ui.dp(a, 28), Ui.dp(a, 70), Ui.dp(a, 40));
        TextView t = Ui.text(a, title, 26, Color.WHITE, true);
        col.addView(t, Ui.lp(a, -1, -2, 0, 0, 0, 0, 14));
        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setAdjustViewBounds(true);
        img.setMaxHeight(a.getResources().getDisplayMetrics().heightPixels * 2 / 3);
        img.setVisibility(View.GONE);
        col.addView(img, Ui.lp(a, -1, -2, 0, 0, 0, 0, 16));
        if (image != null) Img.load(img, image, 0, Img.BIG, ok -> img.setVisibility(ok ? View.VISIBLE : View.GONE));
        TextView body = Ui.text(a, text, 18, Color.WHITE, false);
        body.setLineSpacing(0, 1.2f);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.rssFont(a) + 2);
        col.addView(body);

        ScrollView sv = new ScrollView(a);
        sv.setFocusable(true);
        sv.setDefaultFocusHighlightEnabled(false);
        sv.setScrollbarFadingEnabled(false);
        sv.addView(col);
        page.addView(sv, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        TextView hint = Ui.text(a, "▲▼: scrollen      Kanal ▲▼: seitenweise      ◄ ►: Schrift kleiner / größer      OK / Zurück: schließen"
                + (next == null ? "" : "      ▼ am Ende: nächstes Kapitel"), 12, 0xFF8A8A8A, false);
        page.addView(hint, Ui.lp(a, -1, -2, 0, 70, 4, 70, 10));

        d.setContentView(page);
        d.setOnKeyListener((x, k, e) -> {
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            int line = Ui.dp(a, 80), side = sv.getHeight() * 9 / 10;
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down && next != null && e.getRepeatCount() == 0 && !sv.canScrollVertically(1)) next.run();
                    else if (down) sv.smoothScrollBy(0, line); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) sv.smoothScrollBy(0, -line); return true;
                case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN:
                    if (down && next != null && e.getRepeatCount() == 0 && !sv.canScrollVertically(1)) next.run();
                    else if (down) sv.smoothScrollBy(0, side); return true;
                case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: if (down) sv.smoothScrollBy(0, -side); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) {
                        Prefs.setRssFont(a, Prefs.rssFont(a) + (k == KeyEvent.KEYCODE_DPAD_LEFT ? -2 : 2));
                        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.rssFont(a) + 2);
                    }
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (!down) d.dismiss();
                    return true;
                default: return false;
            }
        });
        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.show();
        sv.requestFocus();
        return d;
    }
}
