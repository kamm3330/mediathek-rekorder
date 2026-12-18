# Mediathek Rekorder (Google TV)

Sucht auf https://mediathekviewweb.de/ und leitet den gewählten Film direkt per SFTP auf ein
Netzlaufwerk weiter. Auf dem Fernseher wird nichts zwischengespeichert (nur ein kleiner RAM-Puffer).

- Bauen: `./build.sh` → `MediathekRekorder.apk` (Schlüssel `rekorder.keystore` aufheben, sonst sind keine Updates möglich)
- Installieren: `./install-tv.sh`
- Kern (`src/.../core`) ist reines Java, Test: `test/CoreTest.java` gegen einen SSH-Server auf 127.0.0.1:2222
- Suchsyntax wie auf der Webseite: `!Sender #Thema +Titel *Beschreibung >Minuten <Minuten`
- MP4 wird 1:1 kopiert; HLS (ARTE, ORF, SRF …) wird zu .mp4 bzw. .ts zusammengesetzt
- Während der Übertragung heißt die Datei `….part`, erst danach bekommt sie ihren endgültigen Namen
- Live-Knöpfe (Das Erste, ZDF, ZDFneo, ZDFinfo, 3sat, ARTE, hr) in der Filterzeile; Adressen in den Einstellungen
  unter „Live-Sender …“ änderbar (leer bzw. „Standard“ = Vorgabe aus `Live.java`)
- Logos: `mklogos.py` erzeugt `res/drawable-xhdpi/live_*.png` (eigene Schriftbilder); zum Austauschen einfach PNGs
  gleichen Namens (96×96) hineinlegen
- Aufnahmen: oben laufende Aufnahmen, darunter die 150 neuesten .mp4/.ts aus dem Zielordner, OK = Abspielen

## Neu in 2.2
- **Hilfe** (Menü links): alle Bereiche, Tasten, Optionen und Dateien (Themen links, Text rechts, A−/A+).
- **Podcast → Favoriten**: im Menü einer Folge „☆ In Favoriten speichern“ (Adresse und Text landen in der Merkliste).
- **RSS-Links als Webseite**: OK auf einen Artikel → „🌐 Artikel öffnen“ bzw. weitere Links → `WebActivity`
  (Android WebView = Chromium; JCEF gibt es nur für Desktop-Java). ▲▼ scrollen (Chromium-eigen, auch in Dialogen),
  ◄ ► = Tab/Umschalt+Tab (auch in Cookie-Frames), OK = Enter, Menü = Schriftgröße, Zurück = vorige Seite/schließen.
- **Off-Timer „Wiedergabe fertig“**: aus, sobald ein Film/eine Folge zu Ende gespielt ist (einmalig).

## Neu in 2.1
- **Startfehler behoben**: Launcher-Verknüpfungen (z. B. Projectivy) zeigten noch auf die alte Startseite `.SearchActivity`;
  ein `activity-alias` leitet sie jetzt auf `HomeActivity` um.
- **RSS-Feed**: oben Auswahlknopf (Feed ▾) für die Feeds aus RSS.txt (gemerkt), Liste 1/3, Text 2/3; kein Fokusrahmen mehr
  im Text (wanderte beim Scrollen mit) – stattdessen wird der Hintergrund etwas heller. **Podcast** ebenfalls 1/3 : 2/3.
- **Farbschemata aus KODI Estuary**: die XML-Dateien aus `xbmc/addons/skin.estuary/colors` liegen in `assets/colors/`
  und werden zur Laufzeit gelesen (defaults, midnight, charcoal, concrete, teal, green, chartreuse, gold, orange, brown,
  maroon, pink, rose, violet) + „Klassisch“.
- **Off-Timer** (Menü links): Laufzeit 30 Min/1/2/3/4 Std oder Uhrzeit (täglich), an/aus; danach Wiedergabe stoppen,
  App beenden und – falls erlaubt – Bildschirm aus (`DevicePolicyManager.lockNow`, Geräteadministrator nur „force-lock“;
  per ADB: `adb shell dpm set-active-admin de.mediathek.rekorder/.SleepTimer\$Admin`). 1 Minute vorher Hinweis.
- **Bilder** (Menü links): Ordner/Bilder des Bilder-Ordners (eigener SFTP-Zugang in den Einstellungen, vorbelegt mit dem
  Server der Aufnahmen) als Kacheln mit Vorschaubildern; OK auf ein Bild = Diashow ab dort, „▶ Diashow“ = alle Bilder
  (mit Unterordnern) gemischt. Diashow: OK Pause, ◄ ► Bild, ▼ Bildwechsel-Zeit.
- **Diashow bei Radio/Podcast**: Spielt der Player nur Ton, laufen Bilder aus dem Bilder-Ordner im Hintergrund
  (Einstellungen „Diashow bei Radio/Podcast“: aus/5…60 s). Bilder nur im Arbeitsspeicher, keine Dateien auf dem TV.

## Neu in 2.0 – neues Design (wie KODI)
- **Startseite `HomeActivity`**: links eine schmale Leiste (oben Ein/Aus, Zahnrad = Einstellungen, Lupe = Mediathek-Suche),
  rechts der gewählte Bereich, oben rechts Uhr und Statuszeile. Beim Durchblättern der Leiste wechselt der Bereich rechts;
  ► springt hinein, ◄ am linken Rand und Zurück wieder in die Leiste. Zweimal Zurück in der Leiste beendet die App.
- **TV** (früher „E2“): Kategorien Programmübersicht · Sender · Aufnahmen · Timer, dazu „Zuletzt gesehene Sender“ und
  „Zuletzt erstellte Aufnahmen“ als Kacheln mit Picons vom Receiver. Sender als Kacheln (OK live, OK lang/Menü = Programm).
  **Aufnahme über das EPG des Receivers**: Sendung wählen → „● Aufnehmen (Timer am Receiver setzen)“ (`api/timeraddbyeventid`);
  Timer löschen unter „Timer“. Auch im EPG (tvtoday) lässt sich eine Sendung am Receiver aufnehmen.
- **Live-TV**: die Internet-Livestreams (Das Erste … hr) als Kacheln. **HBV**, **EPG** wie bisher, HBV mit Vorschaubildern
  (abschaltbar). **Verlauf** (OK = in der Mediathek suchen), **Favoriten** (= Merkliste), **Video1** (Aufnahmen),
  **Video2** (Netzlaufwerk 2).
- **Mediathek**: oben Suchfeld und „Länge: ab“, darunter Treffer (2/3) und Infos (1/3). Der Sender-Filter ist jetzt in den Einstellungen.
- **Radio**: `Radio.txt` (Name=URL, optional `| Logo-URL`), **Podcast**: `Podcasts.opml`, **RSS-Feed**: `RSS.txt` (FeedName=URL) –
  alle im Aufnahme-Ordner wie Merkliste.txt; fehlen sie, legt die App Beispiele an. Radio-Logos von radio-browser.info.
  RSS: ► in den Text, ▲▼ scrollen, A−/A+ bzw. Einstellungen „RSS-Schrift“; Links des Eintrags stehen unter dem Text.
- **Einstellungen**: Farbschema KODI/Klassisch, Schriftgröße der ganzen App (Schrift − / +, Vorgabe 90 %), HBV-Bilder,
  RSS-Schrift, Mediathek-Sender.
- Symbole: `mkicons.py` (FontAwesome 4) → `res/drawable-xhdpi/ic_*.png`.

## Neu in 1.4
- **Merkliste**: Knopf in der Filterzeile (früher „Hörfassungen“). In Treffer- und Merkliste **OK lang** = merken/entfernen,
  in der Filmansicht Knopf „☆ Merken“. Gemerkte Filme tragen in der Trefferliste einen ★. Die Merkliste zeigt dieselben
  Angaben wie die Trefferliste (OK = Speichern, ► OK = Abspielen).
- **Einstellungen**: „Hörfassungen: aus/an“ und „Aufnahmen speichern: NETZ/LOKAL“ (gelten sofort). LOKAL = `Download/Mediathek`
  auf dem Gerät, wählbar erst ab 2 GB freiem Speicher.
- **Aufnahmen**: OK auf einem Film → Abspielen / Löschen …; OK lang = Löschen. Immer mit Nachfrage („Abbrechen“ vorausgewählt).
  Liste zeigt Filme vom Netzlaufwerk und aus dem lokalen Ordner (Kennzeichen „Netz“/„Lokal“).
- **Merkliste.txt / Suchverlauf.txt** im Aufnahme-Ordner (NETZ bzw. LOKAL): werden nach jeder Änderung geschrieben und beim
  Öffnen der App abgeglichen. Am PC geänderte/gelöschte Einträge übernimmt die App.

## Neu in 1.5
- **Eigener Videoplayer** (ExoPlayer/Media3, Bibliotheken in `libs/`). Einstellungen → „Videoplayer: INTERN/VLC“ (Vorgabe INTERN).
  Spult auch in .ts-Aufnahmen und HLS-Streams. Bedienung: OK Pause · ◄ ► 10 s zurück / 30 s vor (halten = immer schneller,
  gesprungen wird nach dem Loslassen) · 0–9 Sprung zu 0–90 % · ▲ Info · ▼ Menü (Tonspur, Untertitel, Bild einpassen/Zoom,
  Von vorn, Mit VLC öffnen) · Zurück Ende. Die Stelle wird je Film gemerkt (ab 1 Min., bis 2 Min. vor Schluss).
  Bei einem Fehler bietet der Player „Mit VLC öffnen“ an; fehlt VLC, wird immer der eigene Player genommen.
- **Netzlaufwerk 2**: Einstellungen → „Netzlaufwerk 2 …“ (eigene Seite mit TEST ohne Schreiben, Entfernen). Nur zum Abspielen
  und Löschen; Aufnahmen landen nie dort. In „Aufnahmen“ erscheint oben die Umschaltung „Aufnahmen / Netzlaufwerk 2“,
  dort mit Unterordnern (Zurück = Ordner höher) und mehr Formaten (.mkv, .avi, .mov, .webm, .m2ts …).
- Wiedergabe-Server hält eine SSH-Verbindung offen und öffnet je Spulvorgang nur einen neuen SFTP-Kanal (vorher jedes Mal
  eine neue Anmeldung) – Spulen geht dadurch spürbar schneller, auch mit VLC.
- **Ton bei DVB-Aufnahmen (.ts)**: deren Ton ist MP2 und AC-3, was Android selbst nicht dekodiert -> FFmpeg-Tondecoder
  (Jellyfin-Build `org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1`, `libs/jni/<abi>/libffmpegJNI.so`, nur ARM). Media3 deshalb 1.9.0.
  Findet der Player trotzdem keine abspielbare Tonspur, meldet er das (statt stumm zu spielen).
- Build jetzt mit R8 (nur Verkleinern, `proguard.pro`), APK ca. 2,6 MB (davon 2,8 MB unkomprimiert FFmpeg).

## Neu in 1.7
- **Knopf „mdk“ entfernt** (Nachbau des Kodi-Addons) – „HBV“ deckt das ab. Zweite Zeile jetzt: Merkliste · HBV · EPG · E2.
- **Knopf „EPG“**: Fernsehprogramm von tvtoday.de (wie im Kodi-Addon ARDundZDF), reines Textmenü:
  - „Jetzt im TV“ (40 wichtige Sender, laufende Sendung mit Restzeit), „Heute ab 20:15“ (mit „Danach“),
    „Alle Sender“ (192 Sender: öffentlich-rechtlich, privat, Pay-TV) mit Programm von gestern bis in 6 Tagen.
  - Im Tagesprogramm ist die laufende Sendung vorgewählt. Ist ein Enigma2-Receiver eingerichtet, steht oben
    „▶ … live ansehen (Receiver)“ und OK auf die laufende Sendung schaltet live dazu.
- **Knopf „E2“**: Bouquets und Sender eines Enigma2-Receivers (OpenWebif), auch die Radio-Bouquets. OK = live ansehen
  (Stream `http://<IP>:8001/<Service-Referenz>`, eigener Player oder VLC). Rechts: laufende Sendung aus dem EPG des
  Receivers, Lücken werden mit tvtoday.de gefüllt.
- **Einstellungen → „Enigma2-Receiver (E2) …“**: Adresse, Benutzer, Passwort (verschlüsselt gespeichert), Stream-Port,
  TEST (Anmeldung, Bouquets, Stream-Port) und „Senderliste“.
- „HBV/EPG: URLs prüfen …“ (vorher „mdk: …“): neue Adresse `EPG_API` in `assets/mdk-urls.txt`, geprüft gegen
  `resources/lib/EPG.py`.
- Code: `mdk/Epg.java`, `mdk/E2.java`, `E2ConfigActivity.java`.

## Neu in 1.6
- **„Neueste zuerst“** (Sortierung der Suchtreffer) ist jetzt in den Einstellungen („Sortierung: …“).
- **Eigener Player: Untertitel sind zu Beginn immer aus** (einschalten über ▼ Menü → Untertitel).
- **Knopf „HBV“**: Inhalte der HbbTV-Angebote („roter Knopf“) der Sender: ARD-Mediathek je Landesrundfunkanstalt
  (Das Erste, BR, HR, MDR, NDR, RB, RBB, SR, SWR, WDR, ONE, alpha, tagesschau24, phoenix, KiKA, funk), ZDF (Startseite,
  Sendung verpasst, A-Z, Kategorien, Nachrichten, Sportstudio, Barrierearm), ZDFneo und ZDFinfo (Sendung verpasst),
  ZDFtivi, 3sat, ARTE, KiKA, phoenix. Rechts die Infos zum Eintrag; OK auf ein Video: Abspielen oder Speichern.
- **Adressen in `assets/mdk-urls.txt`**. Einstellungen → „URLs prüfen …“ vergleicht sie mit dem Quelltext des
  Kodi-Addons [ARDundZDF](https://github.com/rols1/Kodi-Addon-ARDundZDF) auf GitHub und bietet geänderte Werte zur
  Übernahme an (eigene Datei auf dem Gerät, `files/mdk-urls.txt`; zurücksetzbar).
- Code: `src/de/mediathek/rekorder/mdk/` (reines Java, am PC testbar), Oberfläche `MdkActivity.java`.
