package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;
import de.mediathek.rekorder.mdk.UrlUpdate;
import de.mediathek.rekorder.mdk.Urls;

import java.awt.Color;
import java.awt.Component;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * SFTP-Einstellungen mit Verbindungstest und Ordnerauswahl, dazu alle weiteren Einstellungen. Mit two = true dieselbe
 * Seite für das zweite Netzlaufwerk (nur Abspielen und Löschen, es wird dort nichts gespeichert).
 */
final class ConfigPage extends App.Page {
    private static final long MIN_LOCAL = 2_000_000_000L;
    private static final String[] HWDEC = {"auto-safe", "auto", "no", "v4l2m2m-copy", "vaapi", "drm"};
    private static final String[] HWDEC_NAMES = {"Automatisch (empfohlen)", "Automatisch, auch unsichere Verfahren",
            "Aus (nur Prozessor)", "V4L2 (Amlogic/Rockchip-Hardwaredecoder)", "VA-API (Intel/AMD)", "DRM (direkt)"};

    private final boolean two;
    private final Ui.Field host, port, user, pass, dir;
    private final Ui.Button bTest, bShow, bDir;
    private Ui.Button bStatus, bAd, bTarget, bPlayer, bDrive2, bSort, bUrls, bE2, bHw, bAuto;
    private final Ui.TextBox log;
    private SftpConfig saved;
    private boolean busy;

    ConfigPage(boolean two) {
        this.two = two;
        saved = two ? Prefs.config2() : Prefs.config();
        title(two ? "Einstellungen · Netzlaufwerk 2 (nur Abspielen und Löschen)" : "Einstellungen · Netzlaufwerk (SFTP / SSHFS)");
        Lin body = Lin.row();
        Lin form = Lin.col();
        form.pad(4, 4, 10, 4);
        host = field(form, "Server", "z. B. 192.168.0.100", saved.host, false, null);
        port = field(form, "Port", "22", String.valueOf(saved.port), false, null);
        user = field(form, "Benutzer", "Benutzername auf dem Server", saved.user, false, null);
        bShow = new Ui.Button("Zeigen", this::togglePassword);
        pass = field(form, "Passwort", "Passwort", saved.pass, true, bShow);
        bDir = new Ui.Button("Wählen …", this::browse);
        dir = field(form, two ? "Ordner" : "Zielordner", two ? "z. B. /mnt/filme/" : "/mnt/hd/KINO/", saved.dir, false, bDir);

        Lin buttons = Lin.row();
        bTest = new Ui.Button("TEST", () -> test(false));
        buttons.add(bTest, -2, -2, 1, 0, 0, 10, 0);
        buttons.add(new Ui.Button("Speichern", this::save), -2, -2, 1, 0, 0, 10, 0);
        if (two) buttons.add(new Ui.Button("Entfernen", this::remove2), -2, -2, 1, 0, 0, 10, 0);
        else buttons.add(new Ui.Button("Live-Sender", () -> liveList(0)), -2, -2, 1, 0, 0, 10, 0);
        buttons.add(new Ui.Button("Abbrechen", () -> App.pop(this)), -2, -2, 1, 0, 0, 0, 0);
        form.add(buttons, -1, -2, 0, 0, 14, 0, 0);
        if (!two) moreRows(form);
        body.add(Ui.scroll(form), 0, -1, 1.25f, 0, 0, 20, 0);

        Ui.Box right = new Ui.Box(Ui.PANEL);
        right.setLayout(new java.awt.BorderLayout());
        Lin rl = Lin.col();
        rl.pad(16, 12, 16, 12);
        right.add(rl);
        rl.add(new Ui.Label("Testergebnis", 17, Ui.TEXT, true), -1, -2, 0, 0, 0, 0, 8);
        log = new Ui.TextBox(15, Ui.MUTED);
        log.setText(two ? "Netzlaufwerk 2 erscheint oben in der Liste „Aufnahmen“. Dort lassen sich Filme (auch in Unterordnern) "
                + "abspielen und löschen; gespeichert wird auf diesem Laufwerk nichts.\n\nMit TEST wird geprüft: Erreichbarkeit, "
                + "Anmeldung und ob der Ordner lesbar ist. Es wird nichts geschrieben."
                : "Mit TEST wird geprüft: Erreichbarkeit, Anmeldung, Zielordner, Schreiben, Zurücklesen, "
                + "Fortsetzen, Umbenennen, Löschen und freier Speicher.\n\nEs wird dafür kurz eine 4-MB-Testdatei angelegt und wieder gelöscht."
                + "\n\nEingabefelder: mit OK öffnet sich die Bildschirmtastatur; eine echte Tastatur geht direkt.");
        rl.add(log, -1, 0, 1, 0, 0, 0, 0);
        body.add(right, 0, -1, 1, 0, 0, 0, 0);
        add(body, -1, 0, 1, 0, 0, 0, 0);
    }

    @Override Component firstFocus() { return saved.host.isEmpty() ? host : saved.user.isEmpty() ? user : bTest; }

    private Ui.Button half(Lin row, Runnable r, float w, boolean last) {
        Ui.Button b = new Ui.Button("", r);
        row.add(b, 0, -2, w, 0, 0, last ? 0 : 10, 0);
        return b;
    }

    private void moreRows(Lin form) {
        Lin r1 = Lin.row();
        bTarget = half(r1, this::pickTarget, 1.4f, false);
        bAd = half(r1, () -> { Prefs.set("hideAd", !Prefs.hideAd()); showMore(); }, 1, true);
        form.add(r1, -1, -2, 0, 0, 12, 0, 0);
        Lin r2 = Lin.row();
        bPlayer = half(r2, this::pickPlayer, 1.4f, false);
        bDrive2 = half(r2, () -> App.push(new ConfigPage(true)), 1, true);
        form.add(r2, -1, -2, 0, 0, 10, 0, 0);
        Lin r3 = Lin.row();
        bSort = half(r3, this::pickSort, 1.4f, false);
        bUrls = half(r3, this::checkUrls, 1, true);
        bUrls.setText("HBV/EPG: URLs prüfen …");
        form.add(r3, -1, -2, 0, 0, 10, 0, 0);
        Lin r4 = Lin.row();
        bHw = half(r4, this::pickHw, 1.4f, false);
        bAuto = half(r4, this::toggleAutostart, 1, true);
        form.add(r4, -1, -2, 0, 0, 10, 0, 0);
        Lin r5 = Lin.row();
        bE2 = half(r5, () -> App.push(new E2ConfigPage()), 1.4f, false);
        half(r5, App::quit, 1, true).setText("Programm beenden …");
        form.add(r5, -1, -2, 0, 0, 10, 0, 0);
        Lin r6 = Lin.row();
        bStatus = half(r6, () -> { App.setStatusBar(!StatusBar.enabled()); showMore(); }, 1.4f, false);
        half(r6, () -> Dialogs.message("Info", "Mediathek Rekorder " + Main.version() + " für Linux\nJava "
                + System.getProperty("java.version") + " · " + System.getProperty("os.arch") + "\n\nF9: Statusleiste ein/aus · F11: Vollbild"), 1, true)
                .setText("Info …");
        form.add(r6, -1, -2, 0, 0, 10, 0, 0);
        showMore();
    }

    @Override void shown() { if (!two && bDrive2 != null) showMore(); }

    private void showMore() {
        bAd.setText(Prefs.hideAd() ? "Hörfassungen: aus" : "Hörfassungen: an");
        bTarget.setText("Aufnahmen speichern: " + (Prefs.local() ? "LOKAL" : "NETZ"));
        bPlayer.setText("Videoplayer: " + (Prefs.player().equals("vlc") ? "VLC" : "mpv"));
        bDrive2.setText(Prefs.has2() ? "Netzlaufwerk 2: " + Prefs.name2(Prefs.config2()) + " …" : "Netzlaufwerk 2 …");
        int so = Math.max(0, Math.min(SearchPage.SORTS.length - 1, Prefs.integer("sort", 0)));
        bSort.setText("Sortierung: " + SearchPage.SORTS[so]);
        String e2 = Prefs.e2()[0];
        bE2.setText(e2.isEmpty() ? "Enigma2-Receiver (E2) einrichten …" : "Enigma2-Receiver (E2): " + e2 + " …");
        int hw = java.util.Arrays.asList(HWDEC).indexOf(Prefs.hwdec());
        bHw.setText("Hardware-Dekodierung: " + (hw < 0 ? Prefs.hwdec() : hw == 2 ? "aus" : HWDEC[hw]));
        bAuto.setText("Autostart: " + (Autostart.enabled() ? "an" : "aus"));
        bStatus.setText("Statusleiste (Temperatur, Last): " + (StatusBar.enabled() ? "an" : "aus"));
    }

    private void toggleAutostart() {
        try {
            Autostart.set(!Autostart.enabled());
            App.toast(Autostart.enabled() ? "Startet ab jetzt nach der Anmeldung automatisch" : "Autostart ausgeschaltet");
        } catch (Exception e) {
            Dialogs.message("Autostart", Sftp.explain(e));
        }
        showMore();
    }

    private void pickHw() {
        int cur = java.util.Arrays.asList(HWDEC).indexOf(Prefs.hwdec());
        String[] items = new String[HWDEC.length];
        for (int i = 0; i < items.length; i++) items[i] = HWDEC_NAMES[i] + "\nmpv --hwdec=" + HWDEC[i];
        Dialogs.choose("Hardware-Dekodierung (mpv)", items, cur, i -> {
            Prefs.set("hwdec", HWDEC[i]);
            showMore();
            Dialogs.choose("Bildausgabe (mpv)", new String[]{"Schnell (--profile=fast) – flüssiger auf schwachen Geräten",
                    "Hohe Qualität (mpv-Vorgabe)"}, Prefs.fastOutput() ? 0 : 1, k -> Prefs.set("mpvFast", k == 0));
        });
    }

    private void pickSort() {
        Dialogs.choose("Sortierung der Suchtreffer", SearchPage.SORTS, Prefs.integer("sort", 0), i -> {
            Prefs.set("sort", i);
            showMore();
        });
    }

    private void pickPlayer() {
        String[] items = {"mpv – spult genau, auch in .ts-Dateien und Live-Streams, Hardware-Dekodierung",
                "VLC – muss installiert sein (sudo apt install vlc)"};
        Dialogs.choose("Womit sollen Filme abgespielt werden?", items, Prefs.player().equals("vlc") ? 1 : 0, i -> {
            Prefs.set("player", i == 0 ? "mpv" : "vlc");
            if (i == 1 && !Player.has("vlc")) App.toast("VLC ist nicht installiert – es wird mpv genommen");
            showMore();
        });
    }

    // ------------------------------------------------------------------ Adressen für HBV / EPG

    private void checkUrls() {
        if (busy) return;
        try {
            MdkPage.setup();
        } catch (Exception e) {
            Dialogs.message("Adressen-Datei", Sftp.explain(e));
            return;
        }
        busy = true;
        bUrls.setEnabled(false);
        log.setText("Lade den Quelltext des Kodi-Addons ARDundZDF von GitHub und vergleiche die Adressen …");
        new Thread(() -> {
            UrlUpdate.Result r = null;
            String err = null;
            try {
                r = UrlUpdate.check();
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final UrlUpdate.Result res = r;
            final String error = err;
            Ui.later(() -> {
                busy = false;
                bUrls.setEnabled(true);
                if (!alive) return;
                if (res == null) log.setText("URL-Prüfung fehlgeschlagen:\n" + error);
                else showUrlResult(res);
            });
        }).start();
    }

    private void showUrlResult(UrlUpdate.Result r) {
        StringBuilder b = new StringBuilder("Adressen für HBV/EPG im Vergleich mit dem Kodi-Addon:\n");
        b.append(r.same).append(" gleich, ").append(r.changes.size()).append(" geändert, ").append(r.missing).append(" nicht gefunden\n");
        int own = Urls.overrideCount();
        if (own > 0) b.append(own).append(" Adresse(n) stammen aus einem früheren Update\n");
        b.append('\n');
        for (String line : r.report) b.append(line).append('\n');
        log.setText(b.toString());
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (!r.changes.isEmpty()) {
            opts.add(r.changes.size() + " neue Adresse(n) übernehmen");
            acts.add(() -> {
                try {
                    UrlUpdate.apply(r);
                    App.toast("Neue Adressen übernommen – gelten ab sofort");
                    log.append("→ Übernommen.", Ui.OK);
                } catch (Exception e) {
                    Dialogs.message("Speichern fehlgeschlagen", Sftp.explain(e));
                }
            });
        }
        if (own > 0) {
            opts.add("Auf die Adressen des Programms zurücksetzen");
            acts.add(() -> {
                try {
                    Urls.reset();
                    App.toast("Zurückgesetzt");
                    log.append("→ Auf die Vorgaben zurückgesetzt.", Ui.OK);
                } catch (Exception e) {
                    Dialogs.message("Zurücksetzen fehlgeschlagen", Sftp.explain(e));
                }
            });
        }
        if (opts.isEmpty()) {
            App.toast("Alle Adressen sind aktuell");
            return;
        }
        opts.add("Nichts ändern");
        acts.add(() -> { });
        Dialogs.actions("URL-Prüfung", opts, acts);
    }

    private void remove2() {
        Dialogs.confirm("Netzlaufwerk 2 entfernen?", "Die Zugangsdaten werden aus dem Programm gelöscht. Auf dem Server wird nichts verändert.",
                "Entfernen", () -> {
                    Prefs.remove2();
                    App.toast("Netzlaufwerk 2 entfernt");
                    App.pop(this);
                });
    }

    private void persist(SftpConfig c) {
        if (two) Prefs.save2(c);
        else Prefs.save(c);
    }

    private static long freeLocal() {
        File d = Prefs.localDir();
        while (d != null && !d.isDirectory()) d = d.getParentFile();
        return d == null ? 0 : d.getUsableSpace();
    }

    private void pickTarget() {
        long free = freeLocal();
        boolean enough = free >= MIN_LOCAL;
        String[] items = {"NETZ – Netzlaufwerk (SFTP): " + (saved.isComplete() ? saved.display() : "noch nicht eingerichtet"),
                "LOKAL – " + Prefs.localDir().getAbsolutePath() + " · " + Fmt.bytes(free) + " frei"
                        + (enough ? "" : " (zu wenig, mind. " + Fmt.bytes(MIN_LOCAL) + ")")};
        Dialogs.choose("Wo sollen neue Aufnahmen gespeichert werden?", items, Prefs.local() ? 1 : 0, i -> {
            if (i == 0) setTarget(false);
            else if (!enough) Dialogs.message("Zu wenig Speicher", "Es sind nur " + Fmt.bytes(free) + " frei. Für lokale Aufnahmen "
                    + "werden mindestens " + Fmt.bytes(MIN_LOCAL) + " benötigt.");
            else setTarget(true);
        });
    }

    private void setTarget(boolean local) {
        if (local) {
            File d = Prefs.localDir();
            if (!d.isDirectory() && !d.mkdirs()) {
                Dialogs.message("Ordner nicht anlegbar", d.getAbsolutePath() + " kann nicht angelegt werden.");
                return;
            }
        }
        Prefs.setLocal(local);
        showMore();
        TxtSync.sync();
        App.toast(local ? "Neue Aufnahmen: lokal in " + Prefs.localDir().getAbsolutePath() : "Neue Aufnahmen: auf dem Netzlaufwerk");
    }

    private Ui.Field field(Lin form, String label, String hint, String value, boolean hidden, Ui.Button extra) {
        Lin r = Lin.row();
        r.add(new Ui.Label(label, 16, Ui.MUTED, false), 96, -2, 0, 0, 0, 8, 0);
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

    private SftpConfig read(boolean needDir) {
        SftpConfig c = new SftpConfig();
        c.host = host.value().trim();
        c.user = user.value().trim();
        c.pass = pass.value();
        c.dir = dir.value().trim();
        try { c.port = Integer.parseInt(port.value().trim()); } catch (NumberFormatException e) { c.port = 0; }
        if (c.host.equals(saved.host) && c.port == saved.port) c.hostKey = saved.hostKey;
        String missing = c.host.isEmpty() ? "Server" : c.port < 1 || c.port > 65535 ? "gültiger Port" : c.user.isEmpty() ? "Benutzer"
                : needDir && c.dir.isEmpty() ? (two ? "Ordner" : "Zielordner") : null;
        if (missing != null) {
            Dialogs.message("Angabe fehlt", missing + " fehlt.");
            return null;
        }
        return c;
    }

    private void save() {
        SftpConfig c = read(true);
        if (c == null) return;
        persist(c);
        saved = c;
        App.toast("Einstellungen gespeichert");
        App.pop(this);
    }

    private void append(String s, Color color) {
        log.append(s, color);
    }

    private void setBusy(boolean b) {
        busy = b;
        bTest.setText(b ? "Test läuft …" : "TEST");
    }

    private void test(boolean createDir) {
        if (busy) return;
        SftpConfig c = read(true);
        if (c == null) return;
        setBusy(true);
        log.setText("");
        append("Teste " + c.display(), Ui.TEXT);
        new Thread(() -> {
            String fp = null;
            Exception err = null;
            try {
                Sftp.Log l = (ok, t) -> Ui.later(() -> append((ok ? "✓ " : "⚠ ") + t, ok ? Ui.OK : Ui.ACCENT));
                fp = two ? Sftp.testRead(c, l) : Sftp.test(c, createDir, l);
            } catch (Exception e) {
                err = e;
            }
            final String key = fp;
            final Exception ex = err;
            Ui.later(() -> { if (alive) tested(c, key, ex); });
        }).start();
    }

    private void tested(SftpConfig c, String key, Exception ex) {
        setBusy(false);
        if (ex == null) {
            c.hostKey = key;
            persist(c);
            saved = c;
            append("\nAlles in Ordnung – Konfiguration funktioniert und wurde gespeichert.", Ui.OK);
            return;
        }
        append("✗ " + Sftp.explain(ex), Ui.BAD);
        if (ex instanceof Sftp.DirMissing) {
            Dialogs.ask("Ordner fehlt", "„" + c.cleanDir() + "“ gibt es auf dem Server nicht. Jetzt anlegen?\n\n"
                            + "Achtung: Falls die Platte gerade nicht eingehängt ist, würde der Ordner auf der Systemplatte landen.",
                    new String[]{"Anlegen", "Nein"}, new Runnable[]{() -> test(true), null}, 1);
        } else if (ex instanceof Sftp.HostKeyChanged) {
            String fp = ((Sftp.HostKeyChanged) ex).fingerprint;
            Dialogs.ask("Server-Schlüssel geändert", "Der Server weist sich mit einem anderen Schlüssel aus als bisher. Das ist normal nach einer "
                            + "Neuinstallation – sonst Vorsicht!\n\n" + fp,
                    new String[]{"Neuen Schlüssel annehmen", "Abbrechen"}, new Runnable[]{() -> {
                        saved.hostKey = fp;
                        persist(saved);
                        test(false);
                    }, null}, 1);
        }
    }

    // ------------------------------------------------------------------ Live-Sender

    private void liveList(int selected) {
        String[] items = new String[Live.KEYS.length];
        for (int i = 0; i < items.length; i++) {
            String u = Live.url(i);
            items[i] = Live.NAMES[i] + (u.equals(Live.DEFAULTS[i]) ? "" : "  (geändert)") + "\n" + u;
        }
        Dialogs.menu("Adressen der Live-Streams", items, selected, this::liveEdit);
    }

    private void liveEdit(int i) {
        Dialogs.Overlay o = new Dialogs.Overlay(760);
        o.box.add(new Ui.Label(Live.NAMES[i] + " – Live-Adresse", 20, Ui.TEXT, true), -1, -2, 0, 0, 0, 0, 12);
        Ui.Field e = new Ui.Field(Live.DEFAULTS[i], false);
        e.title = Live.NAMES[i] + " – Live-Adresse";
        e.setValue(Live.url(i));
        o.box.add(e, -1, -2, 0, 0, 0, 0, 14);
        Lin row = Lin.row();
        row.add(new Ui.Button("Speichern", () -> { o.close(); liveSave(i, e.value()); }), -2, -2, 1, 0, 0, 10, 0);
        row.add(new Ui.Button("Standard", () -> { o.close(); liveSave(i, ""); }), -2, -2, 1, 0, 0, 10, 0);
        row.add(new Ui.Button("Abbrechen", () -> { o.close(); liveList(i); }), -2, -2, 1, 0, 0, 0, 0);
        o.box.add(row, -1, -2);
        o.first = e;
        o.open();
    }

    private void liveSave(int i, String url) {
        String u = url.trim();
        if (!u.isEmpty() && !u.matches("(?i)https?://\\S+")) {
            Dialogs.message("Ungültige Adresse", "Die Adresse muss mit http:// oder https:// beginnen.");
            return;
        }
        Live.setUrl(i, u);
        String now = Live.url(i);
        App.toast(Live.NAMES[i] + ": gespeichert, prüfe …");
        new Thread(() -> {
            String err = null;
            try {
                Http.open("GET", now, 0, 1).disconnect();
            } catch (Exception x) {
                err = Sftp.explain(x);
            }
            final String error = err;
            Ui.later(() -> {
                if (!alive) return;
                if (error == null) App.toast(Live.NAMES[i] + ": Stream erreichbar ✓");
                else Dialogs.message(Live.NAMES[i] + ": Stream antwortet nicht", error + "\n\n" + now);
                if (error == null) liveList(i);
            });
        }).start();
    }

    // ------------------------------------------------------------------ Ordnerauswahl

    private void browse() {
        SftpConfig c = read(false);
        if (c == null || busy) return;
        String start = c.dir.isEmpty() ? "/" : c.cleanDir();
        busy = true;
        bDir.setText("Verbinde …");
        new Thread(() -> {
            try (Sftp s = Sftp.open(c)) {
                String d = start;
                while (d.length() > 1 && !s.isDir(d)) d = parent(d);
                listed(d, s.dirs(d), null);
            } catch (Exception e) {
                listed(null, null, e);
            }
        }).start();
    }

    private void open(String path) {
        SftpConfig c = read(false);
        if (c == null || busy) return;
        busy = true;
        bDir.setText("Lese …");
        new Thread(() -> {
            try (Sftp s = Sftp.open(c)) {
                listed(path, s.dirs(path), null);
            } catch (Exception e) {
                listed(null, null, e);
            }
        }).start();
    }

    private static String parent(String d) {
        int i = d.lastIndexOf('/');
        return i <= 0 ? "/" : d.substring(0, i);
    }

    private void listed(String path, List<String> dirs, Exception e) {
        Ui.later(() -> {
            if (!alive) return;
            busy = false;
            bDir.setText("Wählen …");
            if (e != null) {
                Dialogs.message("Ordner nicht lesbar", Sftp.explain(e));
                return;
            }
            List<String> items = new ArrayList<>();
            items.add("✓  Diesen Ordner verwenden");
            boolean up = !path.equals("/");
            if (up) items.add("↑  Übergeordneter Ordner");
            int head = items.size();
            for (String d : dirs) items.add("▸  " + d);
            Dialogs.menu(path, items.toArray(new String[0]), i -> {
                if (i == 0) {
                    dir.setValue(path.equals("/") ? "/" : path + "/");
                    bTest.requestFocusInWindow();
                } else if (up && i == 1) open(parent(path));
                else open(path.equals("/") ? "/" + dirs.get(i - head) : path + "/" + dirs.get(i - head));
            });
        });
    }
}
