# Mediathek Rekorder für Linux

Linux-Fassung der Google-TV-App „Mediathek Rekorder“ (`/root/ai/mediathek-tv`), für Fernseher-Boxen
(z. B. Beelink GT-King mit Armbian) und normale PCs. Gleiche Funktionen und Bedienung wie auf dem Fernseher:

- Suche auf mediathekviewweb.de (Suchsyntax `!Sender #Thema +Titel *Beschreibung >Minuten <Minuten`)
- Speichern direkt per SFTP aufs Netzlaufwerk (oder lokal nach `~/Videos/Mediathek`), MP4 und HLS (ARTE, ORF …)
- Aufnahmen-Liste mit Abspielen/Löschen, Netzlaufwerk 2, Merkliste und Suchverlauf (auch als .txt im Aufnahme-Ordner)
- Live-Sender-Knöpfe, HBV (HbbTV der Sender), EPG (tvtoday.de), E2 (Enigma2-Receiver)
- Wiedergabe mit **mpv** (Hardware-Dekodierung einstellbar) oder VLC

## Pakete

| Datei | Für |
|---|---|
| `dist/mediathek-rekorder_<Version>_arm64.deb` | ARM-64-Bit (GT-King, Raspberry Pi 4/5 mit 64-Bit-System …) |
| `dist/mediathek-rekorder_<Version>_amd64.deb` | x86-64-PCs |

Installieren: `sudo apt install ./mediathek-rekorder_<Version>_<arch>.deb` (zieht Java ≥ 17 und mpv nach).
Starten: Menü „Mediathek Rekorder“ oder `mediathek-rekorder` (`--fenster` = nicht im Vollbild).
Autostart: in den Einstellungen „Autostart: an“ (legt `~/.config/autostart/mediathek-rekorder.desktop` an).

## Bedienung (Fernbedienung oder Tastatur)

| Taste | Wirkung |
|---|---|
| Pfeiltasten | Fokus bewegen / in Listen wählen |
| OK (Enter) | auswählen; in Eingabefeldern: Bildschirmtastatur (Suchfeld: suchen, Knopf ⌨ = Bildschirmtastatur) |
| OK lang (oder M, Kontextmenü-Taste) | Merken / Löschen (wie auf dem Fernseher) |
| ► dann OK (oder P) | in Listen: abspielen |
| Zurück (Esc, Rücktaste) | eine Seite zurück; auf der Startseite: Beenden-Frage |
| Bild↑/Bild↓ | seitenweise blättern |
| F2 / Menü-Taste | Einstellungen · F11 Vollbild an/aus · F9 Statusleiste an/aus |

Im Player (mpv): OK Pause · ◄ 10 s zurück · ► 30 s vor · Bild↑/↓ (⏪/⏩) 10 Min zurück/vor · ⏯ Pause · Home beendet · 0–9 Sprung auf 0–90 % · ▲ Info ·
▼ nächste Tonspur · S Untertitel · Z Seitenverhältnis · Zurück beendet (die Stelle wird gemerkt, außer bei Live).

## Amazon-Fire-TV-Fernbedienung (Bluetooth)

Koppeln: Home-Taste 10 s halten, dann auf der Box `bluetoothctl` (pair, trust, connect). Die Tasten werden per
`/usr/lib/udev/hwdb.d/70-firetv-remote.hwdb` (im Paket enthalten) umgelegt:

| Taste | wird zu | Wirkung |
|---|---|---|
| Zurück | Esc | zurück / Player beenden |
| Home | F10 | zur Startseite / Player beenden |
| Menü ☰ | Kontextmenü | wie OK lang: Merken / Löschen |
| APPS | – | Apps-Menü (das Menü liest die Taste direkt über `/dev/hidraw*`, der Kernel kennt sie nicht) |
| ⏪ / ⏩ | Bild↑ / Bild↓ | seitenweise blättern; im Player 10 Min zurück/vor |
| ⏯ | F5 | in Listen abspielen; im Player Pause |
| Suche (Lupe) | F3 | Startseite, Bildschirmtastatur für die Suche |
| Guide | F6 | EPG „Jetzt im TV“ |

## Apps-Menü (APPS-Taste)

Eigenständiges Programm `mediathek-apps`, startet bei der Anmeldung unsichtbar im Hintergrund
(`/etc/xdg/autostart/mediathek-apps.desktop`, ca. 50 MB Speicher). Die APPS-Taste (unten links) liest das Menü
selbst (udev-Regel `70-firetv-remote.rules` gibt dem angemeldeten Benutzer Zugriff); auf der Tastatur ruft das
XFCE-Tastenkürzel F12 `mediathek-apps` auf → Menü erscheint sofort, egal welches Programm gerade läuft:
Mediathek Rekorder (startet ihn oder holt ihn nach vorn), weitere Programme, Neu starten, Ausschalten.
Zurück/APPS schließt das Menü. Eigene Einträge: `~/.config/mediathek-rekorder/apps.txt`, Zeilen `Name = Befehl`
(nicht installierte Programme werden ausgeblendet).

Einmalig einrichten (als angemeldeter Benutzer):

    xfconf-query -c xfce4-keyboard-shortcuts -p /commands/custom/F12 -n -t string -s mediathek-apps

Neu starten/Ausschalten ohne Passwort: polkit-Regel `/etc/polkit-1/rules.d/50-dater-power.rules`.

## Statusleiste

Unten auf jeder Seite (alle 3 s): Temperaturen (CPU, DDR; gelb ab 70 °C, rot ab 80 °C), CPU-Last, Takt der Kerne,
Speicher, Load und die 4 Prozesse mit der höchsten CPU-Last (Prozent eines Kerns wie bei `top`). Abschaltbar mit F9
oder in den Einstellungen.

## Dateien

- Einstellungen: `~/.config/mediathek-rekorder/app.properties` (Passwörter AES-verschlüsselt, Schlüssel in `.key`)
- Aufträge: `jobs.json`, geänderte HBV/EPG-Adressen: `mdk-urls.txt`, Player-Tasten: `mpv-input.conf`, Positionen: `watch_later/`
- Zusätzliche mpv-Optionen: Eintrag `mpvOptions=` in `app.properties` (z. B. `--audio-device=alsa/hdmi:CARD=…`)

## Bauen

`./build.sh` → `build/mediathek-rekorder.jar` und beide `.deb` in `dist/` (braucht JDK ≥ 17, dpkg-deb, ImageMagick).
Der Kern (`src/de/mediathek/rekorder/core`, `mdk`) ist unverändert aus der TV-App übernommen; die Oberfläche (Swing) ist neu.
