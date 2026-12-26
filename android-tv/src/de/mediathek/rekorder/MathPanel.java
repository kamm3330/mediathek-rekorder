package de.mediathek.rekorder;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.MathTopics;
import de.mediathek.rekorder.core.Scene;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** MATH: Algebra, Geometrie, Funktionen, Mechanik und Elektrizität zum Ausprobieren. Links die Themen, rechts Zeichnung, Werte zum Verstellen, Rechenweg. */
final class MathPanel extends Panel {
    private final Button[] tabs = new Button[MathTopics.CHAPTERS.length];
    private SimpleList list;
    private SceneView pic;
    private LinearLayout params;
    private TextView text;
    private ScrollView box;
    private Button pdf;
    private MathTopics.Topic cur;
    private double[] v;
    private String term;
    private int chapter;
    private boolean theory;
    /** Zuletzt eingestellte Werte je Thema (bis die App endet). */
    private final Map<MathTopics.Topic, double[]> kept = new HashMap<>();
    private final int[] sel = new int[MathTopics.CHAPTERS.length];
    private final int firstId = View.generateViewId();

    MathPanel(HomeActivity a) { super(a); }

    @Override String title() { return "MATH"; }

    @Override protected View create() {
        term = Prefs.sp(a).getString("mathTerm", "x^2 - 3x + 1");
        chapter = Math.max(0, Math.min(tabs.length - 1, Prefs.sp(a).getInt("mathChapter", 0)));
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        for (int i = 0; i < tabs.length; i++) {
            int n = i;
            tabs[i] = Ui.button(a, MathTopics.CHAPTERS[i], () -> { open(n); list.list.requestFocus(); });
            small(tabs[i]);
            top.addView(tabs[i], Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        }
        top.addView(new View(a), Ui.lp(a, 0, 1, 1, 0, 0, 0, 0));
        pdf = Ui.button(a, "Formeln (PDF)", () -> PdfDialog.show(a, MathTopics.pdf(chapter), cur == null ? 1 : MathTopics.pdfPage(cur)));
        small(pdf);
        Button print = Ui.button(a, "Drucken", this::print);
        small(print);
        top.addView(print, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        top.addView(pdf, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        Ui.trapEnds(tabs[0], pdf);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        LinearLayout body = Ui.row(a);
        body.setClipChildren(true);
        list = new SimpleList(a, (i, r) -> focusParams(), (i, r) -> show((MathTopics.Topic) r.data));
        list.keep = true;
        list.list.setNextFocusRightId(firstId);
        body.addView(list.list, Ui.lp(a, 0, -1, 1, 0, 0, 12, 0));
        LinearLayout right = Ui.col(a);
        right.setClipChildren(true);
        LinearLayout upper = Ui.row(a);
        upper.setClipChildren(true);
        pic = new SceneView(a);
        upper.addView(pic, Ui.lp(a, 0, -1, 1.75f, 0, 0, 10, 0));
        params = Ui.col(a);
        ScrollView ps = new ScrollView(a);
        ps.setFocusable(false);
        ps.addView(params);
        upper.addView(ps, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        right.addView(upper, Ui.lp(a, -1, 0, 1.15f, 0, 0, 0, 8));
        text = Ui.text(a, "", 15, Ui.TEXT, false);
        text.setLineSpacing(0, 1.12f);
        text.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        box = new ScrollView(a);
        box.setId(View.generateViewId());
        box.setBackground(Ui.focusBg(a, Ui.PANEL, Ui.PANEL, Ui.ACCENT));
        box.setDefaultFocusHighlightEnabled(false);
        box.setFocusable(true);
        box.addView(text);
        box.setOnKeyListener((x, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) { box.smoothScrollBy(0, Ui.dp(a, 60)); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_UP && box.getScrollY() > 0) { box.smoothScrollBy(0, -Ui.dp(a, 60)); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_UP) { focusParams(); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT) { list.list.requestFocus(); return true; }
            return k == KeyEvent.KEYCODE_DPAD_RIGHT;
        });
        right.addView(box, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        body.addView(right, Ui.lp(a, 0, -1, 2, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK / ►: Werte ändern      ▲▼: Wert wählen, ◄ ►: verstellen (halten: schneller), OK: Zahl eingeben      Kanal ▲▼: Text      Zurück: Themen", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        open(chapter);
        return p;
    }

    /** Zeichnung, eingestellte Werte, Rechenweg und Erklärung. */
    private void print() {
        if (cur == null) return;
        StringBuilder b = new StringBuilder();
        if (cur.term) b.append("f(x) = ").append(term).append('\n');
        for (int i = 0; i < v.length; i++) b.append(cur.params[i].name).append(" = ").append(MathTopics.n(v[i])).append('\n');
        Printing.document(a, cur.title, b + "\n" + text.getText(), null, Printing.paper(pic, 1.5f, 1.12f), null);
    }

    private void small(Button b) {
        b.setTextSize(14);
        b.setMinHeight(Ui.dp(a, 34));
        b.setMinimumHeight(Ui.dp(a, 34));
        b.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0);
    }

    private void open(int ch) {
        chapter = ch;
        Prefs.sp(a).edit().putInt("mathChapter", ch).apply();
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setText((i == ch ? "● " : "") + MathTopics.CHAPTERS[i]);
        }
        List<SimpleList.Row> r = new ArrayList<>();
        for (MathTopics.Topic t : MathTopics.all()) {
            if (t.chapter != ch) continue;
            SimpleList.Row x = new SimpleList.Row(t.term ? "ƒ" : "•", t.title, "");
            x.data = t;
            r.add(x);
        }
        list.set(r, sel[ch]);
        show((MathTopics.Topic) r.get(Math.min(sel[ch], r.size() - 1)).data);
    }

    private void show(MathTopics.Topic t) {
        if (t.chapter == chapter && list.selected() >= 0) sel[chapter] = list.selected();
        if (t == cur) return;
        cur = t;
        v = kept.get(t);
        if (v == null) {
            v = new double[t.params.length];
            for (int i = 0; i < v.length; i++) v[i] = t.params[i].def;
            kept.put(t, v);
        }
        params.removeAllViews();
        if (t.term) params.addView(row("f(x) = " + term, this::askTerm, null), Ui.lp(a, -1, -2, 0, 0, 0, 0, 4));
        for (int i = 0; i < v.length; i++) {
            int n = i;
            params.addView(row("", () -> askNumber(n), d -> change(n, d)), Ui.lp(a, -1, -2, 0, 0, 0, 0, 4));
        }
        params.addView(row("Vorgabewerte", () -> {
            for (int i = 0; i < v.length; i++) v[i] = cur.params[i].def;
            update();
        }, null), Ui.lp(a, -1, -2, 0, 0, 4, 0, 0));
        params.getChildAt(0).setId(firstId);
        theory = true;
        update();
        box.scrollTo(0, 0);
    }

    private interface Step { void step(double n); }

    /** Zeile in der Werteliste; step null = nur OK. */
    private TextView row(String t, Runnable ok, Step step) {
        TextView r = Ui.line(a, 15, Ui.TEXT, false);
        r.setId(View.generateViewId());
        r.setText(t);
        r.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{Ui.ON_ACCENT, Ui.TEXT}));
        r.setPadding(Ui.dp(a, 10), Ui.dp(a, 5), Ui.dp(a, 8), Ui.dp(a, 5));
        r.setBackground(Ui.focusBg(a, Ui.BTN, Ui.ACCENT, 0));
        r.setDefaultFocusHighlightEnabled(false);
        r.setFocusable(true);
        r.setOnClickListener(x -> ok.run());
        r.setOnKeyListener((x, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            boolean l = k == KeyEvent.KEYCODE_DPAD_LEFT;
            if (step == null) { // hier gibt es nichts zu verstellen
                if (l) list.list.requestFocus();
                return l || k == KeyEvent.KEYCODE_DPAD_RIGHT;
            }
            if (!l && k != KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (k == KeyEvent.KEYCODE_DPAD_DOWN && params.indexOfChild(x) == params.getChildCount() - 1) { box.requestFocus(); return true; }
                return false;
            }
            int n = e.getRepeatCount();
            step.step((l ? -1 : 1) * (n > 60 ? 100 : n > 30 ? 20 : n > 10 ? 4 : 1));
            return true;
        });
        return r;
    }

    private void change(int i, double steps) { put(i, v[i] + steps * cur.params[i].step); }

    private void put(int i, double x) {
        MathTopics.Param q = cur.params[i];
        x = Math.max(q.min, Math.min(q.max, x));
        if (q.step >= 1 && q.max <= 9999 && !cur.term && cur.chapter < MathTopics.PHYSICS) x = Math.round(x); // Anzahl, Ecken, Grad …
        v[i] = Math.round(x * 1e6) / 1e6;
        theory = false;
        update();
    }

    private void update() {
        int first = cur.term ? 1 : 0;
        if (cur.term) ((TextView) params.getChildAt(0)).setText("f(x) = " + term);
        for (int i = 0; i < v.length; i++) {
            TextView b = (TextView) params.getChildAt(i + first);
            String t = "◄ " + cur.params[i].name + " = " + MathTopics.n(v[i]) + " ►";
            b.setTextSize(t.length() > 28 ? 10 : t.length() > 22 ? 12 : 14); // sonst ist der Wert am Ende abgeschnitten
            b.setText(t);
        }
        Scene s = new Scene();
        String r;
        try {
            r = cur.term ? MathTopics.own(term, v, s) : cur.solve(v, s);
        } catch (RuntimeException e) { r = "Mit diesen Werten lässt sich das nicht berechnen."; }
        pic.set(s);
        // beim Auswählen zuerst die Erklärung, beim Verstellen zuerst das Ergebnis
        String line = "\n\n――――――――――\n\n";
        text.setText(theory ? cur.theory + line + r : r + line + cur.theory);
        if (!theory) box.scrollTo(0, 0);
        status("Formelsammlung Seite " + cur.page);
    }

    private void askTerm() {
        EditText e = Ui.edit(a, "z. B. x^2 - 3x + 1", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        e.setText(term);
        dialog("f(x) =", e, "Erlaubt: + − * / ^ ( ) | |  x  pi  e  sin cos tan arcsin arccos arctan wurzel ln lg exp abs sgn", t -> {
            de.mediathek.rekorder.core.Expr.parse(t);
            term = t.trim().replaceFirst("(?i)^\\s*(f\\s*\\(\\s*x\\s*\\)|y)\\s*=\\s*", "");
            Prefs.sp(a).edit().putString("mathTerm", term).apply();
            theory = false;
            update();
        });
    }

    private void askNumber(int i) {
        MathTopics.Param q = cur.params[i];
        EditText e = Ui.edit(a, "Zahl", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789.,-"));
        e.setText(MathTopics.n(v[i]).replace('−', '-'));
        e.setSelection(e.length());
        dialog(q.name, e, "Von " + MathTopics.n(q.min) + " bis " + MathTopics.n(q.max), t -> {
            double x;
            try { x = Double.parseDouble(t.trim().replace(',', '.')); } catch (NumberFormatException n) { throw new IllegalArgumentException("Bitte eine Zahl eingeben"); }
            put(i, x);
        });
    }

    private interface Take { void take(String t); }

    private void dialog(String title, EditText e, String help, Take ok) {
        LinearLayout b = Ui.col(a);
        b.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        b.addView(e);
        TextView h = Ui.text(a, help, 13, Ui.MUTED, false);
        b.addView(h, Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(b).setPositiveButton("OK", null).setNegativeButton("Abbrechen", null).create();
        d.show();
        Runnable done = () -> {
            try {
                ok.take(e.getText().toString());
                d.dismiss();
            } catch (IllegalArgumentException x) {
                h.setText(x.getMessage());
                h.setTextColor(Ui.BAD);
            }
        };
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> done.run());
        e.setOnEditorActionListener((x, act, ev) -> {
            if (ev == null || ev.getAction() == KeyEvent.ACTION_DOWN) done.run();
            return true;
        });
        e.requestFocus();
    }

    private void focusParams() { if (params.getChildCount() > 0) params.getChildAt(0).requestFocus(); }

    @Override void shown() { if (cur != null) status("Formelsammlung Seite " + cur.page); }

    @Override void focus() { list.list.requestFocus(); }

    @Override boolean back() {
        if (list.list.hasFocus()) return false;
        list.list.requestFocus();
        return true;
    }

    @Override boolean key(int k, KeyEvent e) {
        int d = k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN ? 1 : k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP ? -1 : 0;
        if (d == 0) return false;
        box.smoothScrollBy(0, d * box.getHeight() * 3 / 4);
        return true;
    }
}
