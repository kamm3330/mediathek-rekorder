package de.mediathek.rekorder.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Text aus Office-Dokumenten (ohne Android, am PC testbar): Word (docx), Excel (xlsx), PowerPoint (pptx),
 * OpenDocument (odt, ods, odp), dazu txt/csv/md. Formatierung geht verloren, Absätze, Tabellenzeilen und Folien bleiben.
 * Alte Binärformate (doc, xls, ppt) werden nicht unterstützt.
 */
public final class OfficeText {
    private OfficeText() {}

    /** Kann diese Datei (an der Endung erkannt) als Text gezeigt werden? */
    public static boolean supported(String name) {
        String e = ext(name);
        return e.matches("docx|docm|xlsx|xlsm|pptx|pptm|odt|ods|odp|txt|csv|md|log|xml|json|html|htm");
    }

    /** Altes Office-Format, das nicht gelesen werden kann. */
    public static boolean legacy(String name) { return ext(name).matches("doc|xls|ppt|rtf"); }

    public static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    public static String read(File f, String name) throws IOException {
        String e = ext(name);
        if (e.matches("txt|csv|md|log|xml|json")) return plain(Files.readAllBytes(f.toPath()));
        if (e.matches("html|htm")) return xmlText(plain(Files.readAllBytes(f.toPath())), "p|div|br|tr|li|h[1-6]", "td|th");
        try (ZipFile z = new ZipFile(f)) {
            switch (e) {
                case "docx": case "docm": return docx(z);
                case "xlsx": case "xlsm": return xlsx(z);
                case "pptx": case "pptm": return pptx(z);
                case "odt": case "ods": case "odp": return odf(z, e);
                default: throw new IOException("Dateiart ." + e + " wird nicht unterstützt");
            }
        } catch (java.util.zip.ZipException x) {
            throw new IOException("Datei ist beschädigt oder kein " + e + "-Dokument");
        }
    }

    // ------------------------------------------------------------------ Formate

    private static String docx(ZipFile z) throws IOException {
        String x = entry(z, "word/document.xml");
        if (x == null) throw new IOException("Kein Word-Dokument");
        // Tabulatoren und Zeilenumbrüche innerhalb eines Absatzes
        x = x.replaceAll("<w:tab/>", "<w:t>\t</w:t>").replaceAll("<w:br[^>]*/>", "<w:t>\n</w:t>");
        StringBuilder b = new StringBuilder();
        Matcher p = Pattern.compile("<w:tc>|<w:tc .*?>|</w:tc>|</w:tr>|<w:p[ >].*?</w:p>|<w:p/>", Pattern.DOTALL).matcher(x);
        Pattern run = Pattern.compile("<w:t(?: [^>]*)?>(.*?)</w:t>", Pattern.DOTALL);
        int cell = 0;
        while (p.find()) {
            String g = p.group();
            if (g.startsWith("<w:tc")) { cell++; continue; }
            if (g.equals("</w:tc>")) { cell = Math.max(0, cell - 1); continue; }
            if (g.equals("</w:tr>")) { b.append('\n'); continue; }
            Matcher t = run.matcher(g);
            while (t.find()) b.append(unescape(t.group(1)));
            b.append(cell > 0 ? "  |  " : "\n");
        }
        return tidy(b.toString());
    }

    private static String xlsx(ZipFile z) throws IOException {
        List<String> shared = new ArrayList<>();
        String ss = entry(z, "xl/sharedStrings.xml");
        if (ss != null) {
            Matcher si = Pattern.compile("<si>(.*?)</si>", Pattern.DOTALL).matcher(ss);
            while (si.find()) {
                StringBuilder v = new StringBuilder();
                Matcher t = Pattern.compile("<t(?: [^>]*)?>(.*?)</t>", Pattern.DOTALL).matcher(si.group(1));
                while (t.find()) v.append(unescape(t.group(1)));
                shared.add(v.toString());
            }
        }
        // Blattnamen in der Reihenfolge der Arbeitsmappe
        Map<String, String> relTarget = new HashMap<>();
        String rels = entry(z, "xl/_rels/workbook.xml.rels");
        if (rels != null) {
            Matcher r = Pattern.compile("<Relationship [^>]*>").matcher(rels);
            while (r.find()) relTarget.put(attr(r.group(), "Id"), attr(r.group(), "Target"));
        }
        List<String[]> sheets = new ArrayList<>();
        String wb = entry(z, "xl/workbook.xml");
        if (wb != null) {
            Matcher s = Pattern.compile("<sheet [^>]*>").matcher(wb);
            while (s.find()) {
                String target = relTarget.get(attr(s.group(), "r:id"));
                if (target == null) continue;
                target = target.startsWith("/") ? target.substring(1) : "xl/" + target;
                sheets.add(new String[]{unescape(attr(s.group(), "name")), target});
            }
        }
        if (sheets.isEmpty()) {
            for (int i = 1; z.getEntry("xl/worksheets/sheet" + i + ".xml") != null; i++)
                sheets.add(new String[]{"Blatt " + i, "xl/worksheets/sheet" + i + ".xml"});
        }
        StringBuilder b = new StringBuilder();
        for (String[] sh : sheets) {
            String x = entry(z, sh[1]);
            if (x == null) continue;
            if (sheets.size() > 1 || b.length() > 0) b.append("■ ").append(sh[0]).append("\n\n");
            Matcher row = Pattern.compile("<row[^>]*>(.*?)</row>", Pattern.DOTALL).matcher(x);
            while (row.find()) {
                List<String> cells = new ArrayList<>();
                Matcher c = Pattern.compile("<c ([^>]*?)(?:/>|>(.*?)</c>)", Pattern.DOTALL).matcher(row.group(1));
                int lastCol = -1;
                while (c.find()) {
                    String attrs = c.group(1), body = c.group(2) == null ? "" : c.group(2);
                    int col = column(attr("<c " + attrs + ">", "r"));
                    if (col >= 0) while (lastCol + 1 < col) { cells.add(""); lastCol++; }
                    lastCol = col >= 0 ? col : lastCol + 1;
                    String type = attr("<c " + attrs + ">", "t");
                    String v = "";
                    Matcher vm = Pattern.compile("<v>(.*?)</v>", Pattern.DOTALL).matcher(body);
                    if (type.equals("inlineStr")) {
                        Matcher t = Pattern.compile("<t(?: [^>]*)?>(.*?)</t>", Pattern.DOTALL).matcher(body);
                        StringBuilder in = new StringBuilder();
                        while (t.find()) in.append(unescape(t.group(1)));
                        v = in.toString();
                    } else if (vm.find()) {
                        v = unescape(vm.group(1));
                        if (type.equals("s")) {
                            try { v = shared.get(Integer.parseInt(v.trim())); } catch (RuntimeException e) { v = ""; }
                        } else if (type.equals("b")) {
                            v = v.equals("1") ? "WAHR" : "FALSCH";
                        } else if (!type.equals("str")) {
                            v = number(v);
                        }
                    }
                    cells.add(v);
                }
                while (!cells.isEmpty() && cells.get(cells.size() - 1).isEmpty()) cells.remove(cells.size() - 1);
                if (cells.isEmpty()) continue;
                b.append(String.join("  |  ", cells)).append('\n');
            }
            b.append('\n');
        }
        return tidy(b.toString());
    }

    private static String pptx(ZipFile z) throws IOException {
        TreeMap<Integer, String> slides = new TreeMap<>();
        for (java.util.Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
            String n = e.nextElement().getName();
            Matcher m = Pattern.compile("ppt/slides/slide(\\d+)\\.xml").matcher(n);
            if (m.matches()) slides.put(Integer.parseInt(m.group(1)), n);
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Integer, String> s : slides.entrySet()) {
            String x = entry(z, s.getValue());
            if (x == null) continue;
            b.append("■ Folie ").append(s.getKey()).append("\n\n");
            Matcher p = Pattern.compile("<a:p>.*?</a:p>|<a:p .*?</a:p>", Pattern.DOTALL).matcher(x);
            while (p.find()) {
                StringBuilder line = new StringBuilder();
                Matcher t = Pattern.compile("<a:t>(.*?)</a:t>", Pattern.DOTALL).matcher(p.group());
                while (t.find()) line.append(unescape(t.group(1)));
                if (line.length() > 0) b.append(line).append('\n');
            }
            b.append('\n');
        }
        return tidy(b.toString());
    }

    private static String odf(ZipFile z, String e) throws IOException {
        String x = entry(z, "content.xml");
        if (x == null) throw new IOException("Kein OpenDocument");
        x = x.replaceAll("(?s)<office:annotation[ >].*?</office:annotation>", "").replaceAll("<text:tab/>", "\t").replaceAll("<text:line-break/>", "\n")
                .replaceAll("<text:s text:c=\"(\\d+)\"/>", " ").replaceAll("<text:s/>", " ");
        if (e.equals("odp")) {
            StringBuilder b = new StringBuilder();
            Matcher page = Pattern.compile("<draw:page [^>]*>(.*?)</draw:page>", Pattern.DOTALL).matcher(x);
            int n = 0;
            while (page.find()) {
                b.append("■ Folie ").append(++n).append("\n\n").append(xmlText(page.group(1), "text:p|text:h", "")).append("\n\n");
            }
            return tidy(b.toString());
        }
        if (e.equals("ods")) {
            StringBuilder b = new StringBuilder();
            Matcher table = Pattern.compile("<table:table ([^>]*)>(.*?)</table:table>", Pattern.DOTALL).matcher(x);
            while (table.find()) {
                b.append("■ ").append(unescape(attr("<t " + table.group(1) + ">", "table:name"))).append("\n\n");
                Matcher row = Pattern.compile("<table:table-row[^>]*>(.*?)</table:table-row>", Pattern.DOTALL).matcher(table.group(2));
                while (row.find()) {
                    List<String> cells = new ArrayList<>();
                    Matcher c = Pattern.compile("<table:table-cell([^>]*?)(?:/>|>(.*?)</table:table-cell>)", Pattern.DOTALL).matcher(row.group(1));
                    while (c.find()) {
                        String rep = attr("<c " + c.group(1) + ">", "table:number-columns-repeated");
                        String v = c.group(2) == null ? "" : xmlText(c.group(2), "text:p", "").trim();
                        int times = 1;
                        try { times = Math.min(50, Integer.parseInt(rep)); } catch (NumberFormatException ignored) { }
                        for (int i = 0; i < times; i++) cells.add(v);
                    }
                    while (!cells.isEmpty() && cells.get(cells.size() - 1).isEmpty()) cells.remove(cells.size() - 1);
                    if (!cells.isEmpty()) b.append(String.join("  |  ", cells)).append('\n');
                }
                b.append('\n');
            }
            return tidy(b.toString());
        }
        int body = x.indexOf("<office:text");
        return tidy(xmlText(body >= 0 ? x.substring(body) : x, "text:p|text:h|table:table-row", "table:table-cell"));
    }

    // ------------------------------------------------------------------ Hilfen

    /** Tags entfernen; Ende der Block-Tags = Zeilenumbruch, Ende der Zellen-Tags = Trenner. */
    static String xmlText(String x, String blocks, String cells) {
        String s = x.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "");
        s = s.replaceAll("(?i)</(" + blocks + ")>|<br\\s*/?>", "\n");
        if (!cells.isEmpty()) s = s.replaceAll("(?i)</(" + cells + ")>", "  |  ");
        s = s.replaceAll("<[^>]*>", "");
        return unescape(s);
    }

    private static String entry(ZipFile z, String name) throws IOException {
        ZipEntry e = z.getEntry(name);
        if (e == null) return null;
        try (InputStream in = z.getInputStream(e)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) {
                o.write(buf, 0, n);
                if (o.size() > 64 * 1024 * 1024) throw new IOException("Dokument ist zu groß");
            }
            return o.toString("UTF-8");
        }
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\s" + Pattern.quote(name) + "=\"([^\"]*)\"").matcher(tag);
        return m.find() ? m.group(1) : "";
    }

    /** „C7“ → 2 (Spalte, ab 0); -1 wenn nicht lesbar. */
    static int column(String ref) {
        int c = 0, i = 0;
        while (i < ref.length() && Character.isLetter(ref.charAt(i))) c = c * 26 + (Character.toUpperCase(ref.charAt(i++)) - 'A' + 1);
        return i == 0 ? -1 : c - 1;
    }

    /** Zahl ohne überflüssige Nachkommastellen, deutsches Komma. */
    static String number(String v) {
        try {
            double d = Double.parseDouble(v.trim());
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
            String s = new java.math.BigDecimal(d).round(new java.math.MathContext(10)).stripTrailingZeros().toPlainString();
            return s.replace('.', ',');
        } catch (NumberFormatException e) {
            return v;
        }
    }

    static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), r;
            switch (e) {
                case "amp": r = "&"; break;
                case "lt": r = "<"; break;
                case "gt": r = ">"; break;
                case "quot": r = "\""; break;
                case "apos": r = "'"; break;
                case "nbsp": r = " "; break;
                default:
                    try {
                        r = e.startsWith("#x") || e.startsWith("#X") ? new String(Character.toChars(Integer.parseInt(e.substring(2), 16)))
                                : e.startsWith("#") ? new String(Character.toChars(Integer.parseInt(e.substring(1)))) : m.group();
                    } catch (RuntimeException x) {
                        r = m.group();
                    }
            }
            m.appendReplacement(b, Matcher.quoteReplacement(r));
        }
        m.appendTail(b);
        return b.toString();
    }

    /** Text: UTF-8, sonst Windows-1252; BOM entfernen. */
    static String plain(byte[] d) {
        String s = new String(d, StandardCharsets.UTF_8);
        if (s.contains("\uFFFD")) s = new String(d, java.nio.charset.Charset.forName("windows-1252"));
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }

    private static String tidy(String s) {
        return s.replace("\r", "").replaceAll("  \\|  \n", "\n").replaceAll("[ \t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }
}
