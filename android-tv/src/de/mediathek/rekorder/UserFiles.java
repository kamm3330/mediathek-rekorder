package de.mediathek.rekorder;

import android.content.Context;

import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.Store;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Radio.txt, RSS.txt und Podcasts.opml liegen wie Merkliste.txt/Suchverlauf.txt im Ordner config des Aufnahme-Ordners (NETZ bzw. LOKAL)
 * und lassen sich am PC bearbeiten. Fehlt eine Datei, legt die App sie mit Beispielen an. Eine Kopie auf dem Gerät
 * dient als Ersatz, wenn der Ordner nicht erreichbar ist.
 */
final class UserFiles {
    private UserFiles() {}

    /** Ergebnis: Inhalt und Herkunft (für die Statuszeile). */
    static final class Text {
        String text, where;
    }

    /** Im Hintergrund aufrufen. */
    static Text read(Context c, String name) {
        Text r = new Text();
        File copy = new File(c.getFilesDir(), name);
        if (Prefs.targetReady(c)) {
            try (Store s = Prefs.configStore(c).open()) {
                if (s.mtime(name) < 0) {
                    try (OutputStream o = s.write(name, 0)) { o.write(defaults(name).getBytes(StandardCharsets.UTF_8)); }
                }
                try (InputStream in = s.read(name, 0)) {
                    r.text = new String(Http.readAll(in, 4 * 1024 * 1024), StandardCharsets.UTF_8);
                }
                r.where = s.where().replaceAll("/+$", "") + "/" + name;
                try (OutputStream o = new java.io.FileOutputStream(copy)) { o.write(r.text.getBytes(StandardCharsets.UTF_8)); }
                return r;
            } catch (Exception e) {
                r.where = "Kopie auf dem Gerät (" + name + " nicht lesbar: " + Sftp.explain(e) + ")";
            }
        } else {
            r.where = "Beispiele (Netzlaufwerk noch nicht eingerichtet)";
        }
        try (InputStream in = new java.io.FileInputStream(copy)) {
            r.text = new String(Http.readAll(in, 4 * 1024 * 1024), StandardCharsets.UTF_8);
        } catch (Exception e) {
            r.text = defaults(name);
        }
        return r;
    }

    /** Vorhandene Datei aus dem Ordner config lesen (nichts anlegen); mit Kopie auf dem Gerät als Ersatz. */
    static String readExisting(Context c, String name) throws Exception {
        File copy = new File(c.getFilesDir(), "datei_" + Integer.toHexString(name.hashCode()));
        try (Store s = Prefs.configStore(c).open(); InputStream in = s.read(name, 0)) {
            byte[] b = Http.readAll(in, 8 * 1024 * 1024);
            try (OutputStream o = new java.io.FileOutputStream(copy)) { o.write(b); }
            return new String(b, StandardCharsets.UTF_8);
        } catch (Exception e) {
            if (!copy.isFile()) throw e;
            try (InputStream in = new java.io.FileInputStream(copy)) {
                return new String(Http.readAll(in, 8 * 1024 * 1024), StandardCharsets.UTF_8);
            }
        }
    }

    static String defaults(String name) {
        switch (name) {
            case WebPanel.FILE:
                return "# Webseiten für „WEB“ – Mediathek Rekorder\n"
                        + "# Eine Zeile pro Seite:  Name=Adresse\n"
                        + "# Optional mit eigenem Symbol (PNG/JPG):  Name=Adresse | Symbol-Adresse\n"
                        + "# OK öffnet die Seite im Browser des Geräts.\n\n"
                        + "Tagesschau=https://www.tagesschau.de/\n"
                        + "heise online=https://www.heise.de/\n"
                        + "Wikipedia=https://de.wikipedia.org/\n"
                        + "ARD Mediathek=https://www.ardmediathek.de/\n"
                        + "ZDF=https://www.zdf.de/\n";
            case CalendarPanel.FILE:
                return "# Weitere Kalender für „Kalender“ – Mediathek Rekorder\n"
                        + "# Eine Zeile pro Kalender (iCalendar/.ics):  Name=Adresse  oder  Name=Datei.ics\n"
                        + "# Dateien (z. B. der Müllkalender der Gemeinde) einfach in diesen Ordner kopieren.\n"
                        + "# Optional mit Farbe:  Name=Adresse | orange\n"
                        + "# Farben: rot, orange, gelb, grün, türkis, blau, lila, rosa, braun, grau oder #RRGGBB\n"
                        + "# Beispiele (ohne # am Zeilenanfang verwenden):\n"
                        + "# Mülltonnen=muell.ics | orange\n"
                        + "# Familie=https://beispiel.de/kalender.ics | grün\n";
            case Feeds.RADIO_FILE:
                return "# Radiosender für „Radio“ – Mediathek Rekorder\n"
                        + "# Eine Zeile pro Sender:  Name=Stream-Adresse\n"
                        + "# Optional mit eigenem Logo:  Name=Stream-Adresse | Logo-Adresse\n"
                        + "# Ohne Logo-Angabe sucht die App das Logo bei radio-browser.info.\n\n"
                        + "hr1=https://dispatcher.rndfnk.com/hr/hr1/live/mp3/high\n"
                        + "hr2-kultur=https://dispatcher.rndfnk.com/hr/hr2/live/mp3/high\n"
                        + "hr3=https://dispatcher.rndfnk.com/hr/hr3/live/mp3/high\n"
                        + "hr-iNFO=https://dispatcher.rndfnk.com/hr/hrinfo/live/mp3/high\n"
                        + "HIT RADIO FFH=http://mp3.ffh.de/radioffh/hqlivestream.mp3\n"
                        + "Deutschlandfunk=https://st01.sslstream.dlf.de/dlf/01/128/mp3/stream.mp3?aggregator=web\n"
                        + "Deutschlandfunk Kultur=https://st02.sslstream.dlf.de/dlf/02/128/mp3/stream.mp3?aggregator=web\n"
                        + "SWR3=https://liveradio.swr.de/sw282p3/swr3/play.mp3\n"
                        + "Bayern 3=https://dispatcher.rndfnk.com/br/br3/live/mp3/mid\n"
                        + "BR-Klassik=https://dispatcher.rndfnk.com/br/brklassik/live/mp3/high\n"
                        + "NDR 2=https://icecast.ndr.de/ndr/ndr2/niedersachsen/mp3/128/stream.mp3\n"
                        + "Klassik Radio=https://live.streams.klassikradio.de/klassikradio-deutschland/stream/mp3\n";
            case Feeds.RSS_FILE:
                return "# RSS-Feeds für „RSS-Feed“ – Mediathek Rekorder\n"
                        + "# Eine Zeile pro Feed:  FeedName=Adresse (RSS oder Atom)\n\n"
                        + "tagesschau=https://www.tagesschau.de/index~rss2.xml\n"
                        + "hessenschau=https://www.hessenschau.de/index.rss\n"
                        + "heise online=https://www.heise.de/rss/heise-atom.xml\n"
                        + "SPIEGEL Schlagzeilen=https://www.spiegel.de/schlagzeilen/index.rss\n";
            case Feeds.PODCAST_FILE:
                return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<!-- Podcasts für „Podcast“ – Mediathek Rekorder. OPML aus jeder Podcast-App kann diese Datei ersetzen. -->\n"
                        + "<opml version=\"2.0\">\n  <head><title>Podcasts</title></head>\n  <body>\n"
                        + "    <outline type=\"rss\" text=\"tagesschau in 100 Sekunden\" xmlUrl=\"https://www.tagesschau.de/multimedia/sendung/tagesschau_in_100_sekunden/podcast-ts100-audio-100~podcast.xml\"/>\n"
                        + "    <outline type=\"rss\" text=\"Hintergrund (Deutschlandfunk)\" xmlUrl=\"https://www.deutschlandfunk.de/hintergrund-102.xml\"/>\n"
                        + "    <outline type=\"rss\" text=\"radioWissen (BR)\" xmlUrl=\"https://feeds.br.de/radiowissen/feed.xml\"/>\n"
                        + "    <outline type=\"rss\" text=\"11KM Stories (NDR)\" xmlUrl=\"https://www.ndr.de/nachrichten/info/podcast4684.xml\"/>\n"
                        + "  </body>\n</opml>\n";
            default:
                return "";
        }
    }
}
