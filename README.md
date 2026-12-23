# Mediathek Rekorder

Filme aus den Mediatheken (ARD, ZDF, ARTE, 3sat …) suchen, ansehen und **direkt aufs Netzlaufwerk (SFTP/SSHFS) aufnehmen** –
komplett mit der Fernbedienung bedienbar. Dazu Live-TV, Enigma2-Receiver (Programm, Aufnahmen, Timer), Radio, Podcasts,
RSS-Feeds und Bilder-Diashow.

*Search, watch and record German public-broadcaster media libraries straight to a network drive (SFTP) – remote-control friendly.
Android TV app and Linux version. UI language: German.*

![Android TV](docs/android-tv.png)

## Downloads

Android: [**neueste Version**](../../releases/latest) · Linux: [**Release 2.2**](../../releases/tag/v2.2)

| Datei | Für |
|---|---|
| `MediathekRekorder-<Version>.apk` | Android TV / Google TV (ab Android 8) |
| `mediathek-rekorder_<Version>_amd64.deb` | Linux PC (Debian, Ubuntu, Mint …) |
| `mediathek-rekorder_<Version>_arm64.deb` | Linux ARM 64 Bit (TV-Boxen mit Armbian, Raspberry Pi 4/5 …) |
| `Mediathek-Rekorder-<Version>-x86_64.AppImage` | Linux PC, jede Distribution, Java ist eingebaut |

**Android TV:** APK auf den Fernseher bringen (z. B. „Send Files to TV“, USB-Stick oder `adb install MediathekRekorder-*.apk`)
und installieren („Unbekannte Apps installieren“ erlauben).

**Linux (.deb):** `sudo apt install ./mediathek-rekorder_*_amd64.deb` – zieht Java und mpv automatisch nach.

**Linux (AppImage):** `chmod +x Mediathek-Rekorder-*.AppImage && ./Mediathek-Rekorder-*.AppImage` – zum Abspielen wird
**mpv** (oder VLC) des Systems benutzt: `sudo apt install mpv`.

## Android TV (Version 3.x) – Funktionen

Oberfläche im Stil von KODI (Estuary): links eine schmale Leiste, rechts der Bereich, oben rechts die Uhr.

- **TV** – Enigma2-Receiver über OpenWebif: Programmübersicht, Sender mit Picons, Aufnahmen abspielen,
  **Aufnahme-Timer am Receiver setzen** und löschen
- **Live-TV** – Livestreams Das Erste … hr
- **Mediathek** – Suche über die ganze Filmliste, Länge ab …, Treffer 2/3 + Infos 1/3
- **HBV** – Mediatheken von ARD, ZDF, ARTE, 3sat als Menüs mit Vorschaubildern
- **EPG** – Fernsehprogramm, Sendung live ansehen oder am Receiver aufnehmen
- **Verlauf**, **Favoriten** (Merkliste, auch Podcast-Folgen)
- **Video1 / Video2** – eigene Aufnahmen bzw. zweites Netzlaufwerk abspielen und löschen
- **Radio** (`Radio.txt`: Name=URL, Logos von radio-browser.info), **Podcast** (`Podcasts.opml`),
  **RSS-Feed** (`RSS.txt`, Feed-Auswahl, eigene Schriftgröße, Links als Webseite öffnen)
- **Bilder** – Ordner per SFTP mit Vorschaubildern, Diashow; Diashow auch bei Radio/Podcast
- **DLF**, **DLNA**, **Playlist**, **PDF**/Office-Dokumente, **Instapaper**, **Note** (Notizblock), **Wiki**, **Wetter**, **Apps**
- **Tagesschau** – Nachrichten, Ressorts, Regionales, Sendungen; Text und Video direkt im Bereich
- **Kalender** – Woche/Monat/Jahr, Feiertage je Bundesland, eigene Kalender (`Kalender.txt`, .ics, z. B. Müllabfuhr)
- **YouTube** – Rubriken, Suche, Kanäle, eigene Abos (eigener API-Schlüssel nötig)
- **E-Mail** – die neuesten 50 E-Mails per IMAP, nur lesen, mit PIN geschützt
- **WEB** – Links aus `web.txt` als Kacheln, öffnen im Browser des Geräts
- **Chart** – Indizes, Rohstoffe, Euro, Bitcoin von 1 Tag bis 2 Jahre
- **Spiele** – Solitär, Dame, Mühle, Scrabble, Sudoku, Reversi, Yacht, 2048
- **Off-Timer** – nach 30 Min … 4 Std, zu einer Uhrzeit oder wenn die Wiedergabe fertig ist: alles aus (auch Bildschirm)
- **Hilfe** – alle Funktionen und Tasten in der App
- Einstellungen: Netzlaufwerke, Farbschemata aus KODI Estuary, Schriftgröße der ganzen App, Player intern/VLC u. v. m.
- Aufnahmen laufen im Hintergrund weiter (auch nach Neustart) und werden nach Abbrüchen fortgesetzt.

Mehr: [android-tv/README.md](android-tv/README.md)

## Linux (Version 1.0.x)

Java/Swing-Oberfläche für Fernbedienung (Pfeiltasten/OK/Zurück), Wiedergabe mit mpv oder VLC, gleiche Kernfunktionen
(Suche, Aufnehmen aufs Netzlaufwerk, Merkliste, HBV, EPG, Enigma2). Die neuen Bereiche der Android-Version
gibt es im Quelltext hier noch nicht.

![Linux](docs/linux.png)

Mehr: [linux/README.md](linux/README.md)

## Selbst bauen

- **Android TV:** Android SDK (build-tools 35, platform 35), JDK 17+. `cd android-tv && ANDROID_SDK=~/android-sdk ./build.sh`
  (ohne Gradle: aapt2 + javac + R8 + apksigner; legt beim ersten Mal einen eigenen Signaturschlüssel an).
- **Linux:** JDK 17+. `cd linux && ./build.sh` → `.deb` für amd64/arm64; AppImage: `packaging/mkappimage.sh`.

## Hinweise

Die App nutzt öffentlich zugängliche Daten (Filmliste von MediathekView/mediathekviewweb.de, Webseiten und APIs der Sender).
Sie ist kein offizielles Angebot der Sender oder von MediathekView.

Entwickelt mit [Claude Code](https://claude.com/claude-code).

## Lizenz

MIT – siehe [LICENSE](LICENSE). Mitgelieferte Bibliotheken (`libs/`: AndroidX Media3, Guava, JSch, org.json, Jakarta/Java Mail …)
stehen unter ihren eigenen Lizenzen.
