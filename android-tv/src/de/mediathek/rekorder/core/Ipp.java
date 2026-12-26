package de.mediathek.rekorder.core;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Drucken über IPP (RFC 8010/8011), das Protokoll von AirPrint, Mopria und CUPS. Google TV hat keinen eigenen Druckdienst, daher
 * spricht die App selbst mit dem Drucker. Reines Java, am PC testbar.
 */
public final class Ipp {
    private Ipp() {}

    public static final class Printer {
        public String name = "", host = "", path = "ipp/print";
        public int port = 631;

        /** Zum Merken: host:port/pfad|Name. */
        public String id() { return address() + "|" + name; }

        public String address() { return (host.contains(":") ? "[" + host + "]" : host) + ":" + port + "/" + path; }

        /** „192.168.0.42“, „ipp://host:631/printers/Name“ oder das Ergebnis von id(); null = ungültig. */
        public static Printer parse(String s) {
            Printer p = new Printer();
            int bar = s.indexOf('|');
            if (bar >= 0) { p.name = s.substring(bar + 1).trim(); s = s.substring(0, bar); }
            s = s.trim().replaceFirst("(?i)^(ipp|http)://", "");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\[[0-9a-fA-F:.%\\w]+\\]|[\\w.-]+)(?::(\\d{1,5}))?(?:/(\\S*))?").matcher(s);
            if (!m.matches()) return null;
            p.host = m.group(1).replaceAll("[\\[\\]]", "");
            if (m.group(2) != null) p.port = Integer.parseInt(m.group(2));
            if (m.group(3) != null && !m.group(3).isEmpty()) p.path = m.group(3);
            if (p.name.isEmpty()) p.name = p.host;
            return p.port > 0 && p.port < 65536 ? p : null;
        }
    }

    /** Fähigkeiten und Zustand eines Druckers. */
    public static final class Info {
        public String model = "";
        public boolean pdf, duplex, color, accepting = true, pages;
        /** 3 bereit, 4 druckt, 5 angehalten. */
        public int state;
    }

    public static final class Options {
        public int copies = 1;
        /** 1-basiert; 0 = alle Seiten. */
        public int from, to;
        public boolean duplex, gray;
    }

    private static final int PRINT_JOB = 2, GET_PRINTER = 0x0B;

    private static void attr(DataOutputStream o, int tag, String name, byte[] v) throws IOException {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        o.writeByte(tag);
        o.writeShort(n.length);
        o.write(n);
        o.writeShort(v.length);
        o.write(v);
    }

    private static void attr(DataOutputStream o, int tag, String name, String v) throws IOException { attr(o, tag, name, v.getBytes(StandardCharsets.UTF_8)); }

    private static byte[] i32(int... v) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(4 * v.length);
        for (int x : v) b.putInt(x);
        return b.array();
    }

    private static byte[] head(int op, Printer p) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(b);
        o.writeShort(0x0101); // IPP 1.1 verstehen alle
        o.writeShort(op);
        o.writeInt(1);
        o.writeByte(1);
        attr(o, 0x47, "attributes-charset", "utf-8");
        attr(o, 0x48, "attributes-natural-language", "de");
        attr(o, 0x45, "printer-uri", "ipp://" + p.address());
        attr(o, 0x42, "requesting-user-name", "Mediathek-Rekorder");
        return b.toByteArray();
    }

    /** Höchstens 255 Bytes, ohne ein UTF-8-Zeichen zu zerschneiden. */
    private static String shorten(String s) {
        while (s.getBytes(StandardCharsets.UTF_8).length > 200) s = s.substring(0, s.length() - 1);
        return s;
    }

    public static Info info(Printer p) throws Exception {
        Map<String, List<String>> a = call(p, head(GET_PRINTER, p), null);
        Info i = new Info();
        List<String> f = get(a, "document-format-supported"), s = get(a, "sides-supported"), m = get(a, "printer-make-and-model");
        i.pdf = f.contains("application/pdf");
        i.duplex = s.contains("two-sided-long-edge");
        i.color = get(a, "color-supported").contains("1");
        i.pages = get(a, "page-ranges-supported").contains("1");
        i.accepting = !get(a, "printer-is-accepting-jobs").contains("0");
        i.model = m.isEmpty() ? "" : m.get(0);
        List<String> st = get(a, "printer-state");
        i.state = st.isEmpty() ? 3 : Integer.parseInt(st.get(0));
        return i;
    }

    /** PDF drucken; Rückgabe = Auftragsnummer (0 = unbekannt). */
    public static int print(Printer p, File pdf, String title, Options op, Info can) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(b);
        o.write(head(PRINT_JOB, p));
        attr(o, 0x42, "job-name", shorten(title));
        attr(o, 0x49, "document-format", "application/pdf");
        o.writeByte(2); // Auftrags-Angaben
        if (op.copies > 1) attr(o, 0x21, "copies", i32(op.copies));
        if (op.from > 0) attr(o, 0x33, "page-ranges", i32(op.from, Math.max(op.from, op.to)));
        if (can.duplex) attr(o, 0x44, "sides", op.duplex ? "two-sided-long-edge" : "one-sided");
        if (can.color && op.gray) attr(o, 0x44, "print-color-mode", "monochrome");
        attr(o, 0x44, "media", "iso_a4_210x297mm");
        List<String> id = get(call(p, b.toByteArray(), pdf), "job-id");
        return id.isEmpty() ? 0 : Integer.parseInt(id.get(0));
    }

    private static List<String> get(Map<String, List<String>> m, String k) {
        List<String> l = m.get(k);
        return l == null ? new ArrayList<>() : l;
    }

    private static Map<String, List<String>> call(Printer p, byte[] req, File doc) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("http://" + p.address()).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(doc == null ? 15000 : 120000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Content-Type", "application/ipp");
            c.setRequestProperty("Accept-Encoding", "identity");
            c.setFixedLengthStreamingMode(req.length + 1L + (doc == null ? 0 : doc.length()));
            try (OutputStream o = c.getOutputStream()) {
                o.write(req);
                o.write(3); // Ende der Angaben, danach das Dokument
                if (doc != null) try (InputStream in = new FileInputStream(doc)) {
                    byte[] b = new byte[65536];
                    for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                }
            }
            int code = c.getResponseCode();
            if (code == 401 || code == 403) throw new FatalException("Der Drucker verlangt eine Anmeldung bzw. erlaubt diesem Gerät das Drucken nicht");
            if (code == 404) throw new FatalException("Drucker-Adresse gibt es nicht: " + p.address());
            if (code == 426) throw new FatalException("Der Drucker nimmt nur verschlüsselte Aufträge an");
            if (code != 200) throw new IOException("Drucker antwortet mit HTTP " + code);
            try (InputStream in = c.getInputStream()) { return answer(Http.readAll(in, 4 * 1024 * 1024)); }
        } finally {
            c.disconnect();
        }
    }

    /** Antwort zerlegen: Name → Werte (Zahlen, Ja/Nein als 1/0 und Texte). */
    static Map<String, List<String>> answer(byte[] b) throws IOException, FatalException {
        Map<String, List<String>> r = new LinkedHashMap<>();
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(b));
        try {
            in.readShort();
            int status = in.readUnsignedShort();
            in.readInt();
            String name = "";
            for (int tag; (tag = in.readUnsignedByte()) != 3; ) {
                if (tag < 0x10) continue; // Beginn einer Gruppe
                byte[] n = new byte[in.readUnsignedShort()];
                in.readFully(n);
                byte[] v = new byte[in.readUnsignedShort()];
                in.readFully(v);
                if (n.length > 0) { name = new String(n, StandardCharsets.UTF_8); }
                String t = (tag == 0x21 || tag == 0x23) && v.length == 4 ? String.valueOf(java.nio.ByteBuffer.wrap(v).getInt())
                        : tag == 0x22 && v.length == 1 ? String.valueOf(v[0]) : new String(v, StandardCharsets.UTF_8);
                r.computeIfAbsent(name, k -> new ArrayList<>()).add(t);
            }
            if (status >= 0x100) throw new FatalException(error(status, get(r, "status-message")));
            return r;
        } catch (java.io.EOFException e) {
            throw new IOException("Unverständliche Antwort – ist das ein IPP-Drucker?");
        }
    }

    private static String error(int s, List<String> m) {
        String d = m.isEmpty() ? "" : " (" + m.get(0) + ")";
        switch (s) {
            case 0x0401: case 0x0402: case 0x0403: return "Der Drucker erlaubt diesem Gerät das Drucken nicht" + d;
            case 0x0406: return "Drucker-Adresse gibt es nicht" + d;
            case 0x040A: return "Der Drucker versteht das PDF-Format nicht" + d;
            case 0x0506: return "Der Drucker nimmt zurzeit keine Aufträge an" + d;
            case 0x0507: return "Der Drucker ist beschäftigt, bitte später noch einmal" + d;
            default: return "Der Drucker lehnt den Auftrag ab: " + String.format(Locale.ROOT, "0x%04x", s) + d;
        }
    }
}
