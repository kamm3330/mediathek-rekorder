package de.mediathek.rekorder;

import de.mediathek.rekorder.core.FatalException;
import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.E2;
import de.mediathek.rekorder.mdk.Epg;
import de.mediathek.rekorder.mdk.Mdk;
import de.mediathek.rekorder.mdk.Node;
import de.mediathek.rekorder.mdk.Urls;

import java.awt.Component;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Reines Textmenü für „HBV“ (HbbTV der Sender), „EPG“ (Fernsehprogramm) und „E2“ (Sender vom Enigma2-Receiver).
 * Links die Einträge, rechts die Infos zum gewählten Eintrag.
 */
final class MdkPage extends App.Page {
    private final List<Node> path = new ArrayList<>();
    private final Ui.TvList<Node> list;
    private final Ui.Label crumb, status, iTitle;
    private final Ui.TextBox iText;
    private int generation;
    private boolean busy;
    private static boolean initialized;

    /** Adressen-Datei laden (einmal je Programmstart). */
    static synchronized void setup() throws Exception {
        if (initialized) return;
        try (InputStream in = MdkPage.class.getResourceAsStream("/res/mdk-urls.txt")) {
            if (in == null) throw new FatalException("mdk-urls.txt fehlt im Programm");
            Urls.init(in, new File(Prefs.dir(), "mdk-urls.txt"));
        }
        initialized = true;
    }

    /** keep: E2-Zugangsdaten nicht aus den Einstellungen laden (Senderliste aus der E2-Einstellungsseite mit Testwerten). */
    MdkPage(String root, boolean keep) {
        if (!keep) Prefs.applyE2();
        Lin top = Lin.row();
        crumb = new Ui.Label("", 22, Ui.TEXT, true);
        crumb.startEllipsis = true;
        top.add(crumb, 0, -2, 1, 0, 0, 12, 0);
        status = new Ui.Label("", 14, Ui.MUTED, false);
        top.add(status, -2, -2);
        add(top, -1, -2, 0, 0, 0, 0, 10);

        Lin body = Lin.row();
        list = new Ui.TvList<>(42, 2, (g, n, i, w, h, sel, foc) -> {
            String ic;
            switch (n.kind) {
                case FOLDER: ic = "▸"; break;
                case VIDEO: case LIVE: ic = "▶"; break;
                case AUDIO: ic = "♪"; break;
                case RADIO: ic = "◉"; break;
                case ACTION: ic = "•"; break;
                default: ic = "";
            }
            int y = (h - Ui.lineHeight(18)) / 2 + Ui.dp(2);
            Ui.draw(g, ic, 17, true, Ui.ACCENT, Ui.dp(12), y, Ui.dp(28));
            Ui.draw(g, n.title, 18, false, n.kind == Node.Kind.NOTE ? Ui.MUTED : Ui.TEXT, Ui.dp(44), y, w - Ui.dp(56));
        });
        list.onSelect = this::info;
        list.onOk = this::open;
        body.add(list, 0, -1, 1.5f, 0, 0, 16, 0);
        Ui.Box d = new Ui.Box(Ui.PANEL);
        d.setLayout(new java.awt.BorderLayout());
        Lin dl = Lin.col();
        dl.pad(16, 14, 16, 14);
        d.add(dl);
        iTitle = new Ui.Label("", 19, Ui.TEXT, true).lines(3);
        dl.add(iTitle, -1, 78, 0, 0, 0, 0, 8);
        iText = new Ui.TextBox(15, Ui.MUTED);
        dl.add(iText, -1, 0, 1, 0, 0, 0, 0);
        body.add(d, 0, -1, 1, 0, 0, 0, 0);
        add(body, -1, 0, 1, 0, 0, 0, 0);
        String hint = root.equals("hbv") ? "OK: öffnen / Video: Abspielen oder Speichern" : "OK: öffnen / Sender: live ansehen";
        add(new Ui.Label(hint + "      Zurück: eine Ebene höher      Bild↑ / Bild↓: seitenweise", 13, Ui.MUTED, false), -1, -2, 0, 0, 6, 0, 0);

        try {
            setup();
        } catch (Exception e) {
            crumb.setText(root.toUpperCase(Locale.ROOT));
            show(Collections.singletonList(Node.note("Fehler: Adressen-Datei nicht lesbar", Sftp.explain(e))), 0);
            return;
        }
        if (root.equals("e2") && !E2.configured()) {
            crumb.setText("E2");
            List<Node> l = new ArrayList<>();
            l.add(Node.action("Enigma2-Receiver einrichten …", "Noch kein Receiver eingetragen.\n\nAdresse (IP), Benutzer und Passwort "
                    + "des Webinterface (OpenWebif) in den Einstellungen angeben.", () -> {
                        App.pop(this);
                        App.push(new E2ConfigPage());
                        return false;
                    }));
            show(l, 0);
            return;
        }
        enter(root.equals("epg") ? Epg.root() : root.equals("e2") ? E2.root() : Mdk.hbv());
    }

    @Override Component firstFocus() { return list; }

    private void enter(Node n) {
        if (!path.isEmpty()) path.get(path.size() - 1).selected = Math.max(0, list.selected);
        if (n.kind != Node.Kind.FOLDER) n.selected = -1;
        path.add(n);
        load(n, false);
    }

    private void load(Node n, boolean force) {
        showCrumb();
        if (n.children != null && !force) {
            show(n.children, n.selected);
            return;
        }
        final int gen = ++generation;
        list.setItems(List.of(), 0);
        iTitle.setText(n.title);
        iText.setText("Lädt …");
        status.setText("Lädt …");
        new Thread(() -> {
            List<Node> r;
            String err = null;
            try {
                r = n.loader.load();
            } catch (Exception e) {
                r = null;
                err = e instanceof FatalException
                        ? "Seite beim Sender nicht (mehr) abrufbar: " + String.valueOf(e.getMessage()).replaceFirst("^Stream ist nicht \\(mehr\\) abrufbar ", "")
                        : Sftp.explain(e);
            }
            final List<Node> res = r;
            final String error = err;
            Ui.later(() -> {
                if (gen != generation || !alive) return;
                if (res == null) {
                    List<Node> e = new ArrayList<>();
                    e.add(Node.action("↻ Erneut versuchen", "Fehler: " + error, () -> { load(n, true); return false; }));
                    show(e, 0);
                    status.setText("Fehler");
                    return;
                }
                n.children = res;
                show(res, n.selected);
            });
        }).start();
    }

    private void show(List<Node> nodes, int sel) {
        if (sel < 0) {
            sel = 0;
            for (int i = 0; i < nodes.size(); i++) if (nodes.get(i).current) { sel = i; break; }
        }
        list.setItems(nodes, sel);
        list.requestFocusInWindow();
        status.setText(nodes.size() + (nodes.size() == 1 ? " Eintrag" : " Einträge"));
    }

    private void showCrumb() {
        StringBuilder b = new StringBuilder();
        for (Node n : path) b.append(b.length() > 0 ? "  ›  " : "").append(n.title);
        crumb.setText(b.toString());
    }

    private void info(int i) {
        if (i < 0 || i >= list.items.size()) {
            iTitle.setText("");
            iText.setText("");
            return;
        }
        Node n = list.items.get(i);
        iTitle.setText(n.title);
        String kind;
        switch (n.kind) {
            case VIDEO: kind = "Video · OK: Abspielen / Speichern"; break;
            case AUDIO: kind = "Audio · OK: Abhören / Speichern"; break;
            case RADIO: kind = "Radio live · OK: Abhören"; break;
            case LIVE: kind = "Live · OK: ansehen"; break;
            case FOLDER: kind = "Ordner · OK: öffnen"; break;
            default: kind = "";
        }
        iText.setText(n.info.isEmpty() ? kind : n.info + (kind.isEmpty() ? "" : "\n\n" + kind));
    }

    private void open(int i) {
        if (i < 0 || i >= list.items.size() || busy) return;
        Node n = list.items.get(i);
        switch (n.kind) {
            case FOLDER: enter(n); break;
            case VIDEO: case AUDIO: resolve(n); break;
            case RADIO: Player.live(n.title, n.url); break;
            case LIVE: Player.live(n.label != null ? n.label : n.title, n.url); break;
            case ACTION:
                if (n.action.run() && path.size() > 1) {
                    path.remove(path.size() - 1);
                    Node parent = path.get(path.size() - 1);
                    parent.children = null;
                    load(parent, true);
                }
                break;
            default: break;
        }
    }

    private void resolve(Node n) {
        busy = true;
        status.setText("Streams werden ermittelt …");
        new Thread(() -> {
            Film f = null;
            String err = null;
            try {
                f = n.resolver.resolve();
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final Film film = f;
            final String error = err;
            Ui.later(() -> {
                busy = false;
                if (!alive) return;
                status.setText(list.items.size() + " Einträge");
                if (film == null) {
                    Dialogs.message("Nicht verfügbar", error);
                    return;
                }
                boolean audio = n.kind == Node.Kind.AUDIO;
                Dialogs.menu(film.title, new String[]{audio ? "Abhören" : "Abspielen", "Speichern … (Qualität wählen)", "Abbrechen"}, k -> {
                    if (k == 0) Player.play(film);
                    else if (k == 1) App.push(new DetailPage(film));
                });
            });
        }).start();
    }

    @Override boolean back() {
        if (path.size() > 1) {
            generation++;
            path.remove(path.size() - 1);
            load(path.get(path.size() - 1), false);
            return true;
        }
        return false;
    }
}
