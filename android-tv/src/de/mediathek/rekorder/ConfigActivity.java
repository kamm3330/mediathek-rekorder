package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * SFTP-Einstellungen mit Verbindungstest und Ordnerauswahl. Mit Extra „drive“ = 2 dieselbe Seite für das zweite
 * Netzlaufwerk (nur Abspielen und Löschen, es wird dort nichts gespeichert).
 */
public class ConfigActivity extends BaseActivity {
    static final String DRIVE = "drive";
    private static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD; // Tastatur ohne Autokorrektur
    private static final int HIDDEN = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;

    private EditText host, port, user, pass, dir;
    /** Lokal speichern erst ab so viel freiem Platz. */
    private static final long MIN_LOCAL = 2_000_000_000L;
    private Button bTest, bShow, bDir, bAd, bTarget, bPlayer, bDrive2, bSort, bUrls, bE2, bChannel, bTheme, bFont, bHbvImg, bRss,
            bPics, bSlide, bLists, bDocs1, bDocs2, bWeather, bMail, bMailPin, bYoutube, bTmdb, bPlace, bPrinter, bMenu, bSaver, bHaos;
    /** Seite für Netzlaufwerk 2? */
    private boolean two;
    /** 1 = Aufnahmen, 2 = Netzlaufwerk 2, 3 = Bilder, 4 = Playlisten. */
    private int drive;
    private TextView log;
    private ScrollView logScroll;
    private SftpConfig saved;
    private boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        drive = getIntent().getIntExtra(DRIVE, 1);
        two = drive >= 2;
        saved = drive >= 5 ? Prefs.configDocs(this, drive - 4) : drive == 4 ? Prefs.configLists(this) : drive == 3 ? Prefs.configPics(this) : two ? Prefs.config2(this) : Prefs.config(this);
        if (drive >= 3 && saved.host.isEmpty()) { // Vorschlag: gleicher Server wie die Aufnahmen
            SftpConfig one = Prefs.config(this);
            saved.host = one.host;
            saved.port = one.port;
            saved.user = one.user;
            saved.pass = one.pass;
            saved.hostKey = one.hostKey;
        }
        LinearLayout p = Ui.page(this, drive >= 5 ? "Einstellungen · PDF-Ordner " + (drive - 4) + " (SFTP / SSHFS, Menü „PDF“)" : drive == 4 ? "Einstellungen · Playlist-Ordner (SFTP / SSHFS)" : drive == 3 ? "Einstellungen · Bilder (Menü „Bilder“ und Diashow bei Radio/Podcast)"
                : two ? "Einstellungen · Netzlaufwerk 2 (nur Abspielen und Löschen)"
                : "Einstellungen · Netzlaufwerk (SFTP / SSHFS)");
        LinearLayout body = Ui.row(this);
        body.setClipChildren(true); // gescrollte Knöpfe nicht über die Überschrift zeichnen

        LinearLayout form = Ui.col(this);
        host = field(form, "Server", "z. B. 192.168.0.100", saved.host, TEXT, null);
        port = field(form, "Port", "22", String.valueOf(saved.port), InputType.TYPE_CLASS_NUMBER, null);
        user = field(form, "Benutzer", "Benutzername auf dem Server", saved.user, TEXT, null);
        bShow = Ui.button(this, "Zeigen", this::togglePassword);
        pass = field(form, "Passwort", "Passwort", saved.pass, HIDDEN, bShow);
        bDir = Ui.button(this, "Wählen …", this::browse);
        dir = field(form, drive >= 4 ? "Ordner" : drive == 3 ? "Bilder-Ordner" : two ? "Ordner" : "Zielordner",
                drive >= 5 ? "z. B. /mnt/hd/Dokumente/" : drive == 4 ? "z. B. /mnt/hd/Musik/Playlisten/" : drive == 3 ? "z. B. /mnt/hd/USER/Bilder/" : two ? "z. B. /mnt/filme/" : "/mnt/hd/KINO/", saved.dir, TEXT, bDir);

        LinearLayout buttons = Ui.row(this);
        bTest = Ui.button(this, "TEST", () -> test(false));
        // Breite nach Text, Restplatz gleichmäßig verteilt
        buttons.addView(bTest, Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        buttons.addView(Ui.button(this, "Speichern", this::save), Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        if (two) buttons.addView(Ui.button(this, "Entfernen", this::remove2), Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        else buttons.addView(Ui.button(this, "Live-Sender", this::liveList), Ui.lp(this, -2, -2, 1, 0, 0, 10, 0));
        buttons.addView(Ui.button(this, "Abbrechen", this::finish), Ui.lp(this, -2, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bTest, buttons.getChildAt(3));
        form.addView(buttons, Ui.lp(this, -1, -2, 0, 0, 14, 0, 0));

        // Gelten sofort, ohne „Speichern“
        if (!two) moreRows(form);
        ScrollView formScroll = new ScrollView(this);
        formScroll.setFillViewport(true);
        formScroll.addView(form);
        body.addView(formScroll, Ui.lp(this, 0, -1, 1.25f, 0, 0, 24, 0));

        LinearLayout right = Ui.col(this);
        right.setBackground(Ui.shape(this, Ui.PANEL, 0));
        right.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        right.addView(Ui.text(this, "Testergebnis", 17, Ui.TEXT, true), Ui.lp(this, -1, -2, 0, 0, 0, 0, 8));
        log = Ui.text(this, "", 15, Ui.MUTED, false);
        log.setLineSpacing(0, 1.2f);
        log.setText(drive >= 5 ? "Die Dokumente aus diesem Ordner (mit Unterordnern) zeigt das Menü „PDF“: PDF, Word (docx), Excel (xlsx), "
                + "PowerPoint (pptx), OpenOffice (odt, ods, odp) und Text.\n\nZum Anzeigen wird die Datei kurz in den Zwischenspeicher der App "
                + "geladen und beim Schließen wieder gelöscht.\n\nMit TEST wird geprüft: Erreichbarkeit, Anmeldung und ob der Ordner "
                + "lesbar ist. Es wird nichts geschrieben."
                : drive == 4 ? "Die Playlisten aus diesem Ordner (auch in Unterordnern) zeigt das Menü „Playlist“: m3u, m3u8, pls, xspf, "
                + "asx und wpl, mit Musik, Videos und Internet-Adressen. Ordner mit Musik oder Videos ohne Playlist lassen sich ebenfalls abspielen.\n\n"
                + "Die Titel dürfen auch außerhalb dieses Ordners auf demselben Server liegen.\n\nMit TEST wird geprüft: Erreichbarkeit, "
                + "Anmeldung und ob der Ordner lesbar ist. Es wird nichts geschrieben."
                : drive == 3 ? "Die Bilder aus diesem Ordner (mit Unterordnern) zeigt das Menü „Bilder“. Bei Radio und Podcast "
                + "läuft damit eine Diashow (Einstellungen: „Diashow“).\n\nDie Bilder werden nur in den Arbeitsspeicher geladen, "
                + "auf dem Fernseher wird nichts gespeichert.\n\nMit TEST wird geprüft: Erreichbarkeit, Anmeldung und ob der Ordner "
                + "lesbar ist. Es wird nichts geschrieben."
                : two ? "Netzlaufwerk 2 erscheint oben in der Liste „Aufnahmen“. Dort lassen sich Filme (auch in Unterordnern) "
                + "abspielen und löschen; gespeichert wird auf diesem Laufwerk nichts.\n\nMit TEST wird geprüft: Erreichbarkeit, "
                + "Anmeldung und ob der Ordner lesbar ist. Es wird nichts geschrieben."
                : "Mit TEST wird geprüft: Erreichbarkeit, Anmeldung, Zielordner, Schreiben, Zurücklesen, "
                + "Fortsetzen, Umbenennen, Löschen und freier Speicher.\n\nEs wird dafür kurz eine 4-MB-Testdatei angelegt und wieder gelöscht.");
        logScroll = new ScrollView(this);
        logScroll.setFocusable(false);
        logScroll.addView(log);
        right.addView(logScroll, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        body.addView(right, Ui.lp(this, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        View start = saved.host.isEmpty() ? host : saved.user.isEmpty() ? user : bTest;
        int ff = getIntent().getIntExtra("focusFont", 0);
        if (ff > 0 && bFont != null) { // nach Änderung der Schriftgröße: Fokus bleibt auf den Knöpfen
            LinearLayout row = (LinearLayout) bFont.getParent();
            start = row.getChildAt(ff - 1);
            getIntent().removeExtra("focusFont");
        }
        final View first = start;
        first.post(first::requestFocus);
    }

    /** Knöpfe, die sofort gelten (nur Seite für Netzlaufwerk 1). */
    private void moreRows(LinearLayout form) {
        LinearLayout more0 = Ui.row(this);
        bMenu = Ui.button(this, "", () -> MenuBar.edit(this, this::showMore));
        more0.addView(bMenu, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        bSaver = Ui.button(this, "", () -> ScreenSaver.settings(this, this::showMore));
        more0.addView(bSaver, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bMenu, bSaver);
        form.addView(more0, Ui.lp(this, -1, -2, 0, 0, 12, 0, 0));

        LinearLayout more = Ui.row(this);
        bTarget = Ui.button(this, "", this::pickTarget);
        more.addView(bTarget, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bAd = Ui.button(this, "", () -> {
            Prefs.sp(this).edit().putBoolean("hideAd", !Prefs.hideAd(this)).apply();
            showMore();
        });
        more.addView(bAd, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bTarget, bAd);
        form.addView(more, Ui.lp(this, -1, -2, 0, 0, 12, 0, 0));

        LinearLayout more2 = Ui.row(this);
        bPlayer = Ui.button(this, "", this::pickPlayer);
        more2.addView(bPlayer, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bDrive2 = Ui.button(this, "", () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra(DRIVE, 2)));
        more2.addView(bDrive2, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bPlayer, bDrive2);
        form.addView(more2, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Sortierung der Trefferliste (früher Knopf „Neueste zuerst“ auf der Suchseite) und Adressen für „HBV“/„EPG“
        LinearLayout more3 = Ui.row(this);
        bSort = Ui.button(this, "", this::pickSort);
        more3.addView(bSort, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bUrls = Ui.button(this, "HBV/EPG: URLs prüfen …", this::checkUrls);
        more3.addView(bUrls, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bSort, bUrls);
        form.addView(more3, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Enigma2-Receiver für den Knopf „E2“ (eigene Seite: Adresse, Benutzer, Passwort, Test, Senderliste)
        LinearLayout more4 = Ui.row(this);
        bE2 = Ui.button(this, "", () -> startActivity(new android.content.Intent(this, E2ConfigActivity.class)));
        more4.addView(bE2, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bE2, bE2);
        form.addView(more4, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Neues Design: Sender-Filter der Mediathek (früher Knopf „Sender: alle“), Farbschema, Schriftgröße, HBV-Bilder, RSS-Schrift
        LinearLayout more5 = Ui.row(this);
        bChannel = Ui.button(this, "", this::pickChannel);
        more5.addView(bChannel, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bTheme = Ui.button(this, "", this::pickTheme);
        more5.addView(bTheme, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bChannel, bTheme);
        form.addView(more5, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more6 = Ui.row(this);
        Button minus = Ui.button(this, "Schrift −", () -> font(-5));
        more6.addView(minus, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        bFont = Ui.button(this, "", () -> font(0));
        more6.addView(bFont, Ui.lp(this, 0, -2, 1.2f, 0, 0, 10, 0));
        Button plus = Ui.button(this, "Schrift +", () -> font(5));
        more6.addView(plus, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(minus, plus);
        form.addView(more6, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more7 = Ui.row(this);
        bHbvImg = Ui.button(this, "", () -> {
            Prefs.setHbvImages(this, !Prefs.hbvImages(this));
            showMore();
        });
        more7.addView(bHbvImg, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bRss = Ui.button(this, "", this::pickRss);
        more7.addView(bRss, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bHbvImg, bRss);
        form.addView(more7, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more8 = Ui.row(this);
        bPics = Ui.button(this, "", () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra(DRIVE, 3)));
        more8.addView(bPics, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bSlide = Ui.button(this, "", this::pickSlide);
        more8.addView(bSlide, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bPics, bSlide);
        form.addView(more8, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more9 = Ui.row(this);
        bLists = Ui.button(this, "", () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra(DRIVE, 4)));
        more9.addView(bLists, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bLists, bLists);
        form.addView(more9, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Menü „PDF“: zwei Ordner (Auswahl oben rechts im Menü)
        LinearLayout more10 = Ui.row(this);
        bDocs1 = Ui.button(this, "", () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra(DRIVE, 5)));
        more10.addView(bDocs1, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        bDocs2 = Ui.button(this, "", () -> startActivity(new android.content.Intent(this, ConfigActivity.class).putExtra(DRIVE, 6)));
        more10.addView(bDocs2, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bDocs1, bDocs2);
        form.addView(more10, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Menü „Wetter“: vier Bild-Adressen
        LinearLayout more11 = Ui.row(this);
        bWeather = Ui.button(this, "Wetter: 4 Bild-Adressen …", this::weatherUrls);
        more11.addView(bWeather, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bWeather, bWeather);
        form.addView(more11, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Menü „E-Mail“: Postfach und PIN; Menü „YouTube“: API-Schlüssel
        LinearLayout more12 = Ui.row(this);
        bMail = Ui.button(this, "", () -> MailSetup.account(this, this::showMore));
        more12.addView(bMail, Ui.lp(this, 0, -2, 1.4f, 0, 0, 10, 0));
        bMailPin = Ui.button(this, "E-Mail: PIN ändern …", this::changePin);
        more12.addView(bMailPin, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bMail, bMailPin);
        form.addView(more12, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more13 = Ui.row(this);
        bYoutube = Ui.button(this, "", () -> YoutubePanel.askKey(this, this::showMore));
        more13.addView(bYoutube, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        bTmdb = Ui.button(this, "", () -> KinoAccess.askKey(this, this::showMore)); // Menü „KINO“
        more13.addView(bTmdb, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bYoutube, bTmdb);
        form.addView(more13, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        // Menü „SKY“: Standort; „Drucken“ im Menü „PDF“
        LinearLayout more14 = Ui.row(this);
        bPlace = Ui.button(this, "", () -> SkyPlace.ask(this, this::showMore));
        more14.addView(bPlace, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        bPrinter = Ui.button(this, "", () -> Printing.choose(this, p -> showMore()));
        more14.addView(bPrinter, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bPlace, bPrinter);
        form.addView(more14, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more16 = Ui.row(this); // Menü „HAOS“
        bHaos = Ui.button(this, "", () -> HaosPanel.settings(this, this::showMore));
        more16.addView(bHaos, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bHaos, bHaos);
        form.addView(more16, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));

        LinearLayout more15 = Ui.row(this);
        Button bExport = Ui.button(this, "Alles speichern (Datei) …", () -> Backup.export(this));
        more15.addView(bExport, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        Button bImport = Ui.button(this, "Alles laden (Datei) …", () -> Backup.restore(this));
        more15.addView(bImport, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(bExport, bImport);
        form.addView(more15, Ui.lp(this, -1, -2, 0, 0, 10, 0, 0));
        showMore();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!two && bDrive2 != null) showMore(); // nach Rückkehr von Netzlaufwerk 2
    }

    private void showMore() {
        bMenu.setText("Menü links: " + MenuBar.summary(this) + " …");
        bSaver.setText("Schoner: " + ScreenSaver.summary(this) + " …");
        bHaos.setText("Home Assistant (HAOS): " + (HaosPanel.ready(this) ? HaosPanel.url(this).replaceFirst("^https?://", "") : "einrichten") + " …");
        bAd.setText(Prefs.hideAd(this) ? "Hörfassungen: aus" : "Hörfassungen: an");
        bTarget.setText("Aufnahmen speichern: " + (Prefs.local(this) ? "LOKAL" : "NETZ"));
        bPlayer.setText("Videoplayer: " + (Prefs.internalPlayer(this) ? "INTERN" : "VLC"));
        bDrive2.setText(Prefs.has2(this) ? "Netzlaufwerk 2: " + Prefs.name2(Prefs.config2(this)) + " …" : "Netzlaufwerk 2 …");
        int so = Math.max(0, Math.min(MediathekPanel.SORTS.length - 1, Prefs.sp(this).getInt("sort", 0)));
        bSort.setText("Sortierung: " + MediathekPanel.SORTS[so]);
        String e2 = Prefs.e2(this)[0];
        bE2.setText(e2.isEmpty() ? "Enigma2-Receiver (TV) einrichten …" : "Enigma2-Receiver (TV): " + e2 + " …");
        String ch = Prefs.channel(this);
        bChannel.setText("Mediathek-Sender: " + (ch.isEmpty() ? "alle" : ch));
        bTheme.setText("Farbschema: " + Ui.schemeName(Prefs.scheme(this)).replace(" (Standard)", "").replace(" (dunkel, orange)", "").replace(" (Farben selbst wählen) …", ""));
        bFont.setText("Schriftgröße: " + Prefs.fontPercent(this) + " %");
        bHbvImg.setText("HBV: Bilder " + (Prefs.hbvImages(this) ? "laden" : "nicht laden"));
        bRss.setText("RSS-Schrift: " + Prefs.rssFont(this));
        bPics.setText(Prefs.hasPics(this) ? "Bilder: " + Prefs.configPics(this).cleanDir() + " …" : "Bilder-Ordner (Diashow) …");
        bLists.setText(Prefs.hasLists(this) ? "Playlisten: " + Prefs.configLists(this).cleanDir() + " …" : "Playlist-Ordner einrichten …");
        bDocs1.setText(Prefs.hasDocs(this, 1) ? "PDF 1: " + Prefs.configDocs(this, 1).cleanDir() + " …" : "PDF-Ordner 1 einrichten …");
        bDocs2.setText(Prefs.hasDocs(this, 2) ? "PDF 2: " + Prefs.configDocs(this, 2).cleanDir() + " …" : "PDF-Ordner 2 einrichten …");
        de.mediathek.rekorder.core.MailBox.Config mc = Prefs.mail(this);
        bMail.setText(mc.isComplete() ? "E-Mail: " + mc.user + " …" : "E-Mail-Konto einrichten …");
        bYoutube.setText("YouTube-API-Schlüssel: " + (Prefs.youtube(this).isEmpty() ? "fehlt …" : "eingerichtet …"));
        bTmdb.setText("TMDb-Schlüssel (KINO): " + (Prefs.key(this, KinoAccess.KEY).isEmpty() ? "fehlt …" : "eingerichtet …"));
        bPlace.setText("Standort: " + SkyPlace.name(this) + " …");
        de.mediathek.rekorder.core.Ipp.Printer pr = Printing.saved(this);
        bPrinter.setText(pr == null ? "Drucker wählen …" : "Drucker: " + pr.name + " …");
        int ss = Prefs.slideSeconds(this);
        bSlide.setText("Diashow bei Radio/Podcast: " + (ss == 0 ? "aus" : ss + " s"));
    }

    /** Die PIN lässt sich nur mit der alten PIN ändern, daher im Bereich „E-Mail“ selbst. */
    private void changePin() {
        if (!Prefs.mail(this).isComplete()) { Ui.message(this, "E-Mail", "Bitte zuerst ein E-Mail-Konto einrichten."); return; }
        MailPanel.changePin = android.os.SystemClock.elapsedRealtime() + 60_000;
        startActivity(new android.content.Intent(this, HomeActivity.class).putExtra(HomeActivity.SECTION, HomeActivity.MAIL));
        finish();
    }

    /** Vier Eingabefelder für die Bilder im Menü „Wetter“ (JPG, PNG oder animiertes GIF). */
    private void weatherUrls() {
        String[] cur = Prefs.weather(this);
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), 0);
        EditText[] f = new EditText[4];
        for (int i = 0; i < 4; i++) {
            box.addView(Ui.text(this, "Bild " + (i + 1), 13, Ui.MUTED, false), Ui.lp(this, -1, -2, 0, 0, i == 0 ? 0 : 8, 0, 2));
            f[i] = Ui.edit(this, "https://… (leer = kein Bild)", TEXT);
            f[i].setTextSize(14);
            f[i].setText(cur[i]);
            box.addView(f[i], Ui.lp(this, -1, -2, 0, 0, 0, 0, 0));
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Wetter: Bild-Adressen (JPG, PNG, animiertes GIF)").setView(sv)
                .setPositiveButton("Speichern", (x, w) -> {
                    String[] u = new String[4];
                    for (int i = 0; i < 4; i++) u[i] = f[i].getText().toString();
                    Prefs.setWeather(this, u);
                    Toast.makeText(this, "Wetter-Adressen gespeichert", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Vorgaben (DWD)", (x, w) -> {
                    Prefs.setWeather(this, Prefs.WEATHER_DEFAULTS);
                    Toast.makeText(this, "DWD-Vorgaben wiederhergestellt", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Abbrechen", null).create();
        d.show();
        f[0].requestFocus();
    }

    private static final int[] SLIDE = {0, 5, 10, 20, 30, 60};

    private void pickSlide() {
        String[] t = new String[SLIDE.length];
        int cur = 0;
        for (int i = 0; i < SLIDE.length; i++) {
            t[i] = SLIDE[i] == 0 ? "Aus – keine Diashow" : "Bildwechsel alle " + SLIDE[i] + " Sekunden";
            if (SLIDE[i] == Prefs.slideSeconds(this)) cur = i;
        }
        Ui.choose(this, "Diashow (Bilder-Ordner) bei Radio und Podcast", t, cur, i -> {
            Prefs.setSlideSeconds(this, SLIDE[i]);
            showMore();
        });
    }

    private void pickChannel() {
        String[] names = MediathekPanel.CHANNELS.clone();
        names[0] = "Alle Sender";
        Ui.choose(this, "Sender-Filter der Mediathek-Suche", names, java.util.Arrays.asList(MediathekPanel.CHANNELS).indexOf(Prefs.channel(this)), i -> {
            Prefs.sp(this).edit().putString("channel", MediathekPanel.CHANNELS[i]).apply();
            showMore();
        });
    }

    private void pickTheme() {
        Ui.choose(this, "Farbschema (Farben aus KODI Estuary)", Ui.SCHEME_NAMES,
                java.util.Arrays.asList(Ui.SCHEMES).indexOf(Prefs.scheme(this)), i -> {
            if (Ui.SCHEMES[i].equals(Ui.OWN)) { ColorDialog.scheme(this, this::recreate); return; }
            Prefs.setScheme(this, Ui.SCHEMES[i]);
            recreate(); // sofort mit den neuen Farben
        });
    }

    /** Schriftgröße der ganzen App; 0 = auf 90 % (Vorgabe) zurücksetzen. */
    private void font(int delta) {
        int now = Prefs.fontPercent(this);
        int n = delta == 0 ? 90 : now + delta;
        Prefs.setFontPercent(this, n);
        if (Prefs.fontPercent(this) == now) return;
        Toast.makeText(this, "Schriftgröße " + Prefs.fontPercent(this) + " %", Toast.LENGTH_SHORT).show();
        getIntent().putExtra("focusFont", delta < 0 ? 1 : delta > 0 ? 3 : 2);
        recreate();
    }

    private void pickRss() {
        String[] items = new String[11];
        int cur = 0;
        for (int i = 0; i < items.length; i++) {
            int s = 12 + i * 2;
            items[i] = s + (s == 18 ? " (Vorgabe)" : "");
            if (s == Prefs.rssFont(this)) cur = i;
        }
        Ui.choose(this, "Schriftgröße im RSS-Lesebereich", items, cur, i -> {
            Prefs.setRssFont(this, 12 + i * 2);
            showMore();
        });
    }

    private void pickSort() {
        int so = Prefs.sp(this).getInt("sort", 0);
        Ui.choose(this, "Sortierung der Suchtreffer", MediathekPanel.SORTS, so, i -> {
            Prefs.sp(this).edit().putInt("sort", i).apply();
            showMore();
        });
    }

    // ------------------------------------------------------------------ Adressen für HBV / EPG

    /** Vergleicht mdk-urls.txt mit dem aktuellen Quelltext des Kodi-Addons ARDundZDF auf GitHub. */
    private void checkUrls() {
        if (busy) return;
        try {
            MdkActivity.setup(this);
        } catch (Exception e) {
            Ui.message(this, "Adressen-Datei", Sftp.explain(e));
            return;
        }
        busy = true;
        bUrls.setEnabled(false);
        log.setText("Lade den Quelltext des Kodi-Addons ARDundZDF von GitHub und vergleiche die Adressen …");
        new Thread(() -> {
            de.mediathek.rekorder.mdk.UrlUpdate.Result r = null;
            String err = null;
            try {
                r = de.mediathek.rekorder.mdk.UrlUpdate.check();
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final de.mediathek.rekorder.mdk.UrlUpdate.Result res = r;
            final String error = err;
            runOnUiThread(() -> {
                busy = false;
                bUrls.setEnabled(true);
                if (!Ui.alive(this)) return;
                if (res == null) {
                    log.setText("URL-Prüfung fehlgeschlagen:\n" + error);
                    return;
                }
                showUrlResult(res);
            });
        }).start();
    }

    private void showUrlResult(de.mediathek.rekorder.mdk.UrlUpdate.Result r) {
        StringBuilder b = new StringBuilder("Adressen für HBV/EPG im Vergleich mit dem Kodi-Addon:\n");
        b.append(r.same).append(" gleich, ").append(r.changes.size()).append(" geändert, ").append(r.missing).append(" nicht gefunden\n");
        int own = de.mediathek.rekorder.mdk.Urls.overrideCount();
        if (own > 0) b.append(own).append(" Adresse(n) stammen aus einem früheren Update\n");
        b.append('\n');
        for (String line : r.report) b.append(line).append('\n');
        log.setText(b);
        logScroll.scrollTo(0, 0);
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (!r.changes.isEmpty()) {
            opts.add(r.changes.size() + " neue Adresse(n) übernehmen");
            acts.add(() -> {
                try {
                    de.mediathek.rekorder.mdk.UrlUpdate.apply(r);
                    Toast.makeText(this, "Neue Adressen übernommen – gelten ab sofort", Toast.LENGTH_LONG).show();
                    log.append("\n→ Übernommen.");
                } catch (Exception e) {
                    Ui.message(this, "Speichern fehlgeschlagen", Sftp.explain(e));
                }
            });
        }
        if (own > 0) {
            opts.add("Auf die Adressen der App zurücksetzen");
            acts.add(() -> {
                try {
                    de.mediathek.rekorder.mdk.Urls.reset();
                    Toast.makeText(this, "Zurückgesetzt", Toast.LENGTH_LONG).show();
                    log.append("\n→ Auf die Vorgaben der App zurückgesetzt.");
                } catch (Exception e) {
                    Ui.message(this, "Zurücksetzen fehlgeschlagen", Sftp.explain(e));
                }
            });
        }
        if (opts.isEmpty()) {
            Toast.makeText(this, "Alle Adressen sind aktuell", Toast.LENGTH_LONG).show();
            return;
        }
        opts.add("Nichts ändern");
        acts.add(() -> { });
        Ui.menu(this, "URL-Prüfung", opts.toArray(new String[0]), i -> acts.get(i).run());
    }

    private void pickPlayer() {
        String[] items = {"INTERN – eigener Player: spult genau, auch in .ts-Dateien und Live-Streams",
                "VLC – externer Player (muss installiert sein)"};
        Ui.choose(this, "Womit sollen Filme abgespielt werden?", items, Prefs.internalPlayer(this) ? 0 : 1, i -> {
            Prefs.setInternalPlayer(this, i == 0);
            showMore();
        });
    }

    /** Netzlaufwerk 2 vergessen (Nachfrage, „Abbrechen“ vorausgewählt). */
    private void remove2() {
        String what = drive >= 5 ? "PDF-Ordner " + (drive - 4) : drive == 4 ? "Playlist-Ordner" : drive == 3 ? "Bilder-Ordner" : "Netzlaufwerk 2";
        AlertDialog d = new AlertDialog.Builder(this).setTitle(what + " entfernen?")
                .setMessage("Die Zugangsdaten werden aus der App gelöscht. Auf dem Server wird nichts verändert.")
                .setPositiveButton("Entfernen", (x, w) -> {
                    if (drive >= 5) Prefs.removeDocs(this, drive - 4);
                    else if (drive == 4) Prefs.removeLists(this);
                    else if (drive == 3) Prefs.removePics(this);
                    else Prefs.remove2(this);
                    Toast.makeText(this, what + " entfernt", Toast.LENGTH_LONG).show();
                    finish();
                }).setNegativeButton("Abbrechen", null).create();
        d.show();
        Button no = d.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (no != null) no.post(no::requestFocus);
    }

    private void persist(SftpConfig c) {
        if (drive >= 5) Prefs.saveDocs(this, drive - 4, c);
        else if (drive == 4) Prefs.saveLists(this, c);
        else if (drive == 3) Prefs.savePics(this, c);
        else if (two) Prefs.save2(this, c);
        else Prefs.save(this, c);
    }

    private static long freeLocal() {
        java.io.File d = Prefs.localDir();
        java.io.File x = d.isDirectory() ? d : d.getParentFile();
        long f = x == null ? 0 : x.getUsableSpace();
        if (f <= 0) f = android.os.Environment.getExternalStorageDirectory().getUsableSpace();
        return f;
    }

    /** NETZ = Netzlaufwerk (SFTP), LOKAL = Download-Ordner des Geräts, nur bei genug freiem Speicher. */
    private void pickTarget() {
        long free = freeLocal();
        boolean enough = free >= MIN_LOCAL;
        String[] items = {"NETZ – Netzlaufwerk (SFTP): " + (saved.isComplete() ? saved.display() : "noch nicht eingerichtet"),
                "LOKAL – " + Prefs.localDir().getAbsolutePath() + " · " + Fmt.bytes(free) + " frei"
                        + (enough ? "" : " (zu wenig, mind. " + Fmt.bytes(MIN_LOCAL) + ")")};
        Ui.choose(this, "Wo sollen neue Aufnahmen gespeichert werden?", items, Prefs.local(this) ? 1 : 0, i -> {
            if (i == 0) {
                setTarget(false);
            } else if (!enough) {
                Ui.message(this, "Zu wenig Speicher", "Auf dem Gerät sind nur " + Fmt.bytes(free) + " frei. Für lokale Aufnahmen "
                        + "werden mindestens " + Fmt.bytes(MIN_LOCAL) + " benötigt.");
            } else if (android.os.Build.VERSION.SDK_INT < 30
                    && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
            } else {
                setTarget(true);
            }
        });
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code != 7) return;
        if (res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) setTarget(true);
        else Ui.message(this, "Keine Berechtigung", "Ohne Speicher-Berechtigung kann nicht lokal gespeichert werden.");
    }

    private void setTarget(boolean local) {
        if (local) {
            java.io.File d = Prefs.localDir();
            if (!d.isDirectory() && !d.mkdirs()) {
                Ui.message(this, "Ordner nicht anlegbar", d.getAbsolutePath() + " kann nicht angelegt werden.");
                return;
            }
        }
        Prefs.setLocal(this, local);
        showMore();
        TxtSync.sync(this); // Merkliste und Suchverlauf auch im neuen Ordner ablegen
        Toast.makeText(this, local ? "Neue Aufnahmen: lokal in " + Prefs.localDir().getAbsolutePath()
                : "Neue Aufnahmen: auf dem Netzlaufwerk", Toast.LENGTH_LONG).show();
    }

    private EditText field(LinearLayout form, String label, String hint, String value, int type, Button extra) {
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, label, 16, Ui.MUTED, false), Ui.lp(this, 96, -2, 0, 0, 0, 8, 0));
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

    /** Eingaben lesen; bei Fehlern Meldung und null. */
    private SftpConfig read(boolean needDir) {
        SftpConfig c = new SftpConfig();
        c.host = host.getText().toString().trim();
        c.user = user.getText().toString().trim();
        c.pass = pass.getText().toString();
        c.dir = dir.getText().toString().trim();
        try { c.port = Integer.parseInt(port.getText().toString().trim()); } catch (NumberFormatException e) { c.port = 0; }
        // Server-Schlüssel nur behalten, solange es derselbe Server ist
        if (c.host.equals(saved.host) && c.port == saved.port) c.hostKey = saved.hostKey;
        String missing = c.host.isEmpty() ? "Server" : c.port < 1 || c.port > 65535 ? "gültiger Port" : c.user.isEmpty() ? "Benutzer"
                : needDir && c.dir.isEmpty() ? (drive == 3 ? "Bilder-Ordner" : two ? "Ordner" : "Zielordner") : null;
        if (missing != null) {
            Ui.message(this, "Angabe fehlt", missing + " fehlt.");
            return null;
        }
        return c;
    }

    private void save() {
        SftpConfig c = read(true);
        if (c == null) return;
        persist(c);
        saved = c;
        Toast.makeText(this, "Einstellungen gespeichert", Toast.LENGTH_LONG).show();
        finish();
    }

    private void append(String s, int color) {
        SpannableStringBuilder t = new SpannableStringBuilder(log.getText());
        int from = t.length();
        t.append(s).append('\n');
        t.setSpan(new ForegroundColorSpan(color), from, t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        log.setText(t);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        bTest.requestFocus();
    }

    private void setBusy(boolean b) {
        busy = b;
        bTest.setText(b ? "Test läuft …" : "TEST");
    }

    // ------------------------------------------------------------------ Test

    private void test(boolean createDir) {
        if (busy) return;
        SftpConfig c = read(true);
        if (c == null) return;
        Ui.hideKeyboard(bTest);
        setBusy(true);
        log.setText("");
        append("Teste " + c.display(), Ui.TEXT);
        new Thread(() -> {
            String fp = null;
            Exception err = null;
            try {
                Sftp.Log l = (ok, t) -> runOnUiThread(() -> append((ok ? "✓ " : "⚠ ") + t, ok ? Ui.OK : Ui.ACCENT));
                fp = two ? Sftp.testRead(c, drive == 4, l) : Sftp.test(c, createDir, l);
            } catch (Exception e) {
                err = e;
            }
            final String key = fp;
            final Exception ex = err;
            runOnUiThread(() -> { if (Ui.alive(this)) tested(c, key, ex); });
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
            Ui.show(new AlertDialog.Builder(this).setTitle("Ordner fehlt")
                    .setMessage("„" + c.cleanDir() + "“ gibt es auf dem Server nicht. Jetzt anlegen?\n\n"
                            + "Achtung: Falls die Platte gerade nicht eingehängt ist, würde der Ordner auf der Systemplatte landen.")
                    .setPositiveButton("Anlegen", (d, w) -> test(true)).setNegativeButton("Nein", null));
        } else if (ex instanceof Sftp.HostKeyChanged) {
            String fp = ((Sftp.HostKeyChanged) ex).fingerprint;
            Ui.show(new AlertDialog.Builder(this).setTitle("Server-Schlüssel geändert")
                    .setMessage("Der Server weist sich mit einem anderen Schlüssel aus als bisher. Das ist normal nach einer "
                            + "Neuinstallation – sonst Vorsicht!\n\n" + fp)
                    .setPositiveButton("Neuen Schlüssel annehmen", (d, w) -> {
                        saved.hostKey = fp;
                        persist(saved);
                        test(false);
                    }).setNegativeButton("Abbrechen", null));
        }
    }

    // ------------------------------------------------------------------ Live-Sender

    private void liveList() { liveList(0); }

    private void liveList(int selected) {
        String[] items = new String[Live.KEYS.length];
        for (int i = 0; i < items.length; i++) {
            String u = Live.url(this, i);
            items[i] = Live.NAMES[i] + (u.equals(Live.DEFAULTS[i]) ? "" : "  (geändert)") + "\n" + u;
        }
        Ui.menu(this, "Adressen der Live-Streams", items, selected, this::liveEdit);
    }

    private void liveEdit(int i) {
        EditText e = Ui.edit(this, Live.DEFAULTS[i], TEXT);
        e.setText(Live.url(this, i));
        e.setSelection(e.length());
        LinearLayout box = Ui.col(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        box.addView(e);
        android.app.AlertDialog d = new AlertDialog.Builder(this).setTitle(Live.NAMES[i] + " – Live-Adresse").setView(box)
                .setPositiveButton("Speichern", (x, w) -> liveSave(i, e.getText().toString()))
                .setNeutralButton("Standard", (x, w) -> liveSave(i, ""))
                .setNegativeButton("Abbrechen", (x, w) -> liveList(i)).create();
        d.show();
        e.requestFocus();
    }

    /** Speichern und gleich prüfen, ob der Stream antwortet. */
    private void liveSave(int i, String url) {
        String u = url.trim();
        if (!u.isEmpty() && !u.matches("(?i)https?://\\S+")) {
            Ui.message(this, "Ungültige Adresse", "Die Adresse muss mit http:// oder https:// beginnen.");
            return;
        }
        Live.setUrl(this, i, u);
        String now = Live.url(this, i);
        Toast.makeText(this, Live.NAMES[i] + ": gespeichert, prüfe …", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String err = null;
            try {
                de.mediathek.rekorder.core.Http.open("GET", now, 0, 1).disconnect();
            } catch (Exception x) {
                err = Sftp.explain(x);
            }
            final String error = err;
            runOnUiThread(() -> {
                if (!Ui.alive(this)) return;
                if (error == null) Toast.makeText(this, Live.NAMES[i] + ": Stream erreichbar ✓", Toast.LENGTH_LONG).show();
                else Ui.message(this, Live.NAMES[i] + ": Stream antwortet nicht", error + "\n\n" + now);
                liveList(i);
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
        runOnUiThread(() -> {
            if (!Ui.alive(this)) return;
            busy = false;
            bDir.setText("Wählen …");
            if (e != null) {
                Ui.message(this, "Ordner nicht lesbar", Sftp.explain(e));
                return;
            }
            List<String> items = new ArrayList<>();
            items.add("✓  Diesen Ordner verwenden");
            boolean up = !path.equals("/");
            if (up) items.add("↑  Übergeordneter Ordner");
            int head = items.size();
            for (String d : dirs) items.add("📁  " + d);
            Ui.menu(this, path, items.toArray(new String[0]), i -> {
                if (i == 0) {
                    dir.setText(path.equals("/") ? "/" : path + "/");
                    bTest.requestFocus();
                } else if (up && i == 1) open(parent(path));
                else open(path.equals("/") ? "/" + dirs.get(i - head) : path + "/" + dirs.get(i - head));
            });
        });
    }
}
