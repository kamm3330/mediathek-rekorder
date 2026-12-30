package de.mediathek.rekorder;

import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/** Menü „Hilfe“: alle Funktionen, Optionen und Tasten (links Themen, rechts Text). */
final class Help {
    private Help() {}

    private static final String AUTHOR = "kamm3330", BUILT = "27. Dezember 2026";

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
            {"Menü links anordnen",
                    "Einstellungen (Zahnrad) → „Menü links“ zeigt alle Menüpunkte der linken Leiste:\n\n"
                            + "• OK: Haken setzen (sichtbar) oder entfernen (ausgeblendet)\n"
                            + "• OK lang: Menüpunkt aufnehmen, mit ▲▼ verschieben, mit OK ablegen\n"
                            + "• Kanal ▲▼: 8 Zeilen auf einmal\n"
                            + "• ► zu den Knöpfen „Alle einblenden“ und „Übliche Reihenfolge“\n\n"
                            + "Änderungen gelten sofort. Zahnrad und Lupe bleiben immer sichtbar, mindestens ein Menüpunkt auch. Ausgeblendete Bereiche behalten ihre Einstellungen."},
            {"Bildschirmschoner",
                    "Startet, wenn in der App einige Minuten keine Taste gedrückt wurde (Vorgabe: 5 Minuten, „Bunte Vierecke“). Einstellungen → „Schoner“:\n\n"
                            + "• Bildschirmschoner: Bunte Vierecke, Matrix, Sternenflug, Röhren, Linien, Labyrinth, Spirograph, Feuerwerk, Plasma, Uhr, Diashow (Bilder-Ordner), Schwarz oder Zufall\n"
                            + "• Nach XScreenSaver: Abstractile, BinaryRing, BoxFit, CloudLife, Coral, CubicGrid, Deco, EtruscanVenus, Euler2D, FadePlot, Flame, FluidBalls, Flurry, Galaxy, GLMatrix, Halftone, Halo, HexaDrop, Interaggregate, Moire, Squiral, StarWars (mit Schlagzeilen der Tagesschau), Substrate, Thornbird\n"
                            + "• Starten: aus oder nach 1 bis 60 Minuten\n"
                            + "• Bunte Vierecke: Farben und Muster, darunter die Sets 1–3 aus der App „Bunte Vierecke“\n"
                            + "• Vorschau\n\n"
                            + "Eine beliebige Taste beendet ihn, ohne darunter etwas auszulösen; die Lautstärke-Tasten wirken normal weiter. Radio und andere Töne laufen weiter.\n\n"
                            + "Er startet nicht, solange ein Video oder eine Diashow läuft oder ein Fenster bzw. die Tastatur offen ist. Bei angehaltenem Film startet er. "
                            + "Außerhalb dieser App gilt weiter der Bildschirmschoner von Google TV."},
            {"HAOS (Home Assistant)",
                    "Schaltet Geräte aus Home Assistant ein und aus: Licht, Schalter, Rollläden, Heizung, Szenen, Skripte …\n\n"
                            + "• OK: ein/aus (Szenen, Skripte, Tasten: auslösen)\n"
                            + "• OK lang: Favorit (steht dann vorn), Helligkeit, Rollladen auf/zu/Stopp\n"
                            + "• Oben: nach Raum, Favoriten oder Geräteart filtern\n"
                            + "• Der Zustand wird alle 5 Sekunden neu gelesen\n\n"
                            + "Einrichten: In Home Assistant im Profil unter „Sicherheit“ ein langlebiges Zugangstoken erstellen und in die Datei HAOS.txt im Ordner config schreiben:\n\n"
                            + "    Adresse=http://homeassistant.local:8123\n    Token=eyJ…\n\n"
                            + "Dann HAOS → „Token aus der Datei HAOS.txt laden“. Danach steht der Token verschlüsselt auf dem Gerät und die Datei kann gelöscht werden. "
                            + "Ändern: Einstellungen → „Home Assistant (HAOS)“.\n\n"
                            + "Die App spricht direkt mit der REST-Schnittstelle von Home Assistant, ein eigener Proxy ist nicht nötig; die Adresse eines Proxys geht aber auch (…/pfad/api). "
                            + "Räume erscheinen nur mit dem Token eines Administrators. Schlösser und Alarmanlagen zeigt die App absichtlich nicht."},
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
            {"KINO",
                    "Kinostarts in Deutschland, die neuesten oben. Links die Liste (1/3), rechts Bild, Beschreibung, FSK, Besetzung und Trailer (2/3).\n\n"
                            + "• OK: Trailer rechts abspielen; noch einmal OK: Vollbild; Zurück: Ende\n• OK lang: alle Trailer, Untertitel an/aus, in der YouTube-App öffnen\n"
                            + "• „Demnächst im Kino …“ (oben) und „Ältere Kinostarts …“ (unten)\n\n"
                            + "Deutsche Trailer stehen zuerst; gibt es keinen, kommt der englische.\n\n"
                            + "Nötig ist ein eigener, kostenloser API-Schlüssel (themoviedb.org/settings/api): direkt unter KINO oder in den Einstellungen → „TMDb-Schlüssel (KINO)“.\n\n"
                            + de.mediathek.rekorder.mdk.Tmdb.NOTICE},
            {"EPG",
                    "Fernsehprogramm (tvtoday) aller Sender und Tage. Bei laufenden oder kommenden Sendungen: Live ansehen oder "
                            + "„● Aufnehmen“ – dann wird am Enigma2-Receiver ein Timer gesetzt (mit Vor- und Nachlauf)."},
            {"Verlauf und Favoriten",
                    "Verlauf: die letzten Suchbegriffe. OK wechselt in die Mediathek und sucht erneut, OK lang löscht den Eintrag.\n\n"
                            + "Favoriten: die Merkliste – gemerkte Filme aus der Mediathek und gespeicherte Podcast-Folgen "
                            + "(Adresse und Text). OK: Details/Abspielen. Die Merkliste liegt als Merkliste.txt im Ordner config "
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
                    "Radiosender als Kacheln mit Logo. Die Liste ist die Datei Radio.txt im Ordner config:\n\n"
                            + "    Name=URL\n    Name=URL | Logo-URL\n\n"
                            + "Ohne Logo-Angabe sucht die App das Logo bei radio-browser.info. „↻ Neu laden“ liest die Datei neu.\n"
                            + "Beim Hören zeigt der Fernseher wahlweise eine Diashow aus dem Bilder-Ordner oder das Radio-Logo: Knopf „Anzeige“ unten rechts "
                            + "oder während der Wiedergabe ▼ Menü → „Anzeige“. Die Wahl wird gemerkt."},
            {"Podcast",
                    "Podcasts aus der Datei Podcasts.opml im Ordner config (Standard-OPML, z. B. aus einer Podcast-App exportiert).\n\n"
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
                    "Links die Notizen, rechts ein weißes Blatt wie in einer Textverarbeitung. OK auf eine Notiz: schreiben. Zurück: Tastatur schließen, dann zurück zur Liste.\n\n"
                            + "Leiste oben (▲ aus Blatt oder Liste): Neue Notiz, Rückgängig, Wiederholen, Fett, Kursiv, Unterstrichen, Durchgestrichen, Schriftgröße, Schriftfarbe, "
                            + "Ausrichtung, Aufzählung, Nummerierung, Markieren, Drucken, Einfügen, Löschen. Der Name des gewählten Symbols steht oben neben der Uhr.\n\n"
                            + "Vorhandenen Text formatieren: Cursor an die Stelle setzen, „Text markieren“ (Wort, Zeile, bis zum Ende, alles), dann das Symbol wählen. "
                            + "Ohne Markierung gilt die Formatierung für das, was danach geschrieben wird.\n\n"
                            + "Das Blatt ist DIN A4: Rand, Schrift und Seitenumbrüche (gestrichelte Linie) entsprechen dem Druck.\n\n"
                            + "Einfügen: in einem anderen Bereich „Drucken“ → „In die Zwischenablage drucken“ wählen, dann hier das Symbol „Einfügen“. Der Druck kommt als Text oder als Bild der "
                            + "DIN-A4-Seiten in die Notiz (höchstens 20 Seiten). Bei PDF-Dokumenten geht es nur als Bild. Auch kopierter Text aus anderen Apps lässt sich einfügen.\n\n"
                            + "Der Name einer Notiz ist ihre erste Zeile. Gespeichert wird automatisch auf diesem Gerät; „Alles speichern“ in den Einstellungen sichert die Notizen mit."},
            {"RSS-Feed",
                    "Nachrichten aus der Datei RSS.txt im Ordner config (Zeilen FeedName=URL).\n\n"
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
                            + "Orange, Brown, Maroon, Pink, Rose, Violet), Klassisch oder Eigenes: sechs Farben selbst wählen (Farbfelder, Regler, Hex-Wert)\n"
                            + "• Schrift − / Schriftgröße / Schrift +: Größe der ganzen App (OK auf die Mitte = 90 %)\n"
                            + "• HBV: Bilder laden / nicht laden\n• RSS-Schrift\n"
                            + "• Bilder-Ordner (Diashow)\n• Diashow bei Radio/Podcast\n• Playlist-Ordner\n"
                            + "• E-Mail-Konto und PIN\n• YouTube-API-Schlüssel\n• TMDb-Schlüssel (KINO)\n• Standort (SKY, CAR, MAPS)\n• Drucker\n"
                            + "• Alles speichern / Alles laden"},
            {"Alles speichern und laden",
                    "Einstellungen → „Alles speichern (Datei)“ schreibt die Datei Einstellungen_<Gerät>_<Datum>.json in den Ordner config. Dafür wird ein Passwort (mindestens 8 Zeichen) festgelegt; "
                            + "der ganze Inhalt ist damit verschlüsselt. Ohne dieses Passwort ist die Datei verloren.\n\n"
                            + "Enthalten sind: alle Einstellungen, Zugangsdaten und Passwörter, API-Schlüssel (YouTube, TMDb, Thunderforest, Instapaper), E-Mail-Konto und PIN, "
                            + "eigene Farben, eigene Charts, Notizen mit Bildern, Spielstände, Suchverlauf, Favoriten, Abspielstellen und alle Dateien aus dem Ordner config "
                            + "(Radio.txt, RSS.txt, Podcasts.opml, web.txt, Kalender.txt, .ics …). Es bleibt nichts außerhalb dieser einen Datei; nur Aufnahmen, Bilder und PDFs vom Netzlaufwerk gehören nicht dazu.\n\n"
                            + "Laden: auf einem neuen Gerät zuerst das Netzlaufwerk eintragen und speichern, dann „Alles laden (Datei)“, Datei wählen und das Passwort eingeben. "
                            + "Danach startet die App neu. Dateien aus älteren Versionen lassen sich weiter laden.\n\n"
                            + "Die Listen kommen beim Laden zurück in den Ordner config. Steht dort schon eine andere Fassung, bleibt sie als „Name.alt“ erhalten."},
            {"PDF und Drucken",
                    "Dokumente aus zwei Ordnern auf dem Server (Einstellungen → „PDF-Ordner“): PDF, Word, Excel, PowerPoint, OpenOffice und Text.\n\n"
                            + "„Drucken“ (links neben −) druckt das geöffnete Dokument auf einem Drucker im Netz (IPP, AirPrint, CUPS). Beim ersten Mal wird der Drucker gesucht "
                            + "und gemerkt; ändern unter „Anderer Drucker …“ oder in den Einstellungen.\n\n"
                            + "Einstellbar: alle Seiten, nur die angezeigte oder von–bis, Exemplare, doppelseitig, schwarzweiß (je nach Drucker). "
                            + "Word, Excel usw. werden als einfacher Text gedruckt. Der Drucker muss PDF direkt annehmen.\n\n"
                            + "In die Zwischenablage drucken: statt auf Papier; in Note mit „Einfügen“ als Text oder Bild (DIN A4) einsetzen. Das geht auch ohne Drucker.\n\n"
                            + "Screenshot: im Dialog „Drucken“ den Eintrag „Screenshot drucken“ wählen. Der Dialog schließt, nach 2 Sekunden wird der Bildschirm aufgenommen und gedruckt.\n\n"
                            + "Einen Knopf „Drucken“ gibt es auch in Wiki, DICT, MATH, MAPS, Instapaper und Kalender. Gedruckt wird der angezeigte Text mit Bild, "
                            + "in MATH Zeichnung, Werte und Erklärung, in MAPS die Karte (mit Route auch die Wegbeschreibung), im Kalender die Ansicht und die Termine."},
            {"SKY (Sternenhimmel)",
                    "Der Sternenhimmel über dem eigenen Standort, live: Sterne, Sternbilder, Milchstraße, Sonne, Mond (mit Phase) und Planeten.\n\n"
                            + "• ◄ ► drehen, ▲▼ höher/tiefer, Kanal ▲▼ Zoom\n• OK: Angaben zum Objekt in der Bildmitte (kleines Kreuz)\n"
                            + "• Zurück: Auswahl aufheben, dann zu den Knöpfen, dann zur Leiste\n\n"
                            + "Knöpfe: Standort (Ortssuche oder Koordinaten), − 1 Std / Jetzt / + 1 Std, Ganzer Himmel / Horizont, Sternbilder an/aus, Suchen, Vollbild.\n\n"
                            + "Ganzer Himmel: Norden ist oben, Osten links – wie beim Blick nach oben. Am Tag ist der Himmel nur abgedunkelt blau, die Sterne bleiben sichtbar.\n\n"
                            + "Die Karte rechnet die App selbst (Bahnelemente vom JPL), auch ohne Internet. Bei Sonne, Mond und Planeten kommen genaue Werte von JPL Horizons (NASA) dazu; "
                            + "übertragen wird dafür nur der auf 0,1° gerundete Standort. Ortssuche: open-meteo.com. "
                            + "Sterndaten: d3-celestial, (c) 2015 Olaf Frohn, BSD-Lizenz."},
            {"EARTH (Sonnensystem in 3D)",
                    "Sonne, Planeten, Zwergplaneten, die wichtigsten Monde, Ringe, Asteroiden- und Kuipergürtel in 3D.\n\n"
                            + "• ◄ ► ▲▼ Kamera drehen, Kanal ▲▼ Zoom\n• OK: nächster Körper; Auswahl auch über den ersten Knopf\n• Zurück: ganzes System, dann Knöpfe, dann Leiste\n\n"
                            + "Knöpfe: Auswahl, Pause, Tempo (live bis 1 Jahr je Sekunde, auch rückwärts), Abstände gestaucht/echt, Namen, Vollbild.\n\n"
                            + "Die Planeten stehen dort, wo sie zur angezeigten Zeit wirklich sind (Bahnelemente vom JPL, 1800 bis 2100). Größen sind immer stark vergrößert. "
                            + "Die Monde laufen vereinfacht auf Kreisbahnen mit echter Umlaufzeit; nur der Erdmond steht ungefähr richtig.\n\n"
                            + "Oberflächen: Solar System Scope (solarsystemscope.com/textures), Lizenz CC BY 4.0, verkleinert; nach Daten der NASA."},
            {"MATH (Mathematik)",
                    "Algebra, Geometrie, Funktionen, Mechanik und Elektrizität zum Ausprobieren: links das Thema, rechts Zeichnung, Werte, Rechenweg und Erklärung.\n\n"
                            + "• OK oder ► auf einem Thema: zu den Werten\n• ▲▼ Wert wählen, ◄ ► verstellen (halten: schneller), OK: Zahl eingeben\n• Kanal ▲▼: Text blättern, Zurück: Themen\n\n"
                            + "„Eigene Funktion f(x)“ zeichnet einen selbst eingegebenen Term mit Nullstellen und Wertetabelle.\n\n"
                            + "„Formeln (PDF)“ öffnet die Formelsammlung Mathematik bzw. Physik von Klemens Fersch (fersch.de) auf der passenden Seite. Sie wird von dort geladen "
                            + "(nur für den privaten Gebrauch). Erklärungen und Rechnungen in der App sind eigene; die Gliederung folgt der Formelsammlung."},
            {"DICT (Wörterbuch)",
                    "Wörter nachschlagen bei Wiktionary: Bedeutung, Aussprache, Herkunft, Beispiele, Übersetzungen.\n\n"
                            + "Oben das Wort eingeben; mit dem Knopf daneben zwischen deutschem Wörterbuch, englischem oder beiden wählen. "
                            + "OK auf einem Eintrag: Vollbild.\n\nInhalte: Wiktionary, Lizenz CC BY-SA 4.0."},
            {"CAR (Autobahn)",
                    "Sperrungen, Warnungen und Baustellen auf den Autobahnen, nach Entfernung vom Standort sortiert, mit Karte.\n\n"
                            + "• Liste: ▲▼ zeigt die Stelle auf der Karte, OK Einzelheiten, ► zur Karte\n• Karte: ◄ ► ▲▼ verschieben, Kanal ▲▼ Zoom, OK nächste Meldung zur Bildmitte\n\n"
                            + "Knöpfe: Standort, Gebiet (Umkreis 25–200 km, ganz Deutschland, eine Autobahn), Auswahl, neu laden (⟳).\n\n"
                            + "Rot: Sperrung, violett: Warnung, orange: Baustelle, blasser: erst geplant. Entfernungen sind Luftlinie.\n\n"
                            + "Quelle: Autobahn GmbH des Bundes (verkehr.autobahn.de), ohne Gewähr. Staus meldet diese Schnittstelle nicht vollständig."},
            {"MAPS (Karte)",
                    "Karte mit vier Kartenarten: CyclOSM (Vorgabe), Standard, Radfahrerkarte, Verkehrskarte.\n\n• ◄ ► ▲▼ verschieben, Kanal ▲▼ Zoom\n• OK: Adresse in der Bildmitte\n• „Suchen“: Ort oder Adresse\n• erster Knopf: Standort anzeigen, ändern oder die Bildmitte übernehmen\n\n"
                            + "„Route“: Start und Ziel (Adresse, Standort, Kartenmitte oder gefundener Ort), Auto, Fahrrad oder zu Fuß; danach dort auch die Wegbeschreibung. "
                            + "Die Fahrzeit rechnet ohne Verkehrslage. Start und Ziel werden dafür an routing.openstreetmap.de (FOSSGIS e. V.) übertragen.\n\n"
                            + "Antwortet CyclOSM oder die Verkehrskarte nicht, füllt die Standardkarte die Lücken.\n\n"
                            + "Radfahrerkarte und Verkehrskarte wie auf openstreetmap.org (Thunderforest) brauchen einen eigenen kostenlosen Schlüssel, einzugeben über den Knopf der Kartenart. "
                            + "Ohne ihn: Standardkarte mit Radrouten von waymarkedtrails.org bzw. ÖPNV-Karte von memomaps.de.\n\n"
                            + "Der Standort gilt gemeinsam für Wetter, SKY, CAR und MAPS.\n\n© OpenStreetMap-Mitwirkende (openstreetmap.org/copyright, ODbL). Suche: Nominatim. Es werden nur die sichtbaren Kartenteile geladen und 7 Tage zwischengespeichert."},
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
                            + "Weitere Kalender (z. B. Mülltonnen): Datei Kalender.txt im Ordner config, Zeilen\n\n"
                            + "    Mülltonnen=muell.ics | orange\n    Familie=https://…/kalender.ics | grün\n\n"
                            + "Die .ics-Datei gibt es oft bei der Stadt oder dem Entsorger; in den Ordner config kopieren oder die Adresse eintragen."},
            {"YouTube",
                    "Meine Abos, beliebte Videos nach Rubriken, Suche, gemerkte Kanäle und Videos.\n\n"
                            + "Meine Abos: den eigenen Kanal (@name) eintragen. YouTube gibt Abos nur heraus, wenn sie öffentlich sind "
                            + "(youtube.com/account_privacy). Sonst die Datei Abos.csv aus dem Google-Export (takeout.google.com) in den Ordner config kopieren.\n\n"
                            + "• OK: Video rechts abspielen; noch einmal OK: Vollbild; Zurück: Ende\n"
                            + "• OK lang: Video merken, Kanal öffnen, Untertitel an/aus, in der YouTube-App öffnen\n• Untertitel sind ausgeschaltet; die Einstellung gilt für alle Videos\n"
                            + "• Kanal merken: im Kanal oben „☆ Kanal merken“\n\n"
                            + "Nötig ist ein eigener API-Schlüssel (console.cloud.google.com, „YouTube Data API v3“): Einstellungen → „YouTube-API-Schlüssel“. "
                            + "Er hat ein Tageskontingent; Suchen verbraucht viel davon, die Rubriken kaum etwas."},
            {"E-Mail",
                    "Die neuesten 50 E-Mails des Posteingangs. Beim Lesen wird nichts verändert oder als gelesen markiert. "
                            + "Anhänge werden nur aufgezählt, Bilder aus dem Internet nicht geladen. ● = ungelesen.\n\n"
                            + "Löschen: OK lang auf eine E-Mail oder der Knopf „Löschen“ oben, dann bestätigen. Die E-Mail kommt beim Anbieter in den Papierkorb.\n\n"
                            + "Einrichten: Einstellungen → „E-Mail-Konto einrichten“ (IMAP). Danach wird eine vierstellige PIN (Ziffern 1–9) festgelegt.\n\n"
                            + "Die PIN wird bei jedem Öffnen abgefragt; beim Verlassen des Bereichs oder der App ist sofort wieder gesperrt. "
                            + "Nach 5 falschen Eingaben gibt es eine Wartezeit. PIN ändern: Einstellungen → „E-Mail: PIN ändern“. "
                            + "PIN vergessen: Konto und PIN werden entfernt, danach neu einrichten."},
            {"WEB",
                    "Links aus der Datei web.txt im Ordner config als Kacheln mit dem Symbol der Webseite:\n\n"
                            + "    Tagesschau=https://www.tagesschau.de/\n    Name=Adresse | Symbol-Adresse\n\n"
                            + "OK öffnet die Seite immer im installierten Browser des Geräts (z. B. Firefox oder ReelBrowser). Sind mehrere installiert: Knopf „Browser“ unten rechts.\n\n"
                            + "Haken „Fullscreen“ unten rechts: der Browser zeigt die Seite ohne Tabs und Adressfeld, nur mit einer schmalen Titelzeile; sie verschwindet beim Wischen bzw. Scrollen mit Maus oder Touch. "
                            + "Das können z. B. Firefox und Chrome, ReelBrowser nicht. Zurück führt wieder zur App."},
            {"Chart",
                    "Kurse von Indizes, Rohstoffen, Euro und Bitcoin. Zeiträume: 1T, 1W, 1M, 3M, 6M, 1J, 2J.\n\n"
                            + "▲▼ Wert wählen, ► in den Chart (◄ ► Cursor, ▲ Zeitraum), OK: Vollbild.\n"
                            + "Bei 1T zählt die Veränderung zum Schlusskurs des Vortags (gestrichelte Linie).\n\n"
                            + "Eigene Werte: Knopf „＋ Eigener Chart“ oben, Name, ISIN oder Kürzel eingeben und auswählen (Aktien, Fonds, Indizes, Währungen, Kryptowährungen). Sie stehen mit ★ unten in der Liste; "
                            + "OK lang: umbenennen oder entfernen.\n\nDrucken: Knopf oben rechts druckt den angezeigten Chart."},
            {"Wetter",
                    "Oben das Wetter des Deutschen Wetterdienstes für den Standort: jetzt, die nächsten 24 Stunden, acht Tage und Warnungen (OK zeigt den Text). Verwendet wird die nächste Station mit Daten, "
                            + "ihr Name steht neben der Temperatur. Außerhalb von Deutschland und Umgebung gibt es keine Vorhersage.\n\n"
                            + "Rechts oben Aufgang und Untergang von Sonne und Mond für den Standort, von der App berechnet.\n\n"
                            + "Standort: Knopf „Standort“, Ort suchen oder Koordinaten eingeben. Er gilt auch für SKY, CAR und MAPS.\n\n"
                            + "Unten die Wetterbilder als Kacheln, OK: Vollbild mit Zoom. Adressen: Einstellungen → „Wetter: 4 Bild-Adressen“."},
            {"Natur",
                    "Heimische Tiere, Pflanzen und Pilze in Deutschland mit Foto, Beschreibung und der Zeit, in der sie am häufigsten gemeldet werden.\n\n"
                            + "• Gruppe wählen (Vögel, Säugetiere, Schmetterlinge, Blumen, Pilze …) oder oben suchen, z. B. „Specht“\n"
                            + "• Knopf neben „Suchen“: ganz Deutschland oder 30 km um den Standort, jeweils ganzes Jahr oder nur der jetzige Monat\n"
                            + "• ♪: Tierstimme vorhanden, OK öffnet die Aufnahmen. Sonst zeigt OK den Text im Vollbild\n\n"
                            + "Die Zahl der Meldungen sagt, wie oft Menschen eine Art fotografiert haben, nicht wie viele Tiere es gibt.\n\n"
                            + "Quellen: iNaturalist (Arten, Fotos, Tonaufnahmen; Urheber stehen am Textende) und Wikipedia (CC BY-SA 4.0). Kostenlos, ohne Schlüssel."},
            {"Übersetzen",
                    "Texte und einzelne Wörter in 24 Sprachen übersetzen. Links schreiben, dann Zurück (Tastatur zu), ▲ und „Übersetzen“. Bei einzelnen Wörtern stehen weitere Möglichkeiten darunter.\n\n"
                            + "• Sprachen oben wählen, ⇄ tauscht sie; „Automatisch erkennen“ findet die Ausgangssprache\n"
                            + "• „Einfügen“ holt Text aus der Zwischenablage, „Übersetzung kopieren“ legt sie dort ab (z. B. für Note)\n"
                            + "• „Drucken“ druckt Text und Übersetzung\n\n"
                            + "Übersetzt wird bei MyMemory (mymemory.translated.net), kostenlos bis etwa 5000 Zeichen am Tag. Der Text wird dorthin geschickt, daher nichts Vertrauliches eingeben."},
            {"Apps",
                    "Alle Android-Apps dieses Geräts, alphabetisch sortiert. OK startet die gewählte App.\n\n"
                            + "Neu installierte oder gelöschte Apps erscheinen beim nächsten Öffnen automatisch."},
            {"Games (Spiele)",
                    "Solitär, Dame, Mühle, Scrabble, Sudoku, Reversi, Yacht, 2048, Tetris, BlockOut, Pac-Man, Asteroids und Space Invaders. Alle Spiele laufen ohne Internet.\n\n"
                            + "Tetris bis Space Invaders laufen in Echtzeit: Zurück oder ⏯ hält sie an, weiter geht es mit einer Pfeiltaste oder OK. Die Tasten stehen rechts neben dem Spiel.\n\n"
                            + "Zurück öffnet im Spiel das Menü: Spiel verlassen, Zug zurücknehmen (nicht bei Scrabble, Yacht und den Echtzeitspielen), Neues Spiel, Schwierigkeit "
                            + "(nicht bei Solitär, Yacht und 2048) und die Spielregeln mit den Tasten.\n\n"
                            + "Der Spielstand wird nach jedem Zug bzw. beim Verlassen gespeichert; beim nächsten Öffnen geht es dort weiter.\n\n"
                            + "Wortliste für Scrabble: github.com/enz/german-wordlist (gemeinfrei, CC0)."},
            {"Dateien im Ordner config",
                    "Diese Textdateien liegen im Aufnahme-Ordner im Unterordner config (z. B. /mnt/hd/KINO/config/) und lassen sich am PC bearbeiten. "
                            + "Fehlen sie, legt die App Beispiele an:\n\n"
                            + "• Radio.txt – Name=URL (| Logo-URL)\n"
                            + "• RSS.txt – FeedName=URL\n"
                            + "• Podcasts.opml – Podcast-Liste (OPML)\n"
                            + "• Merkliste.txt – Favoriten\n"
                            + "• web.txt – Name=URL (| Symbol-URL)\n"
                            + "• Kalender.txt – Name=URL oder Datei.ics (| Farbe)\n"
                            + "• HAOS.txt – Zugang zu Home Assistant (nur zum Einlesen, danach löschen)\n"
                            + "• Einstellungen_….json – exportierte Einstellungen\n\n"
                            + "Bis Version 3.3 lagen die Dateien direkt im Aufnahme-Ordner. Sie werden beim ersten Zugriff nach config kopiert; "
                            + "danach zählt nur noch die Datei in config. Die alten Dateien bleiben liegen und dürfen gelöscht werden, wenn alle Geräte die neue Version haben.\n\n"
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
