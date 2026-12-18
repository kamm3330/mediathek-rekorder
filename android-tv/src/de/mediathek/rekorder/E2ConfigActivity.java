package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.E2;

/** Einstellungen für den Enigma2-Receiver (OpenWebif): Adresse, Benutzer, Passwort, Stream-Port, Test, Senderliste. */
public class E2ConfigActivity extends BaseActivity {
    private static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    private static final int HIDDEN = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;

    private EditText host, user, pass, port;
    private Button bShow, bTest;
    private TextView log;
    private boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String[] e = Prefs.e2(this);
        LinearLayout p = Ui.page(this, "Einstellungen · Enigma2-Receiver (TV)");
        LinearLayout body = Ui.row(this);

        LinearLayout form = Ui.col(this);
        host = field(form, "Adresse", "IP des Receivers, z. B. 192.168.0.25", e[0], TEXT, null);
        user = field(form, "Benutzer", "meist root", e[1], TEXT, null);
        bShow = Ui.button(this, "Zeigen", this::togglePassword);
        pass = field(form, "Passwort", "Passwort des Webinterface", e[2], HIDDEN, bShow);
        port = field(form, "Stream-Port", "8001", e[3], InputType.TYPE_CLASS_NUMBER, null);

        LinearLayout buttons = Ui.row(this);
        bTest = Ui.button(this, "TEST", this::test);
        buttons.addView(bTest, Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        buttons.addView(Ui.button(this, "Speichern", this::save), Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        Button bList = Ui.button(this, "Senderliste", this::list);
        buttons.addView(bList, Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        Button bCancel = Ui.button(this, "Abbrechen", this::finish);
        buttons.addView(bCancel, Ui.lp(this, -2, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bTest, bCancel);
        form.addView(buttons, Ui.lp(this, -1, -2, 0, 0, 14, 0, 0));
        ScrollView fs = new ScrollView(this);
        fs.setFillViewport(true);
        fs.addView(form);
        body.addView(fs, Ui.lp(this, 0, -1, 1.25f, 0, 0, 24, 0));

        LinearLayout right = Ui.col(this);
        right.setBackground(Ui.shape(this, Ui.PANEL, 0));
        right.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        right.addView(Ui.text(this, "Testergebnis", 17, Ui.TEXT, true), Ui.lp(this, -1, -2, 0, 0, 0, 0, 8));
        log = Ui.text(this, "Der Receiver braucht OpenWebif (bei OpenATV, OpenPLi, VTi usw. vorinstalliert).\n\n"
                + "Mit TEST wird geprüft: Erreichbarkeit, Anmeldung, Bouquets und ob der Stream-Port offen ist.\n\n"
                + "„Senderliste“ zeigt die Bouquets und Sender des Receivers (wie „TV“ → „Sender“ auf der Startseite). "
                + "Mit OK wird ein Sender abgespielt.\n\nIm Standby kann der Receiver trotzdem streamen. Nimmt er gerade auf "
                + "oder ist sein Tuner belegt, gehen nur Sender auf demselben Transponder.", 15, Ui.MUTED, false);
        log.setLineSpacing(0, 1.2f);
        ScrollView ls = new ScrollView(this);
        ls.setFocusable(false);
        ls.addView(log);
        right.addView(ls, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        body.addView(right, Ui.lp(this, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        android.view.View start = e[0].isEmpty() ? host : bTest;
        start.post(start::requestFocus);
    }

    private EditText field(LinearLayout form, String label, String hint, String value, int type, Button extra) {
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, label, 16, Ui.MUTED, false), Ui.lp(this, 112, -2, 0, 0, 0, 8, 0));
        EditText e = Ui.edit(this, hint, type);
        e.setText(value);
        e.setSelection(e.length());
        r.addView(e, Ui.lp(this, 0, -2, 1, 0, 0, extra == null ? 0 : 10, 0));
        if (extra != null) r.addView(extra, Ui.lp(this, 112, -2, 0, 0, 0, 0, 0));
        form.addView(r, Ui.lp(this, -1, -2, 0, 0, 0, 0, 8));
        return e;
    }

    private void togglePassword() {
        boolean hidden = pass.getInputType() == HIDDEN;
        pass.setInputType(hidden ? TEXT : HIDDEN);
        pass.setSelection(pass.length());
        bShow.setText(hidden ? "Verbergen" : "Zeigen");
    }

    /** Eingaben prüfen und übernehmen (noch nicht speichern); false bei Fehler. */
    private boolean take() {
        String h = host.getText().toString().trim();
        if (h.isEmpty()) {
            log.setText("Bitte die Adresse (IP) des Receivers eingeben.");
            host.requestFocus();
            return false;
        }
        int pt;
        try {
            pt = Integer.parseInt(port.getText().toString().trim());
        } catch (NumberFormatException e) {
            pt = 8001;
        }
        if (pt <= 0 || pt > 65535) pt = 8001;
        port.setText(String.valueOf(pt));
        E2.configure(h, user.getText().toString(), pass.getText().toString(), pt);
        return true;
    }

    private void test() {
        if (busy || !take()) return;
        busy = true;
        bTest.setEnabled(false);
        log.setText("Teste " + E2.host + " …");
        new Thread(() -> {
            String r;
            try {
                r = E2.test() + "\nMit „Speichern“ übernehmen.";
            } catch (Exception e) {
                r = "✗ " + Sftp.explain(e);
            }
            final String res = r;
            runOnUiThread(() -> {
                busy = false;
                if (!Ui.alive(this)) return;
                bTest.setEnabled(true);
                log.setText(res);
            });
        }).start();
    }

    private void save() {
        if (!take()) return;
        Prefs.saveE2(this, E2.host, E2.user, E2.pass, E2.streamPort);
        Toast.makeText(this, "Enigma2-Receiver gespeichert", Toast.LENGTH_SHORT).show();
        finish();
    }

    /** Senderliste mit den aktuellen Eingaben öffnen (ohne zu speichern). */
    private void list() {
        if (!take()) return;
        startActivity(new Intent(this, MdkActivity.class).putExtra(MdkActivity.ROOT, "e2").putExtra(MdkActivity.KEEP, true));
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        Prefs.applyE2(this); // ungespeicherte Eingaben verwerfen
    }
}
