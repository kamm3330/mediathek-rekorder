# Mediathek Rekorder als AppImage (Linux x86-64 und Raspberry Pi 4)

Die Google-TV-App `../android-tv` unverändert als Linux-Programm. Der Quelltext der App wird **nicht** kopiert oder
geändert: `shim/` bildet die benutzten Android-Klassen auf Java/AWT nach, `build.sh` übersetzt beides zusammen.
Neue Version der TV-App → `../android-tv/build.sh`, danach hier `./build.sh`.

## Benutzen

    chmod +x Mediathek-Rekorder-*.AppImage
    ./Mediathek-Rekorder-3.3.1-x86_64.AppImage      # PC
    ./Mediathek-Rekorder-3.3.1-aarch64.AppImage     # Raspberry Pi 4/5, 64-Bit-System

`--fenster` startet im Fenster statt im Vollbild. Ein zweiter Start holt das laufende Programm nach vorn.

Voraussetzungen: PC mit Ubuntu 22.04 / Debian 12 oder neuer (glibc 2.35); Raspberry Pi OS **64 Bit** ab „Bookworm“
(glibc 2.36). Grafische Oberfläche mit X11 oder XWayland. Java und mpv sind enthalten.

## Tasten

| Fernbedienung | Tastatur |
|---|---|
| Steuerkreuz, OK (lang = halten) | Pfeiltasten, Enter |
| Zurück | Esc, Rücktaste (nicht in Eingabefeldern) |
| Menü | F2, Kontextmenü-Taste |
| Suche | F3 |
| Pause, Info, « , », Stopp | F5, F6, F7, F8, F9 |
| Kanal ▲▼ | Bild ↑ / Bild ↓ |
| Ziffern | 0–9 |
| – | F11 Vollbild/Fenster, Strg+Q beenden |

Medientasten von USB-/Funk-Fernbedienungen werden erkannt. Maus: Klick = OK, Rechtsklick = OK lang, Rad = blättern.

## Player

Oberfläche und Bedienung sind die des eingebauten Players der TV-App. ExoPlayer selbst gibt es nur unter Android;
Bild und Ton dekodiert deshalb mpv, unsichtbar im Fenster der App. Auf dem Raspberry Pi wird ein installiertes mpv
bevorzugt (`sudo apt install mpv`), sonst das mitgelieferte. Erzwingen: `MR_MPV=system` oder `MR_MPV=eigen`.

Feineinstellungen (Hardware-Dekodierung, Tonausgang): `~/.config/mediathek-rekorder-tv/linux.properties`

## Unterschiede zum Google TV

- Webseiten und YouTube-Videos öffnen im Browser des Systems.
- „Apps“ zeigt die installierten Linux-Programme.
- Untertitel von Livestreams gibt es nicht (bei Filmen ja).
- Einstellungen vom Fernseher werden nicht übernommen; Netzlaufwerk usw. einmal neu eintragen.

## Dateien

- Einstellungen `~/.config/mediathek-rekorder-tv/` (Passwörter verschlüsselt, Schlüssel nur für den Benutzer lesbar)
- Protokolle `~/.cache/mediathek-rekorder-tv/` (`mpv.log`, `fehler.log`)

## Getestet

Unter Debian 12/13, Ubuntu 22.04 und Fedora 41 (x86-64) auf virtuellem Bildschirm; die ARM-Version im Emulator.
Noch **nicht** getestet: echter Raspberry Pi, Tonausgabe, echte Fernbedienung.

## Lizenzen

Eigener Code: MIT. Die AppImages enthalten mpv, FFmpeg, Java und Schriften unter ihren eigenen Lizenzen
(im Paket unter `usr/share/doc`, Übersicht in [packaging/LIZENZEN.txt](packaging/LIZENZEN.txt)).

## Bauen

Zuerst `../android-tv/build.sh` (erzeugt `R.java`), auf einem Debian/Ubuntu-PC mit x86-64.

`./build.sh` (lädt beim ersten Mal per `fetch.sh` Java 17, mpv, Schriften) → `dist/`. `./build.sh jar` nur das Programm.
