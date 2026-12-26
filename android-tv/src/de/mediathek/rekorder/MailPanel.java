package de.mediathek.rekorder;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.MailBox;
import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/**
 * E-Mail: die neuesten 50 Nachrichten des Posteingangs, zum Lesen und Löschen. Davor steht immer die PIN; beim Verlassen des Bereichs
 * (oder der App) wird sofort wieder gesperrt und alles Geladene verworfen.
 */
final class MailPanel extends Panel {
    /** Aus den Einstellungen: PIN ändern (alte PIN, dann zweimal die neue); gilt eine Minute, denn beim Öffnen wird mehrfach gesperrt. */
    static long changePin;

    private FrameLayout frame;
    private PinPad pad;
    private NodePanel list;
    private MailBox box;
    private View setup;
    private boolean checking;

    MailPanel(HomeActivity a) { super(a); }

    @Override String title() { return "E-Mail"; }

    @Override protected View create() {
        frame = new FrameLayout(a);
        frame.setClipChildren(false);
        return frame;
    }

    @Override void shown() { if (list == null) lock(); }

    @Override void resume() { shown(); }

    @Override void hidden() { lock(); }

    @Override void pause() { lock(); }

    @Override void focus() {
        if (list != null) list.focus();
        else if (setup != null) setup.requestFocus();
        else if (pad != null) pad.focus();
    }

    @Override boolean back() {
        if (list != null) {
            if (!list.back()) { lock(); focus(); } // oberste Ebene: wieder sperren
            return true;
        }
        return pad != null && pad.delete();
    }

    @Override boolean key(int k, KeyEvent e) {
        if (list != null) return list.key(k, e);
        return pad != null && pad.key(k);
    }

    // ------------------------------------------------------------------ Sperre

    /** Alles Geladene verwerfen und die PIN-Eingabe (oder die Einrichtung) zeigen. */
    private void lock() {
        boolean had = a.inContent() && visible();
        checking = false;
        NodePanel old = list;
        list = null;
        MailBox b = box;
        box = null;
        if (b != null) new Thread(b::close, "mail-ende").start();
        View before = frame.getChildCount() > 0 ? frame.getChildAt(0) : null;
        setup = null;
        pad = null;
        View now;
        if (!Prefs.mail(a).isComplete()) {
            now = needSetup();
        } else {
            pad = new PinPad(a);
            now = pad;
            if (!Prefs.hasPin(a)) create1("PIN festlegen (4 Ziffern)");
            else enter();
        }
        frame.addView(now, new FrameLayout.LayoutParams(-1, -1));
        if (had) focus(); // erst fokussieren, dann das Alte entfernen (Fokus bleibt rechts)
        if (before != null) frame.removeView(before);
        if (old != null) old.close();
        status("");
    }

    private View needSetup() {
        LinearLayout c = Ui.col(a);
        c.setGravity(Gravity.CENTER);
        c.addView(Ui.text(a, "Noch kein E-Mail-Konto eingerichtet", 20, Ui.TEXT, true), Ui.lp(a, -2, -2, 0, 0, 0, 0, 14));
        Button b = Ui.button(a, "E-Mail-Konto einrichten …", () -> MailSetup.account(a, () -> { if (visible()) { lock(); focus(); } }));
        c.addView(b, Ui.lp(a, -2, -2, 0, 0, 0, 0, 14));
        c.addView(Ui.text(a, "Auch unter Einstellungen › „E-Mail-Konto einrichten“. Danach wird eine PIN festgelegt.", 14, Ui.MUTED, false), Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        setup = b;
        return c;
    }

    private void create1(String title) {
        pad.buttons();
        pad.ask(title, "Diese PIN wird bei jedem Öffnen von „E-Mail“ abgefragt.      Zurück: Ziffer löschen", first ->
                pad.ask("PIN wiederholen", "Zur Sicherheit noch einmal dieselbe PIN eingeben.", second -> {
                    if (!first.equals(second)) {
                        create1(title);
                        pad.note("Die beiden Eingaben waren verschieden. Bitte noch einmal.", true);
                        return;
                    }
                    Prefs.savePin(a, first);
                    unlock();
                }));
    }

    private void enter() {
        boolean change = android.os.SystemClock.elapsedRealtime() < changePin;
        PinPad mine = pad;
        pad.buttons(Ui.button(a, "PIN vergessen …", this::forgot));
        String title = change ? "Bisherige PIN eingeben" : "PIN eingeben", hint = "Zurück: Ziffer löschen";
        PinPad.Done[] self = new PinPad.Done[1];
        self[0] = pin -> {
            if (checking) return;
            long wait = Prefs.pinWait(a);
            if (wait > 0) {
                pad.ask(title, "", self[0]);
                pad.note("Zu viele falsche Eingaben. Bitte noch " + (wait > 90 ? wait / 60 + 1 + " Minuten" : wait + " Sekunden") + " warten.", true);
                return;
            }
            checking = true;
            pad.note("Wird geprüft …", false);
            new Thread(() -> {
                boolean ok = Prefs.checkPin(a, pin);
                a.runOnUiThread(() -> {
                    if (mine != pad || !Ui.alive(a)) return; // inzwischen wieder gesperrt
                    checking = false;
                    if (ok) changePin = 0;
                    if (ok && change) create1("Neue PIN festlegen (4 Ziffern)");
                    else if (ok) unlock();
                    else {
                        pad.ask(title, "", self[0]);
                        pad.note("Falsche PIN.", true);
                    }
                });
            }, "pin").start();
        };
        pad.ask(title, hint, self[0]);
    }

    private void forgot() {
        Ui.confirm(a, "PIN vergessen?", "Zum Schutz der E-Mails wird mit der PIN auch das E-Mail-Konto von diesem Gerät entfernt. "
                + "Danach das Konto mit dem Passwort neu einrichten. Die E-Mails beim Anbieter bleiben unverändert.", "Konto und PIN entfernen", () -> {
            Prefs.removeMail(a);
            lock();
            focus();
        });
    }

    // ------------------------------------------------------------------ E-Mails

    private void unlock() {
        MailBox.Config cfg = Prefs.mail(a);
        MailBox m = box = new MailBox(cfg);
        NodePanel n = new NodePanel(a, "E-Mail", "OK: E-Mail im Vollbild      ►: Text scrollen (▲▼)      A− / A+: Schrift      OK lang: löschen      Zurück: sperren", () -> root(m, cfg.user));
        n.reader = true;
        n.wideInfo = true;
        n.listImages = true; // dreizeilige Einträge
        n.host = this;
        n.extraLabel = "Löschen";
        n.onExtra = x -> askDelete(m, n, x);
        list = n;
        View old = pad;
        pad = null;
        frame.addView(n.view(), new FrameLayout.LayoutParams(-1, -1));
        n.shown();
        if (a.inContent()) n.focus();
        frame.removeView(old);
    }

    private void askDelete(MailBox m, NodePanel n, Node x) {
        if (x.tag == null || deleting) return;
        Ui.confirm(a, "E-Mail löschen?", "„" + x.tag[1] + "“\nvon " + x.tag[2] + "\n\nDie E-Mail wird beim Anbieter in den Papierkorb verschoben.", "Löschen",
                () -> delete(m, n, x, false));
    }

    private boolean deleting;

    private void delete(MailBox m, NodePanel n, Node x, boolean forever) {
        deleting = true;
        status("Wird gelöscht …");
        new Thread(() -> {
            Exception err = null;
            try { m.delete(Long.parseLong(x.tag[0]), forever); } catch (Exception e) { err = e; }
            final Exception e = err;
            a.runOnUiThread(() -> {
                deleting = false;
                if (n != list || !Ui.alive(a)) return; // inzwischen gesperrt
                if (e == null) {
                    n.remove(x);
                    android.widget.Toast.makeText(a, forever ? "E-Mail gelöscht" : "In den Papierkorb verschoben", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                status("");
                if (e instanceof MailBox.NoTrash) {
                    Ui.confirm(a, "Kein Papierkorb", "In diesem Postfach wurde kein Papierkorb gefunden. „" + x.tag[1] + "“ endgültig löschen? Das lässt sich nicht rückgängig machen.",
                            "Endgültig löschen", () -> delete(m, n, x, true));
                } else {
                    Ui.message(a, "Nicht gelöscht", MailBox.explain(e));
                }
            });
        }, "mail-loeschen").start();
    }

    private Node root(MailBox m, String user) {
        return Node.folder(user, "", () -> {
            List<MailBox.Head> heads;
            try { heads = m.latest(); } catch (Exception e) { throw new java.io.IOException(MailBox.explain(e)); }
            List<Node> r = new ArrayList<>();
            for (MailBox.Head h : heads) {
                String subject = h.subject.isEmpty() ? "(kein Betreff)" : h.subject;
                Node x = Node.note((h.unread ? "● " : "") + (h.from.isEmpty() ? "(unbekannt)" : h.from) + "  ·  " + day(h.time) + "\n" + subject, "");
                x.tag = new String[]{String.valueOf(h.uid), subject, h.from};
                x.more = () -> {
                    try { return new String[]{m.text(h.uid), null}; } catch (Exception e) { throw new java.io.IOException(MailBox.explain(e)); }
                };
                r.add(x);
            }
            if (r.isEmpty()) r.add(Node.note("(Posteingang ist leer)", ""));
            return r;
        });
    }

    private static String day(long t) {
        if (t <= 0) return "";
        String d = Fmt.date(t), now = Fmt.date(System.currentTimeMillis() / 1000);
        return d.substring(0, 10).equals(now.substring(0, 10)) ? d.substring(11) : d.substring(0, 6) + (d.substring(6, 10).equals(now.substring(6, 10)) ? "" : d.substring(6, 10));
    }
}
