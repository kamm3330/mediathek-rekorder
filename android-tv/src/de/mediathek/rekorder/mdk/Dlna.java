package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * DLNA/UPnP: Medienserver per SSDP finden und deren Inhaltsverzeichnis (ContentDirectory:Browse) als Menü.
 * Ohne Android-Klassen, damit am PC testbar; Bilder öffnet die Oberfläche über {@link #images}.
 */
public final class Dlna {
    private Dlna() {}

    /** Bilder eines Ordners im Vollbild zeigen (setzt die Oberfläche); start = gewähltes Bild. */
    public interface Images { void show(List<String> titles, List<String> urls, int start); }

    public static volatile Images images;

    /** Ein gefundenes Gerät. */
    public static final class Device {
        public String location, name = "", maker = "", model = "", host = "", icon, control;
        public boolean server, renderer;
    }

    private static final String CD = "urn:schemas-upnp-org:service:ContentDirectory:1";

    /** Hauptmenü: Medienserver (öffnen) und Wiedergabegeräte (nur Hinweis). */
    public static List<de.mediathek.rekorder.mdk.Node> root() throws Exception {
        List<Device> all = discover(3000);
        List<de.mediathek.rekorder.mdk.Node> r = new ArrayList<>();
        for (Device d : all) {
            if (!d.server || d.control == null) continue;
            String info = "Medienserver · " + d.host + (d.maker.isEmpty() && d.model.isEmpty() ? "" : "\n" + (d.maker + " " + d.model).trim());
            r.add(de.mediathek.rekorder.mdk.Node.folder(d.name, info, () -> browse(d, "0")).img(d.icon));
        }
        for (Device d : all) {
            if (!d.renderer || d.server) continue;
            r.add(de.mediathek.rekorder.mdk.Node.note(d.name, "Wiedergabegerät (Renderer) · " + d.host
                    + (d.maker.isEmpty() && d.model.isEmpty() ? "" : "\n" + (d.maker + " " + d.model).trim())
                    + "\nKann nur abspielen, hat keine eigenen Medien zum Durchsuchen.").img(d.icon));
        }
        if (r.isEmpty()) r.add(de.mediathek.rekorder.mdk.Node.note("Keine DLNA-Geräte gefunden",
                "Im Netz hat in 3 Sekunden kein Medienserver geantwortet. Zum erneuten Suchen den Bereich verlassen und wieder öffnen."));
        return r;
    }

    /** SSDP-Suche; Geräte nach Beschreibungs-Adresse zusammengefasst, Server zuerst nach Name. */
    public static List<Device> discover(int ms) throws Exception {
        Map<String, Device> found = new LinkedHashMap<>();
        String[] targets = {"urn:schemas-upnp-org:device:MediaServer:1", "urn:schemas-upnp-org:device:MediaRenderer:1", CD};
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(300);
            InetAddress group = InetAddress.getByName("239.255.255.250");
            for (int round = 0; round < 2; round++) { // UDP kann verloren gehen
                for (String st : targets) {
                    byte[] m = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: " + st + "\r\n\r\n")
                            .getBytes(StandardCharsets.US_ASCII);
                    s.send(new DatagramPacket(m, m.length, group, 1900));
                }
                if (round == 0) Thread.sleep(150);
            }
            long end = System.currentTimeMillis() + ms;
            byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    s.receive(p);
                } catch (SocketTimeoutException e) {
                    continue;
                }
                String loc = null, st = "";
                for (String line : new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).split("\r?\n")) {
                    int c = line.indexOf(':');
                    if (c <= 0) continue;
                    String k = line.substring(0, c).trim().toUpperCase(Locale.ROOT), v = line.substring(c + 1).trim();
                    if (k.equals("LOCATION")) loc = v;
                    else if (k.equals("ST")) st = v;
                }
                if (loc == null) continue;
                Device d = found.get(loc);
                if (d == null) {
                    d = new Device();
                    d.location = loc;
                    d.host = p.getAddress().getHostAddress();
                    found.put(loc, d);
                }
                if (st.contains("MediaServer") || st.contains("ContentDirectory")) d.server = true;
                if (st.contains("MediaRenderer")) d.renderer = true;
            }
        }
        List<Device> out = new ArrayList<>();
        List<Thread> ts = new ArrayList<>();
        for (Device d : found.values()) {
            Thread t = new Thread(() -> {
                try {
                    describe(d);
                } catch (Exception ignored) { /* Gerät ohne lesbare Beschreibung: weglassen */ }
            });
            ts.add(t);
            t.start();
        }
        for (Thread t : ts) t.join(5000);
        for (Device d : found.values()) if (!d.name.isEmpty()) out.add(d);
        out.sort((x, y) -> x.server != y.server ? (x.server ? -1 : 1) : x.name.compareToIgnoreCase(y.name));
        return out;
    }

    /** Gerätebeschreibung laden: Name, Hersteller, Symbol, ContentDirectory-Steueradresse. */
    static void describe(Device d) throws Exception {
        Document doc = parse(get(d.location));
        Element dev = first(doc.getDocumentElement(), "device");
        if (dev == null) return;
        String base = text(doc.getDocumentElement(), "URLBase");
        if (base.isEmpty()) base = d.location;
        d.name = text(dev, "friendlyName");
        d.maker = text(dev, "manufacturer");
        d.model = text(dev, "modelName");
        String type = text(dev, "deviceType");
        if (type.contains("MediaServer")) d.server = true;
        if (type.contains("MediaRenderer")) d.renderer = true;
        NodeList svcs = doc.getElementsByTagNameNS("*", "service");
        for (int i = 0; i < svcs.getLength(); i++) {
            Element s = (Element) svcs.item(i);
            if (text(s, "serviceType").startsWith("urn:schemas-upnp-org:service:ContentDirectory:")) {
                d.control = resolve(base, text(s, "controlURL"));
                d.server = true;
                break;
            }
        }
        NodeList icons = dev.getElementsByTagNameNS("*", "icon");
        int best = -1;
        for (int i = 0; i < icons.getLength(); i++) {
            Element ic = (Element) icons.item(i);
            String url = text(ic, "url");
            if (url.isEmpty()) continue;
            int w = num(text(ic, "width"));
            int score = w + (text(ic, "mimetype").contains("png") ? 1000 : 0);
            if (score > best) {
                best = score;
                d.icon = resolve(base, url);
            }
        }
    }

    /** Einträge eines Ordners (objectId; "0" = oberste Ebene), seitenweise abgerufen, höchstens 3000. */
    public static List<de.mediathek.rekorder.mdk.Node> browse(Device d, String id) throws Exception {
        List<de.mediathek.rekorder.mdk.Node> r = new ArrayList<>();
        List<String> picTitles = new ArrayList<>(), picUrls = new ArrayList<>();
        int start = 0, total = Integer.MAX_VALUE;
        while (start < total && start < 3000) {
            Document res = parse(soap(d.control, "Browse", "<ObjectID>" + esc(id) + "</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>"
                    + "<Filter>*</Filter><StartingIndex>" + start + "</StartingIndex><RequestedCount>200</RequestedCount><SortCriteria></SortCriteria>"));
            String didl = text(res.getDocumentElement(), "Result");
            int returned = num(text(res.getDocumentElement(), "NumberReturned"));
            int tm = num(text(res.getDocumentElement(), "TotalMatches"));
            if (tm > 0) total = tm;
            if (didl.isEmpty()) break;
            Element root = parse(didl.getBytes(StandardCharsets.UTF_8)).getDocumentElement();
            int n = 0;
            for (Node c = root.getFirstChild(); c != null; c = c.getNextSibling()) {
                if (!(c instanceof Element)) continue;
                n++;
                Element e = (Element) c;
                String name = e.getLocalName() != null ? e.getLocalName() : e.getNodeName();
                String title = text(e, "title");
                String art = text(e, "albumArtURI");
                if (name.endsWith("container")) {
                    String cid = e.getAttribute("id");
                    int cc = num(e.getAttribute("childCount"));
                    r.add(de.mediathek.rekorder.mdk.Node.folder(title, e.hasAttribute("childCount") ? cc + " Einträge" : "Ordner",
                            () -> browse(d, cid)).img(art.isEmpty() ? null : art));
                } else if (name.endsWith("item")) {
                    item(r, e, title, art, picTitles, picUrls);
                }
            }
            if (n == 0 || returned == 0) break;
            start += returned;
            if (tm == 0 && returned < 200) break; // Server ohne Gesamtzahl
        }
        if (r.isEmpty()) r.add(de.mediathek.rekorder.mdk.Node.note("(leer)", "Dieser Ordner enthält nichts."));
        return r;
    }

    private static void item(List<de.mediathek.rekorder.mdk.Node> r, Element e, String title, String art,
                             List<String> picTitles, List<String> picUrls) {
        String cls = text(e, "class");
        NodeList rs = e.getElementsByTagNameNS("*", "res");
        String thumb = null; // Vorschaubild unter den Quellen (Serviio u. a. liefern kein albumArtURI)
        for (int i = 0; i < rs.getLength(); i++) {
            Element x = (Element) rs.item(i);
            String pi = x.getAttribute("protocolInfo");
            if (pi.startsWith("http-get") && pi.contains(":image/") && (pi.contains("_TN") || pi.contains("_SM") || !cls.contains("image"))) {
                thumb = x.getTextContent().trim();
                break;
            }
        }
        if (art.isEmpty() && thumb != null) art = thumb;
        Element res = null; // erste http-Quelle, die kein Vorschaubild ist; bei Video/Audio bevorzugt eine mit Dauer
        for (int i = 0; i < rs.getLength(); i++) {
            Element x = (Element) rs.item(i);
            String pi = x.getAttribute("protocolInfo");
            if (!pi.isEmpty() && !pi.startsWith("http-get")) continue;
            if (pi.contains("_TN") || pi.contains("JPEG_SM") || pi.contains("PNG_SM")) continue;
            if (pi.contains(":image/") && !cls.contains("image")) continue; // Cover eines Films/Lieds
            if (res == null || (!res.hasAttribute("duration") && x.hasAttribute("duration"))) res = x;
        }
        if (res == null && rs.getLength() > 0) res = (Element) rs.item(0);
        if (res == null) return;
        String url = res.getTextContent().trim();
        if (url.isEmpty()) return;
        StringBuilder info = new StringBuilder();
        String dur = res.getAttribute("duration");
        long sec = seconds(dur);
        if (sec > 0) info.append(sec >= 3600 ? String.format(Locale.GERMAN, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)
                : String.format(Locale.GERMAN, "%d:%02d", sec / 60, sec % 60));
        long size = parseLong(res.getAttribute("size"));
        if (size > 0) append(info, size >= 1 << 30 ? String.format(Locale.GERMAN, "%.1f GB", size / 1073741824.0)
                : String.format(Locale.GERMAN, "%.0f MB", Math.max(1, size / 1048576.0)));
        append(info, res.getAttribute("resolution"));
        String date = text(e, "date");
        if (date.length() >= 10) append(info, date.substring(8, 10) + "." + date.substring(5, 7) + "." + date.substring(0, 4));
        String artist = text(e, "artist");
        if (artist.isEmpty()) artist = text(e, "creator");
        String album = text(e, "album");
        StringBuilder more = new StringBuilder();
        if (!artist.isEmpty()) more.append(artist);
        if (!album.isEmpty()) more.append(more.length() > 0 ? " – " : "").append(album);
        String desc = text(e, "longDescription");
        if (desc.isEmpty()) desc = text(e, "description");
        String full = info + (more.length() > 0 ? "\n" + more : "") + (desc.isEmpty() ? "" : "\n\n" + desc);

        Film f = new Film();
        f.channel = "DLNA";
        f.topic = album;
        f.title = title;
        f.description = desc;
        f.urlHd = "";
        f.urlStd = url;
        f.urlLow = "";
        f.duration = sec;
        f.size = Math.max(0, size);
        if (cls.contains("audioItem")) {
            r.add(de.mediathek.rekorder.mdk.Node.audio(title, full, f).img(art.isEmpty() ? null : art));
        } else if (cls.contains("imageItem")) {
            int idx = picUrls.size();
            picTitles.add(title);
            picUrls.add(url);
            r.add(de.mediathek.rekorder.mdk.Node.action(title, full, () -> {
                Images im = images;
                if (im != null) im.show(picTitles, picUrls, idx);
                return false;
            }).img(art.isEmpty() ? url : art));
        } else {
            r.add(de.mediathek.rekorder.mdk.Node.video(title, full, () -> f).img(art.isEmpty() ? null : art));
        }
    }

    // --- SOAP / HTTP / XML ---

    static byte[] soap(String control, String action, String args) throws Exception {
        String body = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">"
                + "<s:Body><u:" + action + " xmlns:u=\"" + CD + "\">" + args + "</u:" + action + "></s:Body></s:Envelope>";
        HttpURLConnection c = (HttpURLConnection) new URL(control).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(20000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
        c.setRequestProperty("SOAPACTION", "\"" + CD + "#" + action + "\"");
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(b.length);
        try (OutputStream o = c.getOutputStream()) {
            o.write(b);
        }
        int code = c.getResponseCode();
        try (InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream()) {
            byte[] r = in == null ? new byte[0] : readAll(in);
            if (code >= 400) throw new java.io.IOException("Server meldet HTTP " + code + " beim Durchsuchen");
            return r;
        } finally {
            c.disconnect();
        }
    }

    static byte[] get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            return readAll(in);
        } finally {
            c.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0; ) {
            o.write(b, 0, n);
            if (o.size() > 20 << 20) throw new java.io.IOException("Antwort zu groß");
        }
        return o.toByteArray();
    }

    static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        try {
            f.setExpandEntityReferences(false);
        } catch (Exception ignored) { }
        DocumentBuilder b = f.newDocumentBuilder();
        return b.parse(new ByteArrayInputStream(xml));
    }

    private static Element first(Element in, String local) {
        NodeList l = in.getElementsByTagNameNS("*", local);
        return l.getLength() == 0 ? null : (Element) l.item(0);
    }

    /** Text des ersten Kind-Elements mit diesem lokalen Namen (irgendeine Tiefe), sonst "". */
    private static String text(Element in, String local) {
        Element e = first(in, local);
        return e == null ? "" : e.getTextContent().trim();
    }

    private static String resolve(String base, String ref) {
        try {
            return new URL(new URL(base), ref).toString();
        } catch (Exception e) {
            return ref;
        }
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    /** "H:MM:SS(.fff)" in Sekunden. */
    static long seconds(String d) {
        if (d == null || d.isEmpty()) return 0;
        String[] p = d.split("[.]")[0].split(":");
        long s = 0;
        try {
            for (String x : p) s = s * 60 + Long.parseLong(x.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
        return s;
    }

    private static void append(StringBuilder b, String s) {
        if (s == null || s.isEmpty()) return;
        if (b.length() > 0) b.append(" · ");
        b.append(s);
    }
}
