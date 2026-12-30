# Mediathek Rekorder

[Deutsch](README.md) · **English**

Search and watch films from the media libraries of the German-language public broadcasters (ARD, ZDF, ARTE, 3sat …) and **record them
straight to a network drive (SFTP/SSHFS)** – operated entirely by remote control. Also live TV, Enigma2 receivers (guide, recordings,
timers), radio, podcasts, RSS feeds and picture slideshows. The user interface is in German.

![Android TV](docs/android-tv.png)

## Downloads

Android: [**latest version (4.1.1)**](../../releases/latest) · Linux AppImages: [release 3.3.1](../../releases/tag/v3.3.1) · older Linux packages (.deb): [release 2.2](../../releases/tag/v2.2)

| File | For |
|---|---|
| `MediathekRekorder-<version>.apk` | Android TV / Google TV (Android 8 or newer) |
| `Mediathek-Rekorder-<version>-x86_64.AppImage` | Linux PC (Ubuntu 22.04 / Debian 12 or newer), everything included |
| `Mediathek-Rekorder-<version>-aarch64.AppImage` | Raspberry Pi 4/5 with a 64-bit system ("Bookworm" or newer) |
| `mediathek-rekorder_<version>_amd64.deb` | Linux PC (Debian, Ubuntu, Mint …) |
| `mediathek-rekorder_<version>_arm64.deb` | Linux ARM 64 bit (TV boxes with Armbian, Raspberry Pi 4/5 …) |

**Android TV:** copy the APK to the TV (e.g. "Send Files to TV", USB stick or `adb install MediathekRekorder-*.apk`)
and install it (allow "Install unknown apps").

**Linux (AppImage 3.x):** `chmod +x Mediathek-Rekorder-*.AppImage && ./Mediathek-Rekorder-*.AppImage` – Java and mpv are
included. On a Raspberry Pi `sudo apt install mpv` is also recommended.

**Linux (.deb, old interface 1.0.x):** `sudo apt install ./mediathek-rekorder_*_amd64.deb` – installs Java and mpv automatically.

## First steps (Android TV)

1. Open the settings (gear above the menu) and enter the network drive: server, port, user, password and target folder. The connection is tested.
2. Choose **Mediathek**, enter a search term and press OK on a film to watch it or record it to the network drive.
   Search syntax: `!channel #topic +title *description >minutes <minutes`
3. Recordings are found under **Video1**. They continue in the background and resume after interruptions.
4. **Hilfe** (help) explains all functions and keys (in German).

## Menu items (left bar, German names as shown in the app)

| Item | What it does |
|---|---|
| **TV** | Enigma2 receiver (OpenWebif): guide, live channels, play recordings, set and delete timers |
| **Live-TV** | internet live streams of the public broadcasters |
| **Verlauf** | recent search terms, OK searches again |
| **Mediathek** | search the film list of all broadcasters; watch, record, bookmark |
| **Favoriten** | bookmarks for films and podcast episodes, synchronised between devices |
| **EPG** | TV guide; watch live or record on the receiver |
| **HBV** | media libraries of ARD, ZDF, ARTE and 3sat as menus with preview pictures |
| **KINO** | cinema releases in Germany with description, age rating, cast and trailers ¹ |
| **DLNA** | films, music and pictures from media servers in the home network |
| **Video1** / **Video2** | own recordings on the network drive / a second network drive |
| **Playlist** | play playlists (m3u, pls, xspf …) and folders with music or videos |
| **Radio** | internet radio from `Radio.txt` with station logos, optionally with a slideshow |
| **DLF** | Deutschlandfunk, Kultur and Nova: live, programme, podcasts, news, search |
| **Podcast** | podcasts from `Podcasts.opml`, continue in the background |
| **RSS-Feed** | news from the feeds in `RSS.txt` with picture and text |
| **Instapaper** | read your own saved articles ¹ |
| **Note** | notes on an A4 sheet: format, print, insert printouts as text or picture |
| **PDF** | read and print PDF, Word, Excel, PowerPoint and OpenOffice documents from the server |
| **Bilder** | picture folders from the server with preview and slideshow |
| **Games** | Solitaire, draughts, nine men's morris, Scrabble, Sudoku, Reversi, Yacht, 2048, Tetris, BlockOut, Pac-Man, Asteroids, Space Invaders |
| **Off-Timer** | switches everything off after a time, at a time of day or at the end of playback |
| **Hilfe** | explains all functions and keys |
| **Chart** | indices, commodities, euro, bitcoin and own symbols, 1 day to 2 years |
| **Wetter** | forecast of the German weather service for your location, sun and moon times, weather pictures |
| **Natur** | native animals, plants and fungi with photo, description, season and sounds |
| **Wiki** | search and read the German Wikipedia |
| **DICT** | dictionary (Wiktionary), German and English |
| **Übersetzen** | translate texts and words in 24 languages (MyMemory; the text is sent there) |
| **Tagesschau** | news, sections, regional news and programmes with text and video |
| **Kalender** | week, month, year; public holidays per federal state and own calendars (.ics) |
| **YouTube** | categories, search, channels and own subscriptions ¹ |
| **E-Mail** | read and delete the latest e-mails over IMAP, protected by a PIN |
| **WEB** | own links from `web.txt` as tiles, open in the installed browser |
| **SKY** | live starry sky above your location |
| **EARTH** | solar system in 3D with planets and moons |
| **MATH** | mathematics and physics to try out, with drawing and calculation steps |
| **CAR** | closures, warnings and road works on German motorways, with map |
| **MAPS** | map (OpenStreetMap) with search and routes by car, bicycle and on foot |
| **HAOS** | show and switch devices from Home Assistant ¹ |
| **Apps** | start the apps installed on the device |

¹ needs your own access key. Above the bar: power, settings and search.

### Also

- Settings: network drives, KODI Estuary colour schemes, font size of the whole app, internal player or VLC and much more.
- **Arrange the menu** and hide items (Einstellungen → "Menü links").
- **Screensavers** (Einstellungen → "Schoner"): more than 30, 24 of them rewritten in Java after XScreenSaver.
- **Printing** over the network (IPP/AirPrint) or to the clipboard for Note.
- **Save all / load all**: settings, keys, notes and lists in one password-encrypted file.

## Linux

- **AppImage 3.3.1:** the TV app built from the same source, with Java and mpv replacing Android classes and decoders. Newer sections of
  the Android version are not included there yet. Details (German): [linux-appimage/README.md](linux-appimage/README.md)
- **Older interface 1.0.x:** Java/Swing, playback with mpv or VLC. Details (German): [linux/README.md](linux/README.md)

![Linux](docs/linux.png)

## Building

- **Android TV:** Android SDK (build-tools 35, platform 35), JDK 17+. `cd android-tv && ANDROID_SDK=~/android-sdk ./build.sh`
  (no Gradle: aapt2 + javac + R8 + apksigner; creates your own signing key on first use, so such an APK cannot update the released one).
- **Linux AppImages 3.3.1:** check out `v3.3.1`, build Android TV first, then `cd linux-appimage && ./build.sh`.
- **Linux 1.0.x:** JDK 17+. `cd linux && ./build.sh` → `.deb` for amd64/arm64; AppImage: `packaging/mkappimage.sh`.

## Notes

The app uses publicly accessible data (film list of MediathekView/mediathekviewweb.de, websites and APIs of the broadcasters)
and free services such as iNaturalist, Wikipedia, OpenStreetMap, Deutscher Wetterdienst and MyMemory.
KINO: This product uses the TMDB API but is not endorsed or certified by TMDB.
It is not an official offer of the broadcasters or of MediathekView.

Developed with [Claude Code](https://claude.com/claude-code).

## Licence

MIT – see [LICENSE](LICENSE). Bundled libraries (`libs/`: AndroidX Media3, Guava, JSch, org.json, Jakarta/Java Mail …) and data
(`assets/licenses`, `assets/xscreensaver-lizenzen.txt`) are covered by their own licences.
