package de.mediathek.rekorder;

import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/** Menü „Hilfe“: alle Funktionen, Optionen und Tasten (links Themen, rechts Text). */
final class Help {
    private Help() {}

    private static final String AUTHOR = "kamm3330", BUILT = "23. Dezember 2026";

    private static final String[][] TOPICS = {
            {"Bedienung allgemein",
                    "Links die Leiste, rechts der gewählte Bereich. Beim Blättern in der Leiste (▲▼) wechselt der Bereich rechts mit.\n\n"
                            + "• ► oder OK: in den Bereich rechts springen\n"
                            + "• ◄ am linken Rand oder Zurück: wieder in die Leiste\n"
                            + "• Zurück in Untermenüs: eine Ebene höher\n"
                            + "• Kanal ▲▼: in Listen seitenweise blättern\n"
                            + "• Zweimal Zurück in der Leiste: App beenden\n\n"
                            + "Oben in der Leiste: Ein/Aus (App beenden), Zahnrad (Einstellungen), Lupe (Mediathek; OK oder ►: ins Suchfeld).\n"
                            + "Oben rechts: Statuszeile des Bereichs und die Uhr.\n\n"
                            + "Die App startet im zuletzt benutzten Bereich."},
            {"TV (Enigma2-Receiver)",
                    "Zeigt den Enigma2-Receiver (OpenWebif), einzurichten unter Einstellungen → „Enigma2-Receiver (TV)“.\n\n"
                            + "Kategorien:\n"
                            + "• Programmübersicht – EPG des Receivers je Bouquet und Sender. Eine Sendung wählen → Live ansehen, "
                            + "„● Aufnehmen (Timer am Receiver setzen)“ oder Timer löschen. ● markiert geplante Aufnahmen.\n"
                            + "• Sender – alle Sender als Kacheln mit Senderlogo und laufender Sendung; Bouquet-Knöpfe oben. "
                            + "OK: live ansehen; OK lang oder Menü: Programm des Senders / Aufnahme.\n"
                            + "• Aufnahmen – Aufnahmen auf der Festplatte des Receivers abspielen (mit Fortsetzen).\n"
                            + "• Timer – geplante Aufnahmen ansehen und löschen.\n\n"
                            + "Darunter: „Zuletzt gesehene Sender“ und „Zuletzt erstellte Aufnahmen“."},
            {"Live-TV",
                    "Internet-Livestreams der öffentlich-rechtlichen Sender (Das Erste, ZDF, … hr) als Kacheln. OK: ansehen.\n\n"
                            + "Die Adressen lassen sich unter Einstellungen → „Live-Sender“ prüfen und ändern."},
            {"Mediathek (Suche)",
                    "Durchsucht die Filmliste (MediathekView) aller Sender.\n\n"
                            + "• Oben das Suchfeld, daneben „Länge: ab“ (Mindestlänge)\n"
                            + "• Links die Treffer (2/3), rechts die Infos (1/3)\n"
                            + "• OK auf einen Treffer: Details – Abspielen, Aufnehmen (Qualität wählen), Merken\n"
                            + "• ► auf einem Treffer: Abspiel-Knopf ▶ direkt\n\n"
                            + "Suchsyntax: „!ARTE.DE >80 Film“ = nur ARTE, länger als 80 Minuten, Stichwort Film.\n"
                            + "Sender-Filter und Sortierung: Einstellungen → „Mediathek-Sender“ / „Sortierung“."},
            {"HBV",
                    "Die Mediatheken von ARD, ZDF, ARTE und 3sat als Menüs (Rubriken, Sendungen A–Z, Neu …), mit Vorschaubildern.\n\n"
                            + "Video wählen → Abspielen oder Speichern. Bilder laden lässt sich ausschalten: Einstellungen → „HBV: Bilder“."},
            {"EPG",
                    "Fernsehprogramm (tvtoday) aller Sender und Tage. Bei laufenden oder kommenden Sendungen: Live ansehen oder "
                            + "„● Aufnehmen“ – dann wird am Enigma2-Receiver ein Timer gesetzt (mit Vor- und Nachlauf)."},
            {"Verlauf und Favoriten",
                    "Verlauf: die letzten Suchbegriffe. OK wechselt in die Mediathek und sucht erneut, OK lang löscht den Eintrag.\n\n"
                            + "Favoriten: die Merkliste – gemerkte Filme aus der Mediathek und gespeicherte Podcast-Folgen "
                            + "(Adresse und Text). OK: Details/Abspielen. Die Merkliste liegt als Merkliste.txt im Aufnahme-Ordner "
                            + "und wird mit anderen Geräten abgeglichen."},
            {"Video1 und Video2",
                    "Video1: die eigenen Aufnahmen auf dem Netzlaufwerk (laufende Aufnahmen mit Fortschritt; Abspielen, Löschen). "
                            + "Die Zahl in Klammern = offene Aufnahmen.\n\n"
                            + "Video2: zweites Netzlaufwerk (z. B. Filmsammlung) – nur Abspielen und Löschen, auch in Unterordnern. "
                            + "Einrichten: Einstellungen → „Netzlaufwerk 2“."},
            {"Playlist",
                    "Playlisten aus einem Ordner auf einem Server (SFTP/SSHFS), einzurichten unter Einstellungen → „Playlist-Ordner“.\n\n"
                            + "Links die Playlisten und Unterordner (1/3), rechts der Inhalt (2/3). OK oder ►: in die Playlist; OK auf einen Titel "
                            + "spielt ab dort alles nacheinander. „Alle Titel im Ordner“: Musik und Videos ohne eigene Playlist.\n\n"
                            + "Formate: m3u, m3u8, pls, xspf, asx (wax, wvx), wpl. Titel: Musik (mp3, m4a, aac, flac, ogg, opus, wav …), "
                            + "Videos (mp4, mkv, ts, avi …) und Internet-Adressen (http/https, Radio, HLS). Nicht: wma, rtsp, rtmp.\n\n"
                            + "Im Player: Kanal ▲ nächster, Kanal ▼ voriger Titel. ▼ Menü: Titel wählen, zufällige Reihenfolge, Wiederholen. "
                            + "Nicht abspielbare Titel werden übersprungen. Bei Musik läuft die Diashow. Playlisten spielt immer der eigene Player."},
            {"Radio",
                    "Radiosender als Kacheln mit Logo. Die Liste ist die Datei Radio.txt im Aufnahme-Ordner:\n\n"
                            + "    Name=URL\n    Name=URL | Logo-URL\n\n"
                            + "Ohne Logo-Angabe sucht die App das Logo bei radio-browser.info. „↻ Neu laden“ liest die Datei neu.\n"
                            + "Beim Hören zeigt der Fernseher wahlweise eine Diashow aus dem Bilder-Ordner oder das Radio-Logo: Knopf „Anzeige“ unten rechts "
                            + "oder während der Wiedergabe ▼ Menü → „Anzeige“. Die Wahl wird gemerkt."},
            {"Podcast",
                    "Podcasts aus der Datei Podcasts.opml im Aufnahme-Ordner (Standard-OPML, z. B. aus einer Podcast-App exportiert).\n\n"
                            + "Podcast wählen → Folgen (Liste 1/3, Beschreibung 2/3). OK auf eine Folge:\n"
                            + "• Anhören – läuft im Hintergrund, mit Fortsetzen (siehe „Im Hintergrund hören“)\n• Im Player öffnen – mit Spulen\n• Speichern auf das Netzlaufwerk\n• ☆ In Favoriten speichern\n\n"
                            + "Im Player kann dazu eine Diashow aus dem Bilder-Ordner laufen."},
            {"DLF",
                    "Deutschlandfunk, Deutschlandfunk Kultur und Deutschlandfunk Nova .\n\n"
                            + "• Magazin – Beiträge der Startseiten zum Lesen und Hören\n"
                            + "• Radio – die drei Livestreams mit laufender Sendung; Programmpläne mit den Audios der letzten 14 Tage "
                            + "(Programmplan nur Deutschlandfunk und Kultur)\n"
                            + "• Podcasts – alle Podcasts, alphabetisch\n"
                            + "• Themen – Politik, Wirtschaft, Wissen … und aktuelle Schwerpunkte\n"
                            + "• Nachrichten – aktuelle Meldungen\n"
                            + "• Suche – in den Audios aller Programme; die letzten Suchbegriffe werden gemerkt\n"
                            + "• Mein DLF – gemerkte Podcasts und Folgen\n\n"
                            + "OK auf ein Audio ♪: Anhören (im Hintergrund, mit Fortsetzen), Im Player öffnen, Speichern, ☆ In Favoriten speichern.\n"
                            + "OK lang auf ein Audio: direkt in die Favoriten (★) bzw. heraus. Gemerkte Folgen stehen auch unter „Favoriten“.\n"
                            + "Ganzen Podcast merken: im Podcast die oberste Zeile „☆ Podcast in Mein DLF merken“.\n\n"
                            + "►: in den Text, ▲▼ scrollen, ◄ zurück. A− / A+: Schriftgröße (gilt auch für RSS)."},
            {"Im Hintergrund hören",
                    "DLF und Podcasts laufen im Hintergrund weiter, während die App normal bedient wird. Oben neben der Uhr stehen dann "
                            + "der Titel und ein Viereck ■.\n\n"
                            + "■ stoppt die Wiedergabe. So kommt man hin:\n"
                            + "• aus der Leiste links: ◄\n• im Bereich rechts: ganz oben noch einmal ▲\n\n"
                            + "Die Stelle wird gemerkt; „Anhören“ macht dort weiter. Auch eine andere Wiedergabe (Film, Live-TV, Radio …), der Off-Timer, "
                            + "das Beenden der App und das Ausschalten des Fernsehers stoppen den Ton. Solange er läuft, geht der Bildschirm nicht von selbst aus."},
            {"Note",
                    "Ein großes Textfeld für Notizen. OK öffnet die Tastatur, Zurück schließt sie.\n\n"
                            + "Der Text wird beim Schreiben automatisch auf dem Fernseher gespeichert."},
            {"RSS-Feed",
                    "Nachrichten aus der Datei RSS.txt im Aufnahme-Ordner (Zeilen FeedName=URL).\n\n"
                            + "• Oben links „Feed ▾“: anderen Feed wählen (wird gemerkt) oder RSS.txt neu laden\n"
                            + "• Links die Artikel (1/3), rechts Bild, Text und Links (2/3)\n"
                            + "• ►: in den Text, ▲▼ scrollen, Kanal ▲▼ seitenweise, ◄ zurück\n"
                            + "• A− / A+: Schriftgröße des Textes (auch Einstellungen → „RSS-Schrift“)\n"
                            + "• OK auf einen Artikel: Artikel oder einen seiner Links als Webseite öffnen\n\n"
                            + "Webseite: ▲▼ scrollen, Kanal ▲▼ seitenweise, ◄ ► Links der Seite anspringen, OK öffnen, "
                            + "Menü: Schriftgröße, Zurück: vorige Seite bzw. schließen."},
            {"Instapaper",
                    "Die eigenen gespeicherten Artikel von instapaper.com: Startseite, Favoriten, Archiv, Ordner und Schlagwörter.\n\n"
                            + "Artikel mit OK öffnen: links Artikel und Aktionen (1/3), rechts der Text (2/3). ►: in den Text, ▲▼ scrollen, ◄ zurück.\n"
                            + "Aktionen: als Webseite öffnen, Instapaper-Favorit, ins Archiv verschieben.\n\n"
                            + "Einmalig nötig: ein persönlicher Zugangsschlüssel. Er wird auf instapaper.com/developers/applications erzeugt "
                            + "(Anwendung anlegen → „Generate access token“) und hier unter „Zugang einrichten …“ eingegeben. "
                            + "Er liegt verschlüsselt nur auf diesem Fernseher."},
            {"Text im Vollbild",
                    "Überall, wo rechts ein Text steht, öffnet der Knopf mit dem Vollbild-Symbol den Text groß: weiß auf schwarz, Bilder normal.\n\n"
                            + "• Listen: ► in den Text, dann OK – oder im Text ganz oben noch einmal ▲ zum Knopf\n"
                            + "• Mediathek und Favoriten: zweimal ► zum Knopf rechts oben, dann OK\n\n"
                            + "Im Vollbild: ▲▼ scrollen, Kanal ▲▼ seitenweise, ◄ ► Schrift kleiner/größer, OK oder Zurück schließt."},
            {"Bilder und Diashow",
                    "Zeigt Ordner und Bilder des Bilder-Ordners (Einstellungen → „Bilder-Ordner (Diashow)“, per SFTP) als Kacheln.\n\n"
                            + "• OK auf Ordner: öffnen, Zurück: übergeordneter Ordner\n"
                            + "• OK auf ein Bild: Diashow dieses Ordners ab dem Bild\n"
                            + "• „▶ Diashow“: alle Bilder samt Unterordnern, gemischt\n\n"
                            + "In der Diashow: OK Pause/Weiter, ◄ ► Bild zurück/vor, ▲ Bildinfo, ▼ Bildwechsel-Zeit, Zurück: Ende.\n\n"
                            + "Diashow bei Radio/Podcast: Einstellungen → „Diashow bei Radio/Podcast“ (aus oder 5–60 s).\n"
                            + "Bilder werden nur in den Arbeitsspeicher geladen – auf dem Fernseher wird nichts gespeichert."},
            {"Off-Timer",
                    "Schaltet nach einer Zeit alles aus.\n\n"
                            + "• Laufzeit: 30 Min, 1, 2, 3 oder 4 Std ab jetzt (einmal)\n"
                            + "• Uhrzeit: aus um … Uhr (jeden Tag, bis der Off-Timer ausgeschaltet wird)\n"
                            + "• Ende: wenn die Wiedergabe fertig ist (Film, Folge, Aufnahme zu Ende gespielt; einmal)\n"
                            + "• Off-Timer AN/AUS\n"
                            + "• Danach: nur Wiedergabe stoppen und App beenden – oder zusätzlich Bildschirm aus (Fernseher in Bereitschaft)\n\n"
                            + "Eine Minute vorher erscheint ein Hinweis. Laufende Aufnahmen auf das Netzlaufwerk gehen weiter. "
                            + "Die Restzeit steht links in der Leiste."},
            {"Player (Tasten)",
                    "• OK: Pause/Weiter\n• ◄ ►: spulen (halten = schneller)\n• 0–9: Sprung zu 0–90 %\n"
                            + "• ▲: Info\n• ▼: Menü – Tonspur, Untertitel, Bildformat, Von vorn, Mit VLC öffnen\n• Zurück: Ende\n\n"
                            + "Die Stelle wird gemerkt und beim nächsten Mal fortgesetzt. Ton, den der Fernseher nicht kann (MP2, AC-3), "
                            + "wird in Software dekodiert. Videoplayer intern oder VLC: Einstellungen → „Videoplayer“."},
            {"Aufnehmen (Netzlaufwerk)",
                    "Filme aus Mediathek und HBV werden per SFTP direkt auf das Netzlaufwerk gespeichert (oder lokal, "
                            + "Einstellungen → „Aufnahmen speichern“). Aufnahmen laufen im Hintergrund weiter, auch nach einem Neustart, "
                            + "und werden bei Abbruch fortgesetzt. Fortschritt unter Video1."},
            {"Einstellungen",
                    "Zahnrad oben links.\n\n"
                            + "• Netzlaufwerk: Server, Port, Benutzer, Passwort, Zielordner, TEST, Speichern\n"
                            + "• Live-Sender: Adressen der Livestreams\n"
                            + "• Aufnahmen speichern: NETZ / LOKAL\n• Hörfassungen: an/aus (Audiodeskription ausblenden)\n"
                            + "• Videoplayer: INTERN / VLC\n• Netzlaufwerk 2 (Video2)\n"
                            + "• Sortierung der Treffer\n• HBV/EPG: URLs prüfen\n• Enigma2-Receiver (TV)\n"
                            + "• Mediathek-Sender: alle oder ein Sender\n"
                            + "• Farbschema: KODI Estuary (Standard, Midnight, Charcoal, Concrete, Teal, Green, Chartreuse, Gold, "
                            + "Orange, Brown, Maroon, Pink, Rose, Violet) oder Klassisch\n"
                            + "• Schrift − / Schriftgröße / Schrift +: Größe der ganzen App (OK auf die Mitte = 90 %)\n"
                            + "• HBV: Bilder laden / nicht laden\n• RSS-Schrift\n"
                            + "• Bilder-Ordner (Diashow)\n• Diashow bei Radio/Podcast\n• Playlist-Ordner\n"
                            + "• E-Mail-Konto und PIN\n• YouTube-API-Schlüssel"},
            {"Tagesschau",
                    "Meldungen, Videos und Sendungen von tagesschau.de. Kachel wählen, dann links die Liste (1/3), rechts Bild, Text und Video (2/3).\n\n"
                            + "• OK: Video rechts abspielen; noch einmal OK: Vollbild; Zurück: Ende\n"
                            + "• OK auf eine Meldung ohne Video: Text im Vollbild\n"
                            + "• OK lang: alle Videos und Audios der Meldung, Speichern, Favoriten, Text im Vollbild\n"
                            + "• Im Vollbild: OK Pause, ◄ ► 10 Sekunden, Zurück kleines Bild\n\n"
                            + "Regional: Meldungen nach Bundesland. Suche: die letzten Begriffe werden gemerkt."},
            {"Kalender",
                    "Woche, Monat und Jahr mit Feiertagen und Kalenderwochen.\n\n"
                            + "• Steuerkreuz: Tag wählen (rechts stehen die Termine)\n• OK: Jahr › Monat › Woche › Tag im Vollbild\n"
                            + "• ▲ oben hinaus: Knöpfe – ‹ › blättern, Heute, Woche/Monat/Jahr\n"
                            + "• „Kalender ▾“: Kalender ein-/ausblenden, Bundesland für die Feiertage, neu laden\n\n"
                            + "Weitere Kalender (z. B. Mülltonnen): Datei Kalender.txt im Aufnahme-Ordner, Zeilen\n\n"
                            + "    Mülltonnen=muell.ics | orange\n    Familie=https://…/kalender.ics | grün\n\n"
                            + "Die .ics-Datei gibt es oft bei der Stadt oder dem Entsorger; in den Aufnahme-Ordner kopieren oder die Adresse eintragen."},
            {"YouTube",
                    "Meine Abos, beliebte Videos nach Rubriken, Suche, gemerkte Kanäle und Videos.\n\n"
                            + "Meine Abos: den eigenen Kanal (@name) eintragen. YouTube gibt Abos nur heraus, wenn sie öffentlich sind "
                            + "(youtube.com/account_privacy). Sonst die Datei Abos.csv aus dem Google-Export (takeout.google.com) in den Aufnahme-Ordner kopieren.\n\n"
                            + "• OK: Video rechts abspielen; noch einmal OK: Vollbild; Zurück: Ende\n"
                            + "• OK lang: Video merken, Kanal öffnen, in der YouTube-App öffnen\n"
                            + "• Kanal merken: im Kanal oben „☆ Kanal merken“\n\n"
                            + "Nötig ist ein eigener API-Schlüssel (console.cloud.google.com, „YouTube Data API v3“): Einstellungen → „YouTube-API-Schlüssel“. "
                            + "Er hat ein Tageskontingent; Suchen verbraucht viel davon, die Rubriken kaum etwas."},
            {"E-Mail",
                    "Die neuesten 50 E-Mails des Posteingangs, nur zum Lesen: nichts wird verändert, gelöscht oder als gelesen markiert. "
                            + "Anhänge werden nur aufgezählt, Bilder aus dem Internet nicht geladen. ● = ungelesen.\n\n"
                            + "Einrichten: Einstellungen → „E-Mail-Konto einrichten“ (IMAP). Danach wird eine vierstellige PIN (Ziffern 1–9) festgelegt.\n\n"
                            + "Die PIN wird bei jedem Öffnen abgefragt; beim Verlassen des Bereichs oder der App ist sofort wieder gesperrt. "
                            + "Nach 5 falschen Eingaben gibt es eine Wartezeit. PIN ändern: Einstellungen → „E-Mail: PIN ändern“. "
                            + "PIN vergessen: Konto und PIN werden entfernt, danach neu einrichten."},
            {"WEB",
                    "Links aus der Datei web.txt im Aufnahme-Ordner als Kacheln mit dem Symbol der Webseite:\n\n"
                            + "    Tagesschau=https://www.tagesschau.de/\n    Name=Adresse | Symbol-Adresse\n\n"
                            + "OK öffnet die Seite im Browser des Geräts (z. B. ReelBrowser). Sind mehrere installiert: Knopf „Browser“ unten rechts."},
            {"Chart",
                    "Kurse von Indizes, Rohstoffen, Euro und Bitcoin. Zeiträume: 1T, 1W, 1M, 3M, 6M, 1J, 2J.\n\n"
                            + "▲▼ Wert wählen, ► in den Chart (◄ ► Cursor, ▲ Zeitraum), OK: Vollbild.\n"
                            + "Bei 1T zählt die Veränderung zum Schlusskurs des Vortags (gestrichelte Linie)."},
            {"Apps",
                    "Alle Android-Apps dieses Geräts, alphabetisch sortiert. OK startet die gewählte App.\n\n"
                            + "Neu installierte oder gelöschte Apps erscheinen beim nächsten Öffnen automatisch."},
            {"Spiele",
                    "Solitär, Dame, Mühle, Scrabble, Sudoku, Reversi, Yacht und 2048. Alle Spiele laufen ohne Internet.\n\n"
                            + "Zurück öffnet im Spiel das Menü: Spiel verlassen, Zug zurücknehmen (außer bei Scrabble und Yacht), Neues Spiel, Schwierigkeit "
                            + "(Dame, Mühle, Reversi, Scrabble, Sudoku) und die Spielregeln mit den Tasten.\n\n"
                            + "Der Spielstand wird nach jedem Zug gespeichert; beim nächsten Öffnen geht es dort weiter.\n\n"
                            + "Wortliste für Scrabble: github.com/enz/german-wordlist (gemeinfrei, CC0)."},
            {"Dateien im Aufnahme-Ordner",
                    "Diese Textdateien liegen im Aufnahme-Ordner des Netzlaufwerks und lassen sich am PC bearbeiten. "
                            + "Fehlen sie, legt die App Beispiele an:\n\n"
                            + "• Radio.txt – Name=URL (| Logo-URL)\n"
                            + "• RSS.txt – FeedName=URL\n"
                            + "• Podcasts.opml – Podcast-Liste (OPML)\n"
                            + "• Merkliste.txt – Favoriten\n"
                            + "• web.txt – Name=URL (| Symbol-URL)\n"
                            + "• Kalender.txt – Name=URL oder Datei.ics (| Farbe)\n\n"
                            + "Zeilen mit # sind Kommentare."},
    };

    static Node root(android.content.Context c) {
        String v = "";
        try { v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        final String version = v;
        return Node.folder("Hilfe", "", () -> {
            List<Node> r = new ArrayList<>();
            for (String[] t : TOPICS) r.add(Node.note(t[0], t[1]));
            r.add(Node.note("Über", "Mediathek-Rekorder " + version + "\n\nFür Google TV / Android TV.\n\n"
                    + "Autor: " + AUTHOR + "\n"
                    + "Erstellt am: 22. November 2026\n"
                    + "Diese Version: " + BUILT + "\n\n"
                    + "Programmiersprache: Java (Android SDK, ohne Gradle gebaut)\n"
                    + "Bausteine: ExoPlayer/Media3, FFmpeg-Tondecoder, JSch (SFTP), Jakarta Mail (IMAP)\n\n"
                    + "Programmiert von Claude (KI von Anthropic) mit Claude Code, nach Ideen, Vorgaben und Tests von " + AUTHOR + "."));
            return r;
        });
    }
}
