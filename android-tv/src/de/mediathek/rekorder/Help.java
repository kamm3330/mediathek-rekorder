package de.mediathek.rekorder;

import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/** Menü „Hilfe“: alle Funktionen, Optionen und Tasten (links Themen, rechts Text). */
final class Help {
    private Help() {}

    private static final String[][] TOPICS = {
            {"Bedienung allgemein",
                    "Links die Leiste, rechts der gewählte Bereich. Beim Blättern in der Leiste (▲▼) wechselt der Bereich rechts mit.\n\n"
                            + "• ► oder OK: in den Bereich rechts springen\n"
                            + "• ◄ am linken Rand oder Zurück: wieder in die Leiste\n"
                            + "• Zurück in Untermenüs: eine Ebene höher\n"
                            + "• Kanal ▲▼: in Listen seitenweise blättern\n"
                            + "• Zweimal Zurück in der Leiste: App beenden\n\n"
                            + "Oben in der Leiste: Ein/Aus (App beenden), Zahnrad (Einstellungen), Lupe (Mediathek-Suche).\n"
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
                    "Verlauf: die letzten Suchbegriffe. OK wechselt in die Mediathek und sucht erneut.\n\n"
                            + "Favoriten: die Merkliste – gemerkte Filme aus der Mediathek und gespeicherte Podcast-Folgen "
                            + "(Adresse und Text). OK: Details/Abspielen. Die Merkliste liegt als Merkliste.txt im Aufnahme-Ordner "
                            + "und wird mit anderen Geräten abgeglichen."},
            {"Video1 und Video2",
                    "Video1: die eigenen Aufnahmen auf dem Netzlaufwerk (laufende Aufnahmen mit Fortschritt; Abspielen, Löschen). "
                            + "Die Zahl in Klammern = offene Aufnahmen.\n\n"
                            + "Video2: zweites Netzlaufwerk (z. B. Filmsammlung) – nur Abspielen und Löschen, auch in Unterordnern. "
                            + "Einrichten: Einstellungen → „Netzlaufwerk 2“."},
            {"Radio",
                    "Radiosender als Kacheln mit Logo. Die Liste ist die Datei Radio.txt im Aufnahme-Ordner:\n\n"
                            + "    Name=URL\n    Name=URL | Logo-URL\n\n"
                            + "Ohne Logo-Angabe sucht die App das Logo bei radio-browser.info. „↻ Neu laden“ liest die Datei neu.\n"
                            + "Während Radio läuft, kann eine Diashow aus dem Bilder-Ordner laufen (siehe Bilder)."},
            {"Podcast",
                    "Podcasts aus der Datei Podcasts.opml im Aufnahme-Ordner (Standard-OPML, z. B. aus einer Podcast-App exportiert).\n\n"
                            + "Podcast wählen → Folgen (Liste 1/3, Beschreibung 2/3). OK auf eine Folge:\n"
                            + "• Abhören (mit Fortsetzen)\n• Speichern auf das Netzlaufwerk\n• ☆ In Favoriten speichern\n\n"
                            + "Während eine Folge läuft, kann eine Diashow aus dem Bilder-Ordner laufen."},
            {"RSS-Feed",
                    "Nachrichten aus der Datei RSS.txt im Aufnahme-Ordner (Zeilen FeedName=URL).\n\n"
                            + "• Oben links „Feed ▾“: anderen Feed wählen (wird gemerkt) oder RSS.txt neu laden\n"
                            + "• Links die Artikel (1/3), rechts Bild, Text und Links (2/3)\n"
                            + "• ►: in den Text, ▲▼ scrollen, Kanal ▲▼ seitenweise, ◄ zurück\n"
                            + "• A− / A+: Schriftgröße des Textes (auch Einstellungen → „RSS-Schrift“)\n"
                            + "• OK auf einen Artikel: Artikel oder einen seiner Links als Webseite öffnen\n\n"
                            + "Webseite: ▲▼ scrollen, Kanal ▲▼ seitenweise, ◄ ► Links der Seite anspringen, OK öffnen, "
                            + "Menü: Schriftgröße, Zurück: vorige Seite bzw. schließen."},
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
                            + "• Bilder-Ordner (Diashow)\n• Diashow bei Radio/Podcast"},
            {"Dateien im Aufnahme-Ordner",
                    "Diese Textdateien liegen im Aufnahme-Ordner des Netzlaufwerks und lassen sich am PC bearbeiten. "
                            + "Fehlen sie, legt die App Beispiele an:\n\n"
                            + "• Radio.txt – Name=URL (| Logo-URL)\n"
                            + "• RSS.txt – FeedName=URL\n"
                            + "• Podcasts.opml – Podcast-Liste (OPML)\n"
                            + "• Merkliste.txt – Favoriten\n\n"
                            + "Zeilen mit # sind Kommentare."},
    };

    static Node root(android.content.Context c) {
        String v = "";
        try { v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        final String version = v;
        return Node.folder("Hilfe", "", () -> {
            List<Node> r = new ArrayList<>();
            for (String[] t : TOPICS) r.add(Node.note(t[0], t[1]));
            r.add(Node.note("Über", "Mediathek-Rekorder " + version + "\n\nFür Google TV / Android TV."));
            return r;
        });
    }
}
