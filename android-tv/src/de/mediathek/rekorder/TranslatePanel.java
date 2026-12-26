package de.mediathek.rekorder;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.Translate;

/** Übersetzen: links der eigene Text oder ein Wort, rechts die Übersetzung. */
final class TranslatePanel extends Panel {
    private static final String[] CODES = {"", "de", "en", "fr", "es", "it", "pt", "nl", "pl", "cs", "da", "sv", "no", "fi", "hu", "ro", "hr", "tr", "el", "uk", "ru", "ar", "ja", "zh-CN", "la"};
    private static final String[] NAMES = {"Automatisch erkennen", "Deutsch", "Englisch", "Französisch", "Spanisch", "Italienisch", "Portugiesisch", "Niederländisch", "Polnisch", "Tschechisch",
            "Dänisch", "Schwedisch", "Norwegisch", "Finnisch", "Ungarisch", "Rumänisch", "Kroatisch", "Türkisch", "Griechisch", "Ukrainisch", "Russisch", "Arabisch", "Japanisch", "Chinesisch", "Latein"};
    private EditText in;
    private TextView out;
    private ScrollView outBox;
    private Button bFrom, bTo, go;
    private String result = "", detected = "";
    private int gen;

    TranslatePanel(HomeActivity a) { super(a); }

    @Override String title() { return "Übersetzen"; }

    private String from() { return Prefs.sp(a).getString("trFrom", ""); }

    private String to() { return Prefs.sp(a).getString("trTo", "de"); }

    private static int index(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equalsIgnoreCase(code)) return i;
        return 0;
    }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout first = Ui.row(a), top = Ui.row(a); // zwei Zeilen, damit alles auch bei großer Schrift passt
        bFrom = Ui.button(a, "", () -> Ui.choose(a, "Übersetzen aus", NAMES, index(from()), i -> set(CODES[i], to())));
        top.addView(bFrom, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        top.addView(Ui.button(a, "⇄", this::swap), Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        bTo = Ui.button(a, "", () -> {
            String[] n = java.util.Arrays.copyOfRange(NAMES, 1, NAMES.length);
            Ui.choose(a, "Übersetzen nach", n, Math.max(0, index(to()) - 1), i -> set(from(), CODES[i + 1]));
        });
        top.addView(bTo, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        go = Ui.button(a, "Übersetzen", this::translate);
        top.addView(go, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        Ui.trapEnds(go, go);
        go.setNextFocusLeftId(View.NO_ID);
        first.addView(Ui.button(a, "Einfügen", this::paste), Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        first.addView(Ui.button(a, "Leeren", () -> { in.setText(""); show("", ""); in.requestFocus(); }), Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        first.addView(Ui.button(a, "Übersetzung kopieren", this::copy), Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        Button pr = Ui.button(a, "Drucken", this::print);
        first.addView(pr, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        Ui.trapEnds(pr, pr);
        pr.setNextFocusLeftId(View.NO_ID);
        p.addView(first, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.TOP);
        in = Ui.edit(a, "Text oder Wort eingeben … (OK: Tastatur)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        in.setSingleLine(false);
        in.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        in.setGravity(Gravity.TOP | Gravity.START);
        in.setOnKeyListener((v, k, e) -> { // Pfeile wandern im Text und verlassen ihn am Rand
            if (e.getAction() != KeyEvent.ACTION_DOWN || in.getLayout() == null) return false;
            int at = in.getSelectionStart();
            if (k == KeyEvent.KEYCODE_DPAD_UP && in.getLayout().getLineForOffset(at) == 0) { go.requestFocus(); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_RIGHT && at == in.length()) { outBox.requestFocus(); return true; }
            return k == KeyEvent.KEYCODE_DPAD_DOWN && in.getLayout().getLineForOffset(at) == in.getLineCount() - 1;
        });
        body.addView(in, Ui.lp(a, 0, -1, 1, 0, 0, 12, 0));
        outBox = new ScrollView(a);
        outBox.setId(View.generateViewId());
        outBox.setFocusable(true);
        outBox.setBackground(Ui.focusBg(a, Ui.PANEL, Ui.PANEL, Ui.ACCENT));
        out = Ui.text(a, "", 18, Ui.TEXT, false);
        out.setLineSpacing(0, 1.15f);
        out.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 8));
        outBox.addView(out);
        outBox.setNextFocusRightId(outBox.getId());
        body.addView(outBox, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK im Textfeld: Tastatur      Zurück, dann ▲: Knöpfe      ►: Übersetzung      Der Text geht an mymemory.translated.net, bitte nichts Vertrauliches eingeben", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        labels();
        show("", "");
        return p;
    }

    private void labels() {
        String d = from().isEmpty() && !detected.isEmpty() ? "Erkannt: " + (index(detected) > 0 ? NAMES[index(detected)] : detected) : NAMES[index(from())];
        bFrom.setText(d + " ▾");
        bTo.setText(NAMES[index(to())] + " ▾");
    }

    private void set(String from, String to) {
        Prefs.sp(a).edit().putString("trFrom", from).putString("trTo", to).apply();
        detected = "";
        labels();
        if (!in.getText().toString().trim().isEmpty() && !result.isEmpty()) translate();
    }

    /** Sprachen tauschen; die Übersetzung wird zum neuen Ausgangstext. */
    private void swap() {
        String f = !from().isEmpty() ? from() : index(detected) > 0 ? CODES[index(detected)] : to().equals("de") ? "en" : "de", t = to(), r = result;
        if (!r.isEmpty()) { in.setText(r); in.setSelection(in.length()); }
        set(t, f);
    }

    private void show(String text, String extra) {
        result = text;
        out.setText(text.isEmpty() ? "Hier erscheint die Übersetzung." : extra.isEmpty() ? text : text + "\n\n" + extra);
        out.setTextColor(text.isEmpty() ? Ui.MUTED : Ui.TEXT);
        outBox.scrollTo(0, 0);
    }

    private void translate() {
        Ui.hideKeyboard(in);
        String q = in.getText().toString().trim();
        if (q.isEmpty()) { status("Bitte erst einen Text eingeben"); in.requestFocus(); return; }
        final int my = ++gen;
        final String f = from(), t = to();
        status("Übersetzt …");
        new Thread(() -> {
            Translate.Result r = null;
            String err = null;
            try { r = Translate.run(q, f, t); } catch (Exception e) { err = Sftp.explain(e); }
            final Translate.Result res = r;
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                if (error != null) { status(""); Ui.message(a, "Nicht übersetzt", error); return; }
                detected = res.from;
                labels();
                show(res.text, res.more.isEmpty() ? "" : "Auch möglich: " + String.join(" · ", res.more));
                status(q.length() + " Zeichen übersetzt");
            });
        }, "uebersetzen").start();
    }

    private void paste() {
        String s = Clip.text(a);
        if (s.isEmpty()) { status("Die Zwischenablage enthält keinen Text"); return; }
        in.getText().replace(Math.min(in.getSelectionStart(), in.getSelectionEnd()), Math.max(in.getSelectionStart(), in.getSelectionEnd()), s);
        in.requestFocus();
    }

    private void copy() {
        if (result.isEmpty()) { status("Noch nichts übersetzt"); return; }
        Clip.copy(a, result);
        status("Kopiert – in Note mit dem Symbol „Einfügen“ einsetzen");
    }

    private void print() {
        if (result.isEmpty()) { Ui.message(a, "Drucken", "Noch nichts übersetzt."); return; }
        Printing.document(a, "Übersetzung", in.getText().toString().trim() + "\n\n———\n\n" + result, null, null, null);
    }

    @Override void focus() { in.requestFocus(); }

    @Override boolean back() {
        if (in.hasFocus()) return false;
        in.requestFocus();
        return true;
    }

    @Override void hidden() { Ui.hideKeyboard(in); }
}
