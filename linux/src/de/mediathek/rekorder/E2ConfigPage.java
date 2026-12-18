package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.E2;

import java.awt.Component;

/** Einstellungen für den Enigma2-Receiver (OpenWebif): Adresse, Benutzer, Passwort, Stream-Port, Test, Senderliste. */
final class E2ConfigPage extends App.Page {
    private final Ui.Field host, user, pass, port;
    private final Ui.Button bShow, bTest;
    private final Ui.TextBox log;
    private boolean busy;

    E2ConfigPage() {
        String[] e = Prefs.e2();
        title("Einstellungen · Enigma2-Receiver (Knopf „E2“)");
        Lin body = Lin.row();
        Lin form = Lin.col();
        form.pad(4, 4, 10, 4);
        host = field(form, "Adresse", "IP des Receivers, z. B. 192.168.0.25", e[0], false, null);
        user = field(form, "Benutzer", "meist root", e[1], false, null);
        bShow = new Ui.Button("Zeigen", this::togglePassword);
        pass = field(form, "Passwort", "Passwort des Webinterface", e[2], true, bShow);
        port = field(form, "Stream-Port", "8001", e[3], false, null);
        Lin buttons = Lin.row();
        bTest = new Ui.Button("TEST", this::test);
        buttons.add(bTest, -2, -2, 1, 0, 0, 10, 0);
        buttons.add(new Ui.Button("Speichern", this::save), -2, -2, 1, 0, 0, 10, 0);
        buttons.add(new Ui.Button("Senderliste", this::channelList), -2, -2, 1, 0, 0, 10, 0);
        buttons.add(new Ui.Button("Abbrechen", () -> App.pop(this)), -2, -2, 1, 0, 0, 0, 0);
        form.add(buttons, -1, -2, 0, 0, 14, 0, 0);
        body.add(Ui.scroll(form), 0, -1, 1.25f, 0, 0, 20, 0);

        Ui.Box right = new Ui.Box(Ui.PANEL);
        right.setLayout(new java.awt.BorderLayout());
        Lin rl = Lin.col();
        rl.pad(16, 12, 16, 12);
        right.add(rl);
        rl.add(new Ui.Label("Testergebnis", 17, Ui.TEXT, true), -1, -2, 0, 0, 0, 0, 8);
        log = new Ui.TextBox(15, Ui.MUTED);
        log.setText("Der Receiver braucht OpenWebif (bei OpenATV, OpenPLi, VTi usw. vorinstalliert).\n\n"
                + "Mit TEST wird geprüft: Erreichbarkeit, Anmeldung, Bouquets und ob der Stream-Port offen ist.\n\n"
                + "„Senderliste“ zeigt die Bouquets und Sender des Receivers (wie der Knopf „E2“ auf der Startseite). "
                + "Mit OK wird ein Sender abgespielt.\n\nIm Standby kann der Receiver trotzdem streamen. Nimmt er gerade auf "
                + "oder ist sein Tuner belegt, gehen nur Sender auf demselben Transponder.");
        rl.add(log, -1, 0, 1, 0, 0, 0, 0);
        body.add(right, 0, -1, 1, 0, 0, 0, 0);
        add(body, -1, 0, 1, 0, 0, 0, 0);
    }

    @Override Component firstFocus() { return host.value().isEmpty() ? host : bTest; }

    private Ui.Field field(Lin form, String label, String hint, String value, boolean hidden, Ui.Button extra) {
        Lin r = Lin.row();
        r.add(new Ui.Label(label, 16, Ui.MUTED, false), 112, -2, 0, 0, 0, 8, 0);
        Ui.Field e = new Ui.Field(hint, hidden);
        e.title = label;
        e.setValue(value);
        r.add(e, 0, -2, 1, 0, 0, extra == null ? 0 : 10, 0);
        if (extra != null) r.add(extra, 112, -2);
        form.add(r, -1, -2, 0, 0, 0, 0, 8);
        return e;
    }

    private void togglePassword() {
        boolean hidden = pass.isHidden();
        pass.setHidden(!hidden);
        bShow.setText(hidden ? "Verbergen" : "Zeigen");
    }

    private boolean take() {
        String h = host.value().trim();
        if (h.isEmpty()) {
            log.setText("Bitte die Adresse (IP) des Receivers eingeben.");
            host.requestFocusInWindow();
            return false;
        }
        int pt;
        try { pt = Integer.parseInt(port.value().trim()); } catch (NumberFormatException e) { pt = 8001; }
        if (pt <= 0 || pt > 65535) pt = 8001;
        port.setValue(String.valueOf(pt));
        E2.configure(h, user.value(), pass.value(), pt);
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
            Ui.later(() -> {
                busy = false;
                if (!alive) return;
                bTest.setEnabled(true);
                bTest.requestFocusInWindow();
                log.setText(res);
            });
        }).start();
    }

    private void save() {
        if (!take()) return;
        Prefs.saveE2(E2.host, E2.user, E2.pass, E2.streamPort);
        App.toast("Enigma2-Receiver gespeichert");
        App.pop(this);
    }

    private void channelList() {
        if (!take()) return;
        App.push(new MdkPage("e2", true));
    }

    @Override void closed() { Prefs.applyE2(); }
}
