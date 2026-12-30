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

## Neu in 4.1.1
- **Gedrehter Bildschirm** (z. B. 180°): Videos drehen sich jetzt mit. Die Videoebene mancher Boxen (GT-King) tut das nicht,
  deshalb zeichnet der Player bei gedrehtem Bildschirm über eine TextureView (`PlayerActivity.videoView`); sonst unverändert.

## Neu in 4.1
- **24 weitere Bildschirmschoner** nach XScreenSaver: Abstractile, BinaryRing, BoxFit, CloudLife, Coral, CubicGrid, Deco, EtruscanVenus, Euler2D, FadePlot, Flame, FluidBalls, Flurry, Galaxy, GLMatrix, Halftone, Halo, HexaDrop, Interaggregate, Moire, Squiral, StarWars, Substrate, Thornbird.
  Neu in Java geschrieben (`saver/XsPix`, `XsArt`, `XsGl`, `Abstractile`), Urheber/Lizenzen: `assets/xscreensaver-lizenzen.txt`.
- Einstellung „Danach Google TV überlassen“ entfernt: der Schoner läuft, bis eine Taste kommt.

## Neu in 4.0
- **Menü links anordnen** (Einstellungen → „Menü links“): Reihenfolge ändern (OK lang, ▲▼, OK) und Menüpunkte per Haken
  ein- oder ausblenden. Code: `MenuBar.java`, Prefs `menuOrder`/`menuHidden`.
- **Bildschirmschoner** (Einstellungen → „Schoner“): startet nach x Minuten ohne Taste, auch bei angehaltenem Film.
  Bunte Vierecke, Matrix, Sternenflug, Röhren, Linien, Labyrinth, Spirograph, Feuerwerk, Plasma, Uhr, Diashow, Schwarz,
  Zufall. Code: `ScreenSaver.java`, `saver/`. Test: `am start -n de.mediathek.rekorder/.HomeActivity --es saver matrix`.
- **HAOS** (Menü): Geräte aus Home Assistant über die REST-API schalten, Zugang über `config/HAOS.txt` oder Eingabe, Token
  verschlüsselt gespeichert. Code: `HaosPanel.java`, `core/Haos.java` (reines Java, am PC testbar).

## Neu in 3.9.2

- **WEB**: Haken „Fullscreen“ für den installierten Browser: Seite ohne Tabs und Adressfeld (Custom Tab; Firefox, Chrome …).

## Neu in 3.9.1

- **WEB**: Links öffnen immer im installierten Browser des Geräts; die eigene Anzeige in der App ist entfallen.
- Kacheln ragen nicht mehr in die Fußzeile.

## Neu in 3.9

- **Natur** neu: heimische Tiere, Pflanzen und Pilze in Deutschland (18 Gruppen, Suche mit deutschen Namen) mit Foto, Beschreibung, Jahreszeit und Tierstimmen; wahlweise ganz Deutschland oder 30 km um den Standort, ganzes Jahr oder jetziger Monat. Quellen: iNaturalist und deutsche Wikipedia, ohne Schlüssel. Ersetzt freepublicapis.com.
- **Übersetzen** (neuer Menüpunkt): Texte und Wörter in 24 Sprachen über MyMemory, ohne Schlüssel, etwa 5000 Zeichen am Tag. Der Text wird an den Dienst geschickt.
- **Alles speichern/laden**: wirklich eine Datei (Format 3), auch mit allen Dateien aus `config` und den Bildern der Notizen; verschlüsselt mit AES-256-GCM (Schlüssel per PBKDF2, 210000 Runden). Ältere Formate lassen sich weiter laden.
- **Drucken → In die Zwischenablage**, danach in **Note** mit „Einfügen“ als Text oder als Bild der DIN-A4-Seiten; geht auch ohne Drucker.
- **Note**: echtes DIN-A4-Blatt, Rand, Schrift und Seitenumbrüche wie im Druck.
- Wiki: Überschriften ohne Steuerzeichen.

## Neu in 3.8
- **WEB**: Haken „Fullscreen“ unten rechts – Seiten öffnen bildschirmfüllend in der App (`WebActivity.openFull`), da sich fremde Browser nicht von außen auf Vollbild schalten lassen.
- **Alles speichern / Alles laden** (`Backup`, Format 2): Einstellungen, Passwörter, API-Schlüssel, E-Mail-PIN, Notizen, Spielstände, Verlauf; die ganze Datei ist mit einem Passwort verschlüsselt. Dateien bis 3.7 lassen sich weiter laden.
- **Farbschema „Eigenes“** (`ColorDialog`): sechs Farben über Palette, Regler oder Hex-Wert, auch helle Schemata.
- **Chart**: „＋ Eigener Chart“ (Suche nach Name, ISIN oder Kürzel bei Yahoo Finance), Aufteilung 1/4 – 3/4, Drucken oben; OK lang auf einem eigenen Eintrag: umbenennen/entfernen.
- **Note**: mehrere Notizen auf weißem Blatt mit Symbolleiste, Drucken (`NotePanel`, `NoteStore`, `files/notes/*.json`); die alte Notiz wird übernommen (`note.alt`).
- **Wetter**: Deutscher Wetterdienst (`core/Dwd`, WarnWetter-Schnittstelle, Stationsliste `assets/dwd-stationen.txt` aus `tools/mkdwd.py`) mit Standort, Sonnen-/Mondzeiten (`Astro`); die Wetterbilder als Kacheln darunter.
- **Natur** (Menü): erste Fassung, in 3.9 ersetzt.

## Neu in 3.6
- **KINO**: Kinostarts in Deutschland mit Einzelheiten und Trailern (`mdk/Tmdb.java`), eigener TMDb-Schlüssel nötig.
  This product uses the TMDB API but is not endorsed or certified by TMDB.
- **MAPS**: Kartenarten CyclOSM (Vorgabe), Standard, Radfahrerkarte, Verkehrskarte (`Tiles.java`), Ersatzkarte bei Ausfall; Route für Auto, Fahrrad, zu Fuß
  (`core/Route.java`, routing.openstreetmap.de, höchstens 1 Anfrage je Sekunde). Original-Karten von Thunderforest mit eigenem Schlüssel.
- **MATH**: Mechanik und Elektrizität (`core/PhysicsTopics.java`), Formelsammlung Physik von fersch.de, wird nicht mitgeliefert.
- **Drucken**: Knopf in Wiki, DICT, MATH, MAPS, Instapaper, Kalender; „Screenshot drucken“ im Druckdialog.
- **YouTube**: ohne Untertitel, umschaltbar über OK lang.

## Neu in 3.7
- **Games** (vorher „Spiele“): neu Tetris, BlockOut, Pac-Man, Asteroids, Space Invaders. Regeln in `game/` (Basis `Arcade.java`, ohne Android), Oberfläche `ArcadeView.java`.

## Neu in 3.5
- **MATH**: rund 50 Themen aus Algebra, Geometrie und Funktionen mit verstellbaren Werten, Zeichnung und Rechenweg (`core/MathTopics.java`, `core/Expr.java`,
  `core/Scene.java`, ohne Android, am PC testbar). Formelsammlung von fersch.de als PDF, wird nur bei Bedarf von dort geladen und nicht mitgeliefert.
- **EARTH**: Sonnensystem in 3D (`SolarView.java`, OpenGL ES 2; Daten `core/Solar.java`). Oberflächen in `assets/solar`: Solar System Scope, CC BY 4.0
  (https://www.solarsystemscope.com/textures/), verkleinert.
- **DICT**: Wiktionary deutsch/englisch (CC BY-SA 4.0).
- **CAR**: Sperrungen, Warnungen, Baustellen von https://verkehr.autobahn.de mit Karte und Umkreis um den Standort.
- **MAPS**: Karte im Stil von openstreetmap.de mit Adress-Suche (Nominatim). © OpenStreetMap-Mitwirkende (ODbL). Kein Vorausladen, 7 Tage Zwischenspeicher;
  der Kachelserver ist nur für nichtkommerzielle Nutzung freigegeben.

## Neu in 3.4
- **PDF: „Drucken“** links neben − / +: Drucker im Netz suchen (mDNS) oder Adresse eingeben, Seiten, Exemplare, doppelseitig, schwarzweiß.
  Eigener IPP-Client (`core/Ipp.java`), da Google TV keinen Druckdienst hat. Office-Dokumente werden als Text gedruckt.
- **E-Mail: „Löschen“** (Knopf oder OK lang) verschiebt nach Rückfrage in den Papierkorb des Postfachs.
- **Ordner `config`** im Aufnahme-Ordner für Merkliste.txt, Suchverlauf.txt, Radio.txt, RSS.txt, Podcasts.opml, Kalender.txt, web.txt, Abos.csv.
  Alte Dateien werden beim ersten Zugriff kopiert, die Originale bleiben liegen. (Ältere Abschnitte unten nennen noch den Aufnahme-Ordner.)
- **Einstellungen exportieren / importieren** (`config/Einstellungen_….json`), Passwörter nur auf Wunsch und verschlüsselt (PBKDF2, AES-256-GCM).
- **SKY**: Sternenhimmel live für den eigenen Standort, eigene Berechnung (`core/Astro.java`), Zusatzdaten von JPL Horizons (NASA), Ortssuche open-meteo.com.
  Sterndaten: d3-celestial, (c) 2015 Olaf Frohn, BSD-3-Clause (`assets/licenses/d3-celestial.txt`), umgewandelt mit `tools/mksky.py`.

## Neu in 3.3.1
- **YouTube › Meine Abos**: neueste Videos aller abonnierten Kanäle; über den eigenen Kanal (Abos öffentlich) oder `Abos.csv` aus dem Google-Export.
- **Tagesschau**: Text und Bild springen beim Blättern nicht mehr.

## Neu in 3.3
- **Tagesschau**: Kacheln (Startseite, Nachrichten, Sendungen, Ressorts, Regional, Suche), Liste 1/3, Text und Video 2/3 (`mdk/Tagesschau`, API `api2u`).
- **Kalender**: Woche/Monat/Jahr mit Feiertagen je Bundesland (`CalendarView`, `core/Ical`), weitere Kalender über `Kalender.txt` (.ics).
- **YouTube**: YouTube Data API v3 mit eigenem Schlüssel (Einstellungen), Wiedergabe im offiziellen eingebetteten Player (`mdk/Youtube`, `InlinePlayer`).
- **E-Mail**: neueste 50 E-Mails per IMAP, nur lesen (`core/MailBox`), PIN-Abfrage bei jedem Öffnen (`PinPad`, `MailPanel`).
- **WEB**: Links aus `web.txt` als Kacheln mit Seitensymbol (`core/Favicon`), OK öffnet den Browser des Geräts.
- **Chart**: Zeiträume 1T und 1W neu, 3J entfernt.

## Neu in 3.0
- **PDF** (Menü links): Dokumente aus zwei SFTP-Ordnern (Einstellungen „PDF-Ordner 1/2“, Auswahl oben rechts). Liste 1/3, Dokument 2/3.
  PDF über `PdfRenderer` mit Zoom (− / +) und Vollbild (`ZoomFull`: OK = Zoom, ▲▼◄► bewegen/blättern); Word/Excel/PowerPoint/OpenOffice
  als Text (`core/OfficeText`, ohne Bibliothek). Die Datei liegt nur während der Anzeige im Zwischenspeicher der App.
- **Chart**: eigener Kurs-Chart (`ChartView`) mit Zeitraum 1M–3J, Cursor (◄►), Hoch/Tief, Vollbild. Daten: Yahoo-Finance-Chartdaten
  (`core/Quotes`): DAX, MDAX, Euro Stoxx 50, Heizöl (HO=F in €/100 l), Brent, WTI, Erdgas, Gold, Silber, Platin, Kupfer, EUR/USD;
  Rohstoffe mit dem EUR/USD-Kurs je Zeitpunkt in Euro umgerechnet.
- **PDF-Liste**: neuestes Dokument zuerst; Suchfeld oben ruft `pdfgrep` per SSH auf dem Server auf (Treffer mit Seite, OK öffnet dort).
- **Wetter**: vier Bilder untereinander auf volle Breite, animierte GIFs laufen (`AnimImg`, ImageDecoder ab Android 9); Adressen in den Einstellungen.
- **Wiki**: Suchfeld, Treffer 1/3, Artikel 2/3 mit Vollbild (de.wikipedia.org, MediaWiki-API).
- **Radio** läuft im Hintergrund wie DLF/Podcast (OK lang: im Player).
- **HBV**: beim Anwählen eines Videos werden Sendung, Sender, Sendezeit, Dauer, Qualität und ausführliche Beschreibung nachgeladen.
- **Apps** steht jetzt ganz unten in der Leiste.

## Neu in 2.9
- **Apps** (Menü links): alle startbaren Android-Apps des Geräts als Kacheln, OK startet sie (`AppsPanel`).

## Neu in 2.8
- **Ton im Hintergrund** (DLF, Podcasts, gemerkte Folgen): `AudioService` spielt weiter, während die App bedient wird; ■ neben der Uhr stoppt
  (◄ aus der Leiste oder ▲ am oberen Rand des Bereichs). Der Vollbild-Player bleibt über „Im Player öffnen“ erreichbar.
- **Note** (Menü links): großes Textfeld, speichert sich selbst (`NotePanel`, `note.txt` im privaten App-Speicher).

## Neu in 2.7
- **Spiele** (Menü links): Solitär, Dame, Mühle, Scrabble, Sudoku, Reversi, Yacht, 2048 (`GameActivity`, `*View.java`; Regeln und Computergegner
  ohne Android-Abhängigkeit in `game/`). Wortliste: https://github.com/enz/german-wordlist (CC0), umgewandelt mit `tools/mkwords.py`
  nach `assets/woerter.bin`; Kachelbilder: `tools/mkgames.py`.

## Neu in 2.6
- **Playlist** (Menü links): Playlisten (m3u, m3u8, pls, xspf, asx, wpl) aus einem SFTP-Ordner, Liste 1/3, Inhalt 2/3; Wiedergabe als
  Warteschlange mit nächster/voriger Titel, Zufall, Wiederholen (`core/Playlist.java`, `PlaylistPanel`, `PlayQueue`).

## Neu in 2.5
- **Text im Vollbild** (`FullText.java`): Knopf neben A−/A+ bzw. in der Info-Spalte von Mediathek/Favoriten; weiß auf schwarz, alles scrollbar.
- **Radio**: Anzeige beim Hören wählbar – Diashow oder Radio-Logo (Knopf „Anzeige“ oder ▼ Menü im Player).

## Neu in 2.4
- **Instapaper** (Menü links): gespeicherte Artikel über die offizielle API v2 (`mdk/Instapaper.java`), Anmeldung mit persönlichem
  Zugangsschlüssel (instapaper.com/developers/applications → „Generate access token“), verschlüsselt auf dem TV gespeichert.
- **Leiste** neu sortiert (`HomeActivity.ORDER`), Ein/Aus → Zahnrad → **Lupe** mit ► erreichbar; Lupe öffnet die Mediathek.
- **Verlauf**: OK lang löscht einen Eintrag (Vorschläge werden ausgeblendet). **Hilfe → Über**: Autor, Datum, Technik.

## Neu in 2.3
- **DLF** (Menü links, ganz unten): Deutschlandfunk, Kultur und Nova wie in der Dlf-App – Magazin, Radio (live, Programmplan mit
  Audios), Podcasts, Themen, Nachrichten, Suche, Mein DLF. `mdk/Dlf.java` (reines Java) liest die JSON-Daten der Webseiten
  (`script.js-client-queries`), die RSS-/Podcast-Feeds und `/api/partials/…` (Suche, Audios einer Sendung); `DlfPanel` ist die Oberfläche.
- **OK lang auf ein Audio** (DLF, Podcast): direkt in die Favoriten/Merkliste; gemerkte Audios haben in der Liste ein ★.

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
