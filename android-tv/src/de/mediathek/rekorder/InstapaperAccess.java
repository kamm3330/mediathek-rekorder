package de.mediathek.rekorder;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.Instapaper;
import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/** Menü „Instapaper“: Listen des Kontos und Einrichten des persönlichen Zugangsschlüssels. */
final class InstapaperAccess {
    private InstapaperAccess() {}

    private static final String HOWTO = "Instapaper braucht einen persönlichen Zugangsschlüssel (kein Passwort). Am PC oder Handy:\n\n"
            + "1. instapaper.com/developers/applications öffnen und anmelden\n"
            + "2. Eine Anwendung anlegen (Name beliebig, z. B. „Mein Fernseher“)\n"
            + "3. Dort „Generate access token“ wählen und den Schlüssel kopieren (er wird nur einmal angezeigt)\n"
            + "4. Hier mit OK eingeben – am bequemsten über die Tastatur der Google-TV-App auf dem Handy\n\n"
            + "Der Schlüssel wird nur verschlüsselt auf diesem Fernseher gespeichert. Auf der Instapaper-Seite lässt er sich jederzeit widerrufen.";

    static Node root(HomeActivity a, NodePanel[] panel) {
        Instapaper.token = Prefs.instapaper(a);
        Instapaper.browser = (title, url) -> WebActivity.open(a, title, url);
        boolean ready = !Instapaper.token.isEmpty();
        return Node.folder("Instapaper", "", () -> {
            List<Node> r = new ArrayList<>();
            if (ready) r.addAll(Instapaper.sections());
            r.add(Node.action(ready ? "Zugang ändern …" : "Zugang einrichten …", HOWTO, () -> { ask(a, panel[0]); return false; }));
            if (ready) {
                Node off = Node.action("Abmelden", "Löscht den Zugangsschlüssel von diesem Fernseher.", () -> {
                    Ui.confirm(a, "Abmelden?", "Der Zugangsschlüssel wird von diesem Fernseher gelöscht.", "Abmelden", () -> {
                        Prefs.saveInstapaper(a, "");
                        panel[0].restart();
                    });
                    return false;
                });
                r.add(off);
            }
            return r;
        });
    }

    private static void ask(HomeActivity a, NodePanel panel) {
        EditText t = Ui.edit(a, "Zugangsschlüssel (access token)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        t.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_DONE);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 10), Ui.dp(a, 20), 0);
        box.addView(t);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("Instapaper-Zugang").setView(box)
                .setPositiveButton("Prüfen und speichern", (x, w) -> check(a, panel, t.getText().toString()))
                .setNegativeButton("Abbrechen", null).create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        t.requestFocus();
    }

    private static void check(HomeActivity a, NodePanel panel, String text) {
        String key = text.trim();
        if (key.isEmpty()) return;
        if (!key.matches("[\\x21-\\x7e]+")) {
            Ui.message(a, "Nicht gespeichert", "Der Schlüssel enthält Leerzeichen oder Sonderzeichen. Bitte noch einmal eingeben.");
            return;
        }
        Toast.makeText(a, "Zugang wird geprüft …", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            int n = 0;
            String err = null;
            try { n = Instapaper.test(key); } catch (Exception e) { err = Sftp.explain(e); }
            final int count = n;
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) {
                    Ui.message(a, "Nicht gespeichert", error);
                    return;
                }
                Prefs.saveInstapaper(a, key);
                Toast.makeText(a, "Angemeldet – " + count + " Artikel auf der Startseite", Toast.LENGTH_LONG).show();
                panel.restart();
            });
        }).start();
    }
}
