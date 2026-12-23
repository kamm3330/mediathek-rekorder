package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.MailBox;

/** Einstellungen für „E-Mail“: Postfach (IMAP) eintragen, prüfen, speichern, entfernen. */
final class MailSetup {
    private MailSetup() {}

    private static final int PLAIN = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;

    static void account(Activity a, Runnable changed) {
        MailBox.Config old = Prefs.mail(a);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 6), Ui.dp(a, 20), 0);
        EditText user = field(a, box, "E-Mail-Adresse (Benutzername)", "name@web.de", old.user, PLAIN);
        // Das gespeicherte Passwort wird nie angezeigt
        EditText pass = field(a, box, "Passwort", old.pass.isEmpty() ? "Passwort bzw. App-Passwort" : "unverändert (leer lassen)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText host = field(a, box, "IMAP-Server (bei bekannten Anbietern automatisch)", "z. B. imap.web.de", old.host, PLAIN);
        EditText port = field(a, box, "Port", "993", String.valueOf(old.port), InputType.TYPE_CLASS_NUMBER);
        boolean[] tls = {old.startTls};
        Button[] sec = new Button[1];
        Runnable show = () -> sec[0].setText("Verschlüsselung: " + (tls[0] ? "STARTTLS (Port 143)" : "SSL/TLS (Port 993)"));
        sec[0] = Ui.button(a, "", () -> {
            tls[0] = !tls[0];
            port.setText(tls[0] ? "143" : "993");
            show.run();
        });
        show.run();
        box.addView(sec[0], Ui.lp(a, -1, -2, 0, 0, 10, 0, 0));
        TextView info = Ui.text(a, "Es werden nur die neuesten 50 E-Mails des Posteingangs angezeigt; nichts wird verändert, gelöscht oder als gelesen markiert. "
                + "Das Passwort liegt verschlüsselt nur auf diesem Gerät.\n\nWEB.DE, GMX u. a.: IMAP erst in den Einstellungen des Postfachs erlauben. "
                + "Gmail, T-Online, iCloud: eigenes App-Passwort anlegen.", 13, Ui.MUTED, false);
        box.addView(info, Ui.lp(a, -1, -2, 0, 0, 10, 0, 0));
        user.addTextChangedListener(new TextWatcher() {
            private String auto = MailBox.serverFor(old.user);
            @Override public void beforeTextChanged(CharSequence s, int i, int c, int n) { }
            @Override public void onTextChanged(CharSequence s, int i, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String now = MailBox.serverFor(e.toString()), h = host.getText().toString().trim();
                if (h.isEmpty() || h.equals(auto)) host.setText(now); // eigene Eingaben nicht überschreiben
                auto = now;
            }
        });
        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle("E-Mail-Konto (IMAP)").setView(sv)
                .setPositiveButton("Testen und speichern", null).setNegativeButton("Abbrechen", null);
        if (old.isComplete()) b.setNeutralButton("Entfernen", (x, w) -> Ui.confirm(a, "E-Mail-Konto entfernen?",
                "Zugangsdaten und PIN werden von diesem Gerät gelöscht. Die E-Mails beim Anbieter bleiben unverändert.", "Entfernen", () -> {
                    Prefs.removeMail(a);
                    changed.run();
                }));
        AlertDialog d = b.create();
        d.show();
        Button ok = d.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setOnClickListener(v -> { // Dialog bleibt bei Fehlern offen
            MailBox.Config c = new MailBox.Config();
            c.user = user.getText().toString().trim();
            c.host = host.getText().toString().trim();
            c.startTls = tls[0];
            try { c.port = Integer.parseInt(port.getText().toString().trim()); } catch (NumberFormatException e) { c.port = 0; }
            c.pass = pass.getText().toString();
            // Das gespeicherte Passwort nur an denselben Server schicken, sonst muss es neu eingegeben werden
            boolean same = c.user.equals(old.user) && c.host.equalsIgnoreCase(old.host) && c.port == old.port;
            if (c.pass.isEmpty() && same) c.pass = old.pass;
            String missing = c.user.isEmpty() ? "Die E-Mail-Adresse" : c.pass.isEmpty() ? "Das Passwort" : c.host.isEmpty() ? "Der IMAP-Server"
                    : c.port < 1 || c.port > 65535 ? "Ein gültiger Port" : null;
            if (missing != null) { info.setTextColor(Ui.BAD); info.setText(missing + " fehlt."); return; }
            ok.setEnabled(false);
            info.setTextColor(Ui.MUTED);
            info.setText("Verbinde mit " + c.host + " …");
            new Thread(() -> {
                int n = 0;
                String err = null;
                try (MailBox m = new MailBox(c)) { n = m.test(); } catch (Exception e) { err = MailBox.explain(e); }
                final int count = n;
                final String error = err;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a) || !d.isShowing()) return;
                    ok.setEnabled(true);
                    if (error != null) { info.setTextColor(Ui.BAD); info.setText(error); return; }
                    Prefs.saveMail(a, c);
                    d.dismiss();
                    Toast.makeText(a, "Gespeichert – " + count + " E-Mails im Posteingang", Toast.LENGTH_LONG).show();
                    changed.run();
                });
            }, "mailtest").start();
        });
        user.requestFocus();
    }

    private static EditText field(Activity a, LinearLayout box, String label, String hint, String value, int type) {
        box.addView(Ui.text(a, label, 13, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, box.getChildCount() == 0 ? 0 : 8, 0, 2));
        EditText e = Ui.edit(a, hint, type);
        e.setTextSize(15);
        e.setText(value);
        e.setSelection(e.length());
        box.addView(e, Ui.lp(a, -1, -2, 0, 0, 0, 0, 0));
        return e;
    }
}
