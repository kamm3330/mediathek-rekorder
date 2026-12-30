package de.mediathek.rekorder;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Menüpunkte der linken Leiste: eigene Reihenfolge und ausgeblendete Punkte (Einstellungen → „Menü links anordnen“). */
final class MenuBar {
    private MenuBar() {}

    private static final String ORDER = "menuOrder", HIDDEN = "menuHidden";

    /** Ändert sich mit Reihenfolge und Auswahl. */
    static String key(Context c) { return Prefs.sp(c).getString(ORDER, "") + "|" + Prefs.sp(c).getString(HIDDEN, ""); }

    private static List<Integer> list(Context c, String k) {
        List<Integer> r = new ArrayList<>();
        for (String s : Prefs.sp(c).getString(k, "").split(",")) {
            try {
                int i = Integer.parseInt(s.trim());
                if (i >= 0 && i < HomeActivity.LABELS.length && !r.contains(i)) r.add(i);
            } catch (NumberFormatException ignored) { }
        }
        return r;
    }

    /** Alle Menüpunkte in der eingestellten Reihenfolge. Neue aus späteren Versionen stehen hinter ihrem üblichen Vorgänger. */
    static List<Integer> order(Context c) {
        List<Integer> r = list(c, ORDER);
        for (int k = 0; k < HomeActivity.ORDER.length; k++) {
            int i = HomeActivity.ORDER[k];
            if (!r.contains(i)) r.add(k == 0 ? 0 : r.indexOf(HomeActivity.ORDER[k - 1]) + 1, i);
        }
        return r;
    }

    static Set<Integer> hidden(Context c) {
        Set<Integer> h = new HashSet<>(list(c, HIDDEN));
        if (h.size() >= HomeActivity.LABELS.length) h.clear(); // nie alles ausblenden
        return h;
    }

    private static void save(Context c, List<Integer> order, Set<Integer> hidden) {
        StringBuilder o = new StringBuilder(), h = new StringBuilder();
        for (int i : order) o.append(o.length() == 0 ? "" : ",").append(i);
        for (int i : order) if (hidden.contains(i)) h.append(h.length() == 0 ? "" : ",").append(i);
        Prefs.sp(c).edit().putString(ORDER, o.toString()).putString(HIDDEN, h.toString()).apply();
    }

    static String summary(Context c) {
        int h = hidden(c).size();
        return h == 0 ? "alle sichtbar" : h + " ausgeblendet";
    }

    // ------------------------------------------------------------------ Bearbeiten

    static void edit(Activity a, Runnable done) { new Editor(a, done).show(); }

    private static final class Editor {
        final Activity a;
        final Runnable done;
        final List<Integer> order;
        final Set<Integer> hidden;
        final List<LinearLayout> rows = new ArrayList<>();
        /** Zeile, die gerade verschoben wird, oder -1. */
        int moving = -1;
        TextView hint, count;
        Dialog d;

        Editor(Activity a, Runnable done) {
            this.a = a;
            this.done = done;
            order = order(a);
            hidden = hidden(a);
        }

        void show() {
            LinearLayout p = Ui.col(a);
            p.setBackground(Ui.background());
            p.setPadding(Ui.dp(a, 36), Ui.dp(a, 20), Ui.dp(a, 36), Ui.dp(a, 16));
            p.addView(Ui.text(a, "Einstellungen · Menü links anordnen", 23, Ui.TEXT, true), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));
            LinearLayout body = Ui.row(a);
            LinearLayout list = Ui.col(a);
            for (int i = 0; i < order.size(); i++) { rows.add(row(i)); list.addView(rows.get(i), Ui.lp(a, -1, -2, 0, 0, 0, 0, 2)); }
            ScrollView sv = new ScrollView(a);
            sv.setFocusable(false);
            sv.addView(list);
            body.addView(sv, Ui.lp(a, 0, -1, 1, 0, 0, 28, 0));

            LinearLayout right = Ui.col(a);
            count = Ui.text(a, "", 17, Ui.TEXT, true);
            right.addView(count, Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));
            hint = Ui.text(a, "", 16, Ui.TEXT, false);
            hint.setLineSpacing(0, 1.2f);
            right.addView(hint, Ui.lp(a, -1, 0, 1, 0, 0, 0, 10));
            Button ok = Ui.button(a, "Fertig", () -> d.dismiss());
            right.addView(ok, Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));
            right.addView(Ui.button(a, "Alle einblenden", () -> { hidden.clear(); changed(); }), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));
            right.addView(Ui.button(a, "Übliche Reihenfolge", () -> {
                order.clear();
                for (int i : HomeActivity.ORDER) order.add(i);
                changed();
            }), Ui.lp(a, -1, -2, 0, 0, 0, 0, 0));
            body.addView(right, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
            p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));

            d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            d.setContentView(p);
            d.setOnKeyListener((x, k, e) -> { // Zurück beim Verschieben: nur ablegen
                if (k != KeyEvent.KEYCODE_BACK || moving < 0) return false;
                if (e.getAction() == KeyEvent.ACTION_UP) move(-1);
                return true;
            });
            d.setOnDismissListener(x -> done.run());
            bindAll();
            d.show();
            rows.get(0).requestFocus();
        }

        private void changed() {
            save(a, order, hidden);
            bindAll();
        }

        private LinearLayout row(int pos) {
            LinearLayout r = Ui.row(a);
            r.setPadding(Ui.dp(a, 12), Ui.dp(a, 6), Ui.dp(a, 12), Ui.dp(a, 6));
            r.setBackground(Ui.sel(a));
            TextView box = Ui.text(a, "", 19, Ui.TEXT, true);
            r.addView(box, Ui.lp(a, 30, -2, 0, 0, 0, 8, 0));
            ImageView ic = new ImageView(a);
            Ui.tint(ic);
            r.addView(ic, Ui.lp(a, 22, 22, 0, 0, 0, 12, 0));
            r.addView(Ui.line(a, 17, Ui.TEXT, false), Ui.lp(a, 0, -2, 1, 0, 0, 0, 0));
            r.addView(Ui.text(a, "", 16, Ui.TEXT, true));
            r.setFocusable(true);
            r.setClickable(true);
            r.setOnClickListener(v -> {
                if (moving >= 0) { move(-1); return; }
                int i = order.get(pos);
                if (!hidden.remove(i)) {
                    if (hidden.size() >= order.size() - 1) { Toast.makeText(a, "Mindestens ein Menüpunkt muss sichtbar bleiben", Toast.LENGTH_SHORT).show(); return; }
                    hidden.add(i);
                }
                changed();
            });
            r.setOnLongClickListener(v -> { move(moving >= 0 ? -1 : pos); return true; });
            r.setOnFocusChangeListener((v, f) -> bind(pos));
            r.setOnKeyListener((v, k, e) -> {
                boolean up = k == KeyEvent.KEYCODE_DPAD_UP, down = k == KeyEvent.KEYCODE_DPAD_DOWN, side = k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
                boolean page = k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_CHANNEL_DOWN;
                if (moving < 0 && page) {
                    if (e.getAction() == KeyEvent.ACTION_DOWN) rows.get(Math.max(0, Math.min(rows.size() - 1, pos + (k == KeyEvent.KEYCODE_CHANNEL_UP ? -8 : 8)))).requestFocus();
                    return true;
                }
                if (moving < 0 || !up && !down && !side && !page) return false;
                if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
                if (side) { move(-1); return true; }
                int to = Math.max(0, Math.min(order.size() - 1, pos + (up ? -1 : down ? 1 : k == KeyEvent.KEYCODE_CHANNEL_UP ? -8 : 8)));
                if (to == pos) return true;
                order.add(to, order.remove(pos));
                moving = to;
                changed();
                rows.get(to).requestFocus();
                return true;
            });
            return r;
        }

        private void move(int pos) { moving = pos; bindAll(); }

        private void bindAll() {
            for (int i = 0; i < rows.size(); i++) bind(i);
            count.setText((order.size() - hidden.size()) + " von " + order.size() + " Menüpunkten sichtbar");
            hint.setText(moving >= 0 ? "„" + HomeActivity.LABELS[order.get(moving)] + "“ wird verschoben:\n\n▲▼: Platz wählen (Kanal ▲▼: 8 Plätze)\nOK: ablegen"
                    : "OK: Haken setzen (sichtbar) oder entfernen (ausgeblendet)\n\nOK lang: Menüpunkt aufnehmen, dann mit ▲▼ verschieben und mit OK ablegen\n\nKanal ▲▼: schneller blättern\n►: zu den Knöpfen\n\n"
                    + "Änderungen gelten sofort. Zahnrad und Lupe bleiben immer sichtbar.");
        }

        private void bind(int pos) {
            LinearLayout r = rows.get(pos);
            int i = order.get(pos);
            boolean off = hidden.contains(i), f = r.hasFocus();
            ((TextView) r.getChildAt(0)).setText(off ? "☐" : "☑");
            ((ImageView) r.getChildAt(1)).setImageResource(HomeActivity.ICONS[i]);
            TextView t = (TextView) r.getChildAt(2);
            t.setText(HomeActivity.LABELS[i]);
            ((TextView) r.getChildAt(3)).setText(moving == pos ? "▲▼ verschieben" : "");
            for (int k = 0; k < 4; k++) if (k != 1) ((TextView) r.getChildAt(k)).setTextColor(f ? Ui.ON_ACCENT : off ? Ui.MUTED : Ui.TEXT);
            r.getChildAt(1).setAlpha(off ? 0.45f : 1f);
        }
    }
}
