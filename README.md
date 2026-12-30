# Mediathek Rekorder

**Deutsch** · [English](README.en.md)

Filme aus den Mediatheken (ARD, ZDF, ARTE, 3sat …) suchen, ansehen und **direkt aufs Netzlaufwerk (SFTP/SSHFS) aufnehmen** –
komplett mit der Fernbedienung bedienbar. Dazu Live-TV, Enigma2-Receiver (Programm, Aufnahmen, Timer), Radio, Podcasts,
RSS-Feeds und Bilder-Diashow.

![Android TV](docs/android-tv.png)

## Downloads

Android: [**neueste Version (4.1.1)**](../../releases/latest) · Linux-AppImages: [Release 3.3.1](../../releases/tag/v3.3.1) · ältere Linux-Pakete (.deb): [Release 2.2](../../releases/tag/v2.2)

| Datei | Für |
|---|---|
| `MediathekRekorder-<Version>.apk` | Android TV / Google TV (ab Android 8) |
| `Mediathek-Rekorder-<Version>-x86_64.AppImage` | Linux PC (ab Ubuntu 22.04 / Debian 12), alles eingebaut |
| `Mediathek-Rekorder-<Version>-aarch64.AppImage` | Raspberry Pi 4/5 mit 64-Bit-System (ab „Bookworm“) |
| `mediathek-rekorder_<Version>_amd64.deb` | Linux PC (Debian, Ubuntu, Mint …) |
| `mediathek-rekorder_<Version>_arm64.deb` | Linux ARM 64 Bit (TV-Boxen mit Armbian, Raspberry Pi 4/5 …) |

**Android TV:** APK auf den Fernseher bringen (z. B. „Send Files to TV“, USB-Stick oder `adb install MediathekRekorder-*.apk`)
und installieren („Unbekannte Apps installieren“ erlauben).

**Linux (AppImage 3.x):** `chmod +x Mediathek-Rekorder-*.AppImage && ./Mediathek-Rekorder-*.AppImage` – Java und mpv sind
enthalten. Auf dem Raspberry Pi zusätzlich empfohlen: `sudo apt install mpv`. Mehr: [linux-appimage/README.md](linux-appimage/README.md)

**Linux (.deb, alte Oberfläche 1.0.x):** `sudo apt install ./mediathek-rekorder_*_amd64.deb` – zieht Java und mpv automatisch nach.

## Android TV (Version 4.x) – Funktionen

Oberfläche im Stil von KODI (Estuary): links eine schmale Leiste, rechts der Bereich, oben rechts die Uhr.

### Menüpunkte (linke Leiste, von oben nach unten)

| Menüpunkt | Was er macht |
|---|---|
| **TV** | Enigma2-Receiver (OpenWebif): Programmübersicht, Sender live, Aufnahmen abspielen, Timer setzen und löschen |
| **Live-TV** | Internet-Livestreams der öffentlich-rechtlichen Sender (Das Erste, ZDF, ARTE, 3sat, hr …) |
| **Verlauf** | die letzten Suchbegriffe, mit OK erneut suchen |
| **Mediathek** | Suche in der Filmliste aller Sender; ansehen, aufs Netzlaufwerk aufnehmen, merken |
| **Favoriten** | Merkliste mit Filmen und Podcast-Folgen, wird zwischen Geräten abgeglichen |
| **EPG** | Fernsehprogramm aller Sender; live ansehen oder am Receiver aufnehmen |
| **HBV** | Mediatheken von ARD, ZDF, ARTE und 3sat als Menüs mit Vorschaubildern |
| **KINO** | Kinostarts in Deutschland mit Beschreibung, FSK, Besetzung und Trailern ¹ |
| **DLNA** | Filme, Musik und Bilder von Medienservern im Heimnetz |
| **Video1** | eigene Aufnahmen auf dem Netzlaufwerk, laufende Aufnahmen mit Fortschritt |
| **Video2** | zweites Netzlaufwerk, z. B. eine Filmsammlung |
| **Playlist** | Playlisten (m3u, pls, xspf …) und Ordner mit Musik oder Videos nacheinander abspielen |
| **Radio** | Internetradio aus `Radio.txt` mit Senderlogos, dazu auf Wunsch eine Diashow |
| **DLF** | Deutschlandfunk, Kultur und Nova: Livestreams, Programm, Podcasts, Nachrichten, Suche |
| **Podcast** | Podcasts aus `Podcasts.opml`, laufen im Hintergrund weiter |
| **RSS-Feed** | Nachrichten aus den Feeds in `RSS.txt` mit Bild und Text |
| **Instapaper** | eigene gespeicherte Artikel lesen ¹ |
| **Note** | Notizen auf einem DIN-A4-Blatt: formatieren, drucken, Ausdrucke als Text oder Bild einfügen |
| **PDF** | PDF-, Word-, Excel-, PowerPoint- und OpenOffice-Dokumente vom Server lesen und drucken |
| **Bilder** | Bilder-Ordner vom Server mit Vorschau und Diashow |
| **Games** | Solitär, Dame, Mühle, Scrabble, Sudoku, Reversi, Yacht, 2048, Tetris, BlockOut, Pac-Man, Asteroids, Space Invaders |
| **Off-Timer** | schaltet nach einer Zeit, zu einer Uhrzeit oder am Ende der Wiedergabe alles aus |
| **Hilfe** | alle Funktionen und Tasten erklärt |
| **Chart** | Indizes, Rohstoffe, Euro, Bitcoin und eigene Werte, 1 Tag bis 2 Jahre |
| **Wetter** | Vorhersage des Deutschen Wetterdienstes für den Standort, Sonnen- und Mondzeiten, Wetterbilder |
| **Natur** | heimische Tiere, Pflanzen und Pilze mit Foto, Beschreibung, Jahreszeit und Tierstimmen |
| **Wiki** | Artikel der deutschen Wikipedia suchen und lesen |
| **DICT** | Wörterbuch (Wiktionary), deutsch und englisch |
| **Übersetzen** | Texte und Wörter in 24 Sprachen übersetzen (MyMemory; der Text wird dorthin geschickt) |
| **Tagesschau** | Nachrichten, Ressorts, Regionales und Sendungen mit Text und Video |
| **Kalender** | Woche, Monat, Jahr; Feiertage je Bundesland und eigene Kalender (.ics) |
| **YouTube** | Rubriken, Suche, Kanäle und eigene Abos ¹ |
| **E-Mail** | die neuesten E-Mails per IMAP lesen und löschen, mit PIN geschützt |
| **WEB** | eigene Links aus `web.txt` als Kacheln, öffnen im installierten Browser, auf Wunsch ohne Tabs und Adressfeld |
| **SKY** | Sternenhimmel live über dem eigenen Standort |
| **EARTH** | Sonnensystem in 3D mit Planeten und Monden |
| **MATH** | Mathematik und Physik zum Ausprobieren, mit Zeichnung und Rechenweg |
| **CAR** | Sperrungen, Warnungen und Baustellen auf den Autobahnen, mit Karte |
| **MAPS** | Karte (OpenStreetMap) mit Suche und Route für Auto, Fahrrad und zu Fuß |
| **HAOS** | Geräte aus Home Assistant anzeigen und schalten ¹ |
| **Apps** | die auf dem Gerät installierten Apps starten |

¹ braucht einen eigenen, kostenlosen Zugangsschlüssel. Über der Leiste: Ausschalten, Einstellungen und Suche.

### Außerdem

- **Menü links** anordnen und Menüpunkte ausblenden (Einstellungen → „Menü links“).
- **Bildschirmschoner** (Einstellungen → „Schoner“): über 30 Stück, darunter 24 in Java nachgeschriebene nach XScreenSaver.
- Videos drehen sich auf gedrehten Bildschirmen mit.
- Einstellungen: Netzlaufwerke, Farbschemata aus KODI Estuary, Schriftgröße der ganzen App, Player intern/VLC u. v. m.
- **Drucken** im Netz (IPP/AirPrint) oder in die Zwischenablage für Note.
- **Alles speichern / Alles laden**: Einstellungen, Schlüssel, Notizen und Listen in einer mit Passwort verschlüsselten Datei.
- Aufnahmen laufen im Hintergrund weiter (auch nach Neustart) und werden nach Abbrüchen fortgesetzt.

Mehr: [android-tv/README.md](android-tv/README.md)

## Linux als AppImage (Version 3.x)

Stand 3.3.1: die neueren Bereiche der Android-Version sind dort noch nicht enthalten. Zum Selbstbauen bitte den Stand
[v3.3.1](../../tree/v3.3.1) verwenden.

Die App vom Fernseher, aus demselben Quelltext gebaut: gleiche Oberfläche, gleicher Player, gleiche Steuerung mit
Fernbedienung oder Pfeiltasten. Android-Klassen und Player-Dekoder werden durch Java und mpv ersetzt.
Mehr: [linux-appimage/README.md](linux-appimage/README.md)

## Linux, ältere Oberfläche (Version 1.0.x)

Java/Swing-Oberfläche für Fernbedienung (Pfeiltasten/OK/Zurück), Wiedergabe mit mpv oder VLC, gleiche Kernfunktionen
(Suche, Aufnehmen aufs Netzlaufwerk, Merkliste, HBV, EPG, Enigma2). Die neuen Bereiche der Android-Version
gibt es im Quelltext hier noch nicht.

![Linux](docs/linux.png)

Mehr: [linux/README.md](linux/README.md)

## Selbst bauen

- **Android TV:** Android SDK (build-tools 35, platform 35), JDK 17+. `cd android-tv && ANDROID_SDK=~/android-sdk ./build.sh`
  (ohne Gradle: aapt2 + javac + R8 + apksigner; legt beim ersten Mal einen eigenen Signaturschlüssel an).
- **Linux-AppImages 3.3.1:** Stand `v3.3.1` auschecken, erst Android TV bauen, dann `cd linux-appimage && ./build.sh`.
- **Linux 1.0.x:** JDK 17+. `cd linux && ./build.sh` → `.deb` für amd64/arm64; AppImage: `packaging/mkappimage.sh`.

## Hinweise

Die App nutzt öffentlich zugängliche Daten (Filmliste von MediathekView/mediathekviewweb.de, Webseiten und APIs der Sender)
und freie Dienste wie iNaturalist, Wikipedia, OpenStreetMap, Deutscher Wetterdienst und MyMemory.
KINO: This product uses the TMDB API but is not endorsed or certified by TMDB.
Sie ist kein offizielles Angebot der Sender oder von MediathekView.

Entwickelt mit [Claude Code](https://claude.com/claude-code).

## Lizenz

MIT – siehe [LICENSE](LICENSE). Mitgelieferte Bibliotheken (`libs/`: AndroidX Media3, Guava, JSch, org.json, Jakarta/Java Mail …)
stehen unter ihren eigenen Lizenzen.
