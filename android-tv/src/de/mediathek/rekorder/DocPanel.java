package de.mediathek.rekorder;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.SftpATTRS;

import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.OfficeText;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * PDF: Dokumente aus zwei SFTP-Ordnern (Einstellungen „PDF-Ordner 1/2“, Auswahl oben rechts). Liste 1/3, Dokument 2/3.
 * PDF wird als Seite gezeichnet (Zoom, Vollbild), Word/Excel/PowerPoint/OpenOffice als Text. Die Datei liegt nur während
 * der Anzeige im Zwischenspeicher der App.
 */
final class DocPanel extends Panel {
    private static final long MAX = 150L * 1024 * 1024;
    /** Ein Thread für Netz und PdfRenderer (der ist nicht threadsicher). */
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private SimpleList list;
    private TextView crumb, pageInfo, msg, text;
    private Button folderBtn, printBtn, minus, plus, searchBtn;
    private android.widget.EditText query;
    /** Liste zeigt Suchergebnisse (Zurück: wieder den Ordner). */
    private boolean inSearch;
    private ImageView full;
    private ZoomView page;
    private ScrollView textBox;
    private FrameLayout right;
    private int folder = 1;
    private String path = "";
    private final List<Integer> sel = new ArrayList<>();
    private Sftp conn;
    private String connFor = "";
    private int gen, docGen, renderGen;
    // geöffnetes Dokument
    private File file;
    private String docName = "";
    private PdfRenderer pdf;
    private ParcelFileDescriptor fd;
    private int pageNo, pages;
    private boolean loaded;

    DocPanel(HomeActivity a) {
        super(a);
        folder = Prefs.sp(a).getInt("docFolder", 1);
    }

    @Override String title() { return "PDF"; }

    private File dir() { return new File(a.getCacheDir(), "doc"); }

    @Override protected View create() {
        deleteCache();
        LinearLayout p = Ui.col(a);
        LinearLayout sr = Ui.row(a);
        query = Ui.edit(a, "In PDFs dieses Ordners suchen (pdfgrep) … OK: Tastatur", android.text.InputType.TYPE_CLASS_TEXT);
        query.setTextSize(15);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN
                | android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v, act, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            search();
            return true;
        });
        sr.addView(query, Ui.lp(a, 0, -2, 1, 0, 0, 10, 0));
        searchBtn = small("Suchen", this::search);
        sr.addView(searchBtn, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        Ui.trapEnds(query, searchBtn);
        p.addView(sr, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        LinearLayout top = Ui.row(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        crumb = Ui.line(a, 15, Ui.MUTED, false);
        crumb.setEllipsize(android.text.TextUtils.TruncateAt.START);
        top.addView(crumb, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        pageInfo = Ui.line(a, 13, Ui.TEXT, false);
        top.addView(pageInfo, Ui.lp(a, -2, -2, 0, 0, 0, 10, 0));
        printBtn = small("Drucken", this::print);
        top.addView(printBtn, Ui.lp(a, -2, -2, 0, 0, 0, 10, 0));
        minus = small("−", () -> zoom(-1));
        plus = small("+", () -> zoom(1));
        top.addView(minus, Ui.lp(a, 46, -2, 0, 0, 0, 6, 0));
        top.addView(plus, Ui.lp(a, 46, -2, 0, 0, 0, 6, 0));
        full = FullText.button(a, this::fullscreen);
        top.addView(full, Ui.lp(a, 52, 34, 0, 0, 0, 10, 0));
        folderBtn = small("", this::pickFolder);
        folderBtn.setMaxWidth(Ui.dp(a, 260));
        top.addView(folderBtn, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        Ui.trapEnds(printBtn, folderBtn);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));

        LinearLayout body = Ui.row(a);
        body.setClipChildren(true);
        list = new SimpleList(a, (i, r) -> click(r), null);
        body.addView(list.list, Ui.lp(a, 0, -1, 1, 0, 0, 14, 0));
        right = new FrameLayout(a);
        right.setBackground(Ui.shape(a, Ui.PANEL, 0));
        page = new ZoomView(a);
        page.setBackgroundColor(0xFF505050);
        page.setOnClickListener(v -> fullscreen());
        page.setOnKeyListener((v, k, e) -> e.getAction() == KeyEvent.ACTION_DOWN && pageKey(k, e));
        page.setOnFocusChangeListener((v, f) -> right.setForeground(f ? Ui.shape(a, 0, Ui.ACCENT) : null));
        right.addView(page, new FrameLayout.LayoutParams(-1, -1));
        text = Ui.text(a, "", Prefs.sp(a).getInt("docFont", 17), Ui.TEXT, false);
        text.setLineSpacing(0, 1.15f);
        text.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 12));
        textBox = new ScrollView(a);
        textBox.setFocusable(true);
        textBox.setDefaultFocusHighlightEnabled(false);
        textBox.addView(text);
        textBox.setOnClickListener(v -> fullscreen());
        textBox.setOnFocusChangeListener((v, f) -> right.setForeground(f ? Ui.shape(a, 0, Ui.ACCENT) : null));
        textBox.setOnKeyListener((v, k, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            int h = textBox.getHeight() * 4 / 5;
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) { textBox.smoothScrollBy(0, Ui.dp(a, 60)); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_UP) { textBox.smoothScrollBy(0, -Ui.dp(a, 60)); return true; }
            if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) { textBox.smoothScrollBy(0, h); return true; }
            if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) { textBox.smoothScrollBy(0, -h); return true; }
            return false;
        });
        right.addView(textBox, new FrameLayout.LayoutParams(-1, -1));
        msg = Ui.text(a, "", 15, Ui.MUTED, false);
        msg.setPadding(Ui.dp(a, 16), Ui.dp(a, 16), Ui.dp(a, 16), Ui.dp(a, 16));
        right.addView(msg, new FrameLayout.LayoutParams(-1, -2));
        body.addView(right, Ui.lp(a, 0, -1, 2, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: Ordner / Dokument öffnen      ►: ins Dokument (▲▼ bewegen, am Rand blättern, Kanal ▲▼ Seite)      "
                + "OK im Dokument: Vollbild      − / +: Zoom      Zurück: Ordner höher", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        showDoc(false);
        msg.setText("Dokument links wählen und OK drücken.\n\nPDF, Word (docx), Excel (xlsx), PowerPoint (pptx), OpenOffice (odt/ods/odp), Text.");
        return p;
    }

    private Button small(String t, Runnable r) {
        Button b = Ui.button(a, t, r);
        b.setTextSize(14);
        b.setMinHeight(Ui.dp(a, 34));
        b.setMinimumHeight(Ui.dp(a, 34));
        b.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
        return b;
    }

    @Override void shown() {
        folderLabel();
        if (!loaded) list(path, 0);
    }

    @Override void focus() {
        if (!list.rows.isEmpty()) list.list.requestFocus();
        else folderBtn.requestFocus();
    }

    // ------------------------------------------------------------------ Ordner

    private SftpConfig cfg() { return Prefs.configDocs(a, folder); }

    private void folderLabel() {
        SftpConfig c = cfg();
        folderBtn.setText((c.isComplete() ? "Ordner " + folder + ": " + Prefs.name2(c) : "Ordner " + folder + ": –") + "  ▾");
    }

    private void pickFolder() {
        String[] t = new String[4];
        for (int n = 1; n <= 2; n++) {
            SftpConfig c = Prefs.configDocs(a, n);
            t[n - 1] = "PDF-Ordner " + n + (c.isComplete() ? ": " + c.host + " " + c.cleanDir() : " (nicht eingerichtet)");
            t[n + 1] = "PDF-Ordner " + n + " einstellen …";
        }
        Ui.menu(a, "Dokument-Ordner", t, folder - 1, i -> {
            if (i >= 2) {
                loaded = false;
                a.startActivity(new Intent(a, ConfigActivity.class).putExtra(ConfigActivity.DRIVE, i == 2 ? 5 : 6));
                return;
            }
            folder = i + 1;
            Prefs.sp(a).edit().putInt("docFolder", folder).apply();
            path = "";
            sel.clear();
            folderLabel();
            list("", 0);
        });
    }

    @Override void resume() { // nach den Einstellungen
        folderLabel();
        if (!loaded) list(path, 0);
    }

    /** SFTP-Verbindung wiederverwenden; bei Fehler einmal neu verbinden. */
    private interface Job<T> { T run(Sftp s) throws Exception; }

    private <T> T with(Job<T> j) throws Exception {
        SftpConfig c = cfg();
        String id = c.user + "@" + c.host + ":" + c.port + c.cleanDir() + "|" + c.pass.hashCode();
        boolean reused = conn != null && id.equals(connFor);
        if (!reused) {
            closeConn();
            conn = Sftp.open(c);
            connFor = id;
        }
        try {
            return j.run(conn);
        } catch (Exception e) {
            if (!reused || Sftp.isFatal(e)) throw e;
            closeConn();
            conn = Sftp.open(c);
            connFor = id;
            return j.run(conn);
        }
    }

    private void closeConn() {
        if (conn != null) try { conn.close(); } catch (Exception ignored) { }
        conn = null;
    }

    private String full(String rel) {
        String base = cfg().cleanDir();
        if (!base.endsWith("/")) base += "/";
        return rel.isEmpty() ? base : base + rel;
    }

    private static boolean isPdf(String n) { return n.toLowerCase(Locale.ROOT).endsWith(".pdf"); }

    private static boolean shows(String n) { return isPdf(n) || OfficeText.supported(n) || OfficeText.legacy(n); }

    private void list(String rel, int select) {
        loaded = true;
        inSearch = false;
        if (!cfg().isComplete()) {
            List<SimpleList.Row> r = new ArrayList<>();
            SimpleList.Row x = new SimpleList.Row("⚙", "PDF-Ordner " + folder + " einrichten …", "SFTP-Zugang und Ordner in den Einstellungen");
            x.data = "setup";
            r.add(x);
            list.set(r, 0);
            crumb.setText("");
            status("nicht eingerichtet");
            return;
        }
        final int my = ++gen;
        status("Lädt …");
        crumb.setText(cfg().host + ":" + full(rel));
        io.execute(() -> {
            List<SimpleList.Row> r = new ArrayList<>();
            String err = null;
            try {
                List<ChannelSftp.LsEntry> all = with(s -> {
                    List<ChannelSftp.LsEntry> l = new ArrayList<>();
                    for (Object o : s.ch.ls(Sftp.esc(full(rel)))) l.add((ChannelSftp.LsEntry) o);
                    return l;
                });
                List<SimpleList.Row> dirs = new ArrayList<>(), files = new ArrayList<>();
                for (ChannelSftp.LsEntry e : all) {
                    String n = e.getFilename();
                    if (n.startsWith(".")) continue;
                    SftpATTRS at = e.getAttrs();
                    boolean d = at.isDir();
                    if (!d && at.isLink()) {
                        try { d = with(s -> s.isDir(full(rel.isEmpty() ? n : rel + "/" + n))); } catch (Exception ignored) { }
                    }
                    if (d) {
                        SimpleList.Row x = new SimpleList.Row("▸", n, "");
                        x.data = new String[]{"dir", rel.isEmpty() ? n : rel + "/" + n};
                        dirs.add(x);
                    } else if (shows(n)) {
                        long mt = (at.getMTime() & 0xFFFFFFFFL);
                        SimpleList.Row x = new SimpleList.Row(icon(n), n, Fmt.bytes(at.getSize()) + " · " + Fmt.date(mt));
                        x.data = new String[]{"file", rel.isEmpty() ? n : rel + "/" + n, String.valueOf(at.getSize()), String.valueOf(mt)};
                        files.add(x);
                    }
                }
                java.text.Collator col = java.text.Collator.getInstance(Locale.GERMAN);
                dirs.sort((x, y) -> col.compare(x.title, y.title));
                // Neuestes Dokument zuerst
                files.sort((x, y) -> Long.compare(Long.parseLong(((String[]) y.data)[3]), Long.parseLong(((String[]) x.data)[3])));
                if (!rel.isEmpty()) {
                    SimpleList.Row up = new SimpleList.Row("‹", "..", "eine Ebene höher");
                    up.data = new String[]{"up", ""};
                    r.add(up);
                }
                r.addAll(dirs);
                r.addAll(files);
                if (dirs.isEmpty() && files.isEmpty()) r.add(new SimpleList.Row("", "(keine Dokumente in diesem Ordner)", ""));
            } catch (Exception e) {
                err = Sftp.explain(e);
                SimpleList.Row x = new SimpleList.Row("↻", "Erneut versuchen", "Fehler: " + err);
                x.data = "retry";
                r.add(x);
            }
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                path = rel;
                list.set(r, select);
                if (a.inContent() && !page.hasFocus() && !textBox.hasFocus()) list.list.requestFocus();
                int n = 0;
                for (SimpleList.Row x : r) if (x.data instanceof String[] && ((String[]) x.data)[0].equals("file")) n++;
                status(error != null ? "Fehler" : n + (n == 1 ? " Dokument" : " Dokumente"));
            });
        });
    }

    // ------------------------------------------------------------------ Suche (pdfgrep auf dem Server)

    private static String sh(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    private void search() {
        String q = query.getText().toString().trim();
        Ui.hideKeyboard(query);
        if (q.isEmpty()) { // leere Suche: wieder den ganzen Ordner zeigen (neueste zuerst)
            inSearch = false;
            list(path, 0);
            list.list.requestFocus();
            return;
        }
        if (!cfg().isComplete()) { Ui.message(a, "Nicht eingerichtet", "Zuerst den PDF-Ordner in den Einstellungen einrichten."); return; }
        final int my = ++gen;
        final String base = path;
        String dirShown = full(base);
        crumb.setText("Suche „" + q + "“ in " + dirShown);
        status("Suche läuft …");
        List<SimpleList.Row> wait = new ArrayList<>();
        wait.add(new SimpleList.Row("…", "Suche läuft …", "pdfgrep durchsucht " + dirShown + " (mit Unterordnern)"));
        list.set(wait, 0);
        inSearch = true;
        list.list.requestFocus();
        String cmd = "cd " + sh(dirShown) + " || exit 3; command -v pdfgrep >/dev/null 2>&1 || { echo __KEIN_PDFGREP__; exit 0; }; "
                + "pdfgrep -r -i -n -H -m 5 --include='*.pdf' --include='*.PDF' -- " + sh(q) + " . 2>/dev/null | head -n 500";
        io.execute(() -> {
            List<SimpleList.Row> r = new ArrayList<>();
            String err = null;
            try {
                String out = with(s -> exec(s, cmd, 180_000));
                if (out.contains("__KEIN_PDFGREP__")) {
                    err = "Auf dem Server " + cfg().host + " ist pdfgrep nicht installiert.\nInstallieren mit:  apt install pdfgrep";
                } else {
                    java.util.regex.Pattern hit = java.util.regex.Pattern.compile("^(?:\\./)?(.*?\\.(?i:pdf)):(\\d+):(.*)$");
                    for (String line : out.split("\n")) {
                        java.util.regex.Matcher m = hit.matcher(line);
                        if (!m.matches()) continue;
                        String rel = base.isEmpty() ? m.group(1) : base + "/" + m.group(1);
                        String fileName = m.group(1).substring(m.group(1).lastIndexOf('/') + 1);
                        String folderPart = m.group(1).contains("/") ? m.group(1).substring(0, m.group(1).lastIndexOf('/')) + " · " : "";
                        String txt = m.group(3).trim().replaceAll("\\s+", " ");
                        if (txt.length() > 160) txt = txt.substring(0, 160) + " …";
                        SimpleList.Row x = new SimpleList.Row("▤", fileName, folderPart + "Seite " + m.group(2) + ":  " + txt);
                        x.data = new String[]{"hit", rel, m.group(2)};
                        r.add(x);
                    }
                }
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                List<SimpleList.Row> rows = new ArrayList<>();
                SimpleList.Row back = new SimpleList.Row("‹", "Zurück zum Ordner", "Suche beenden");
                back.data = new String[]{"endsearch", ""};
                rows.add(back);
                if (error != null) rows.add(new SimpleList.Row("⚠", "Suche nicht möglich", error));
                else if (r.isEmpty()) rows.add(new SimpleList.Row("", "Nichts gefunden", "„" + q + "“ kommt in keinem PDF vor"));
                rows.addAll(r);
                list.set(rows, r.isEmpty() ? 0 : 1);
                java.util.Set<String> files = new java.util.HashSet<>();
                for (SimpleList.Row x : r) files.add(((String[]) x.data)[1]);
                status(error != null ? "Fehler" : r.size() + " Treffer in " + files.size() + (files.size() == 1 ? " Dokument" : " Dokumenten")
                        + (r.size() >= 500 ? " (gekürzt)" : ""));
            });
        });
    }

    /** Befehl per SSH auf dem Server ausführen, Ausgabe (höchstens 2 MB) zurück. */
    private static String exec(Sftp s, String cmd, long timeout) throws Exception {
        com.jcraft.jsch.ChannelExec ch = (com.jcraft.jsch.ChannelExec) s.session.openChannel("exec");
        ch.setCommand(cmd);
        ch.setInputStream(null);
        java.io.InputStream in = ch.getInputStream();
        ch.connect(15000);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        long end = System.currentTimeMillis() + timeout;
        byte[] buf = new byte[16384];
        try {
            while (true) {
                while (in.available() > 0) {
                    int n = in.read(buf);
                    if (n < 0) break;
                    if (o.size() < 2_000_000) o.write(buf, 0, n);
                }
                if (ch.isClosed() && in.available() == 0) break;
                if (System.currentTimeMillis() > end) throw new java.io.IOException("Suche dauert zu lange (über " + timeout / 1000 + " s)");
                Thread.sleep(100);
            }
            if (ch.getExitStatus() == 3) throw new java.io.IOException("Ordner auf dem Server nicht gefunden");
        } finally {
            ch.disconnect();
        }
        return o.toString("UTF-8");
    }

    private static String icon(String n) {
        String e = OfficeText.ext(n);
        if (e.equals("pdf")) return "▤";
        if (e.matches("xlsx|xlsm|ods|csv|xls")) return "▦";
        if (e.matches("pptx|pptm|odp|ppt")) return "▭";
        return "≡";
    }

    private void click(SimpleList.Row r) {
        if ("setup".equals(r.data)) {
            loaded = false;
            a.startActivity(new Intent(a, ConfigActivity.class).putExtra(ConfigActivity.DRIVE, folder == 2 ? 6 : 5));
            return;
        }
        if ("retry".equals(r.data)) { closeConnAsync(); list(path, 0); return; }
        if (!(r.data instanceof String[])) return;
        String[] d = (String[]) r.data;
        switch (d[0]) {
            case "up": back(); break;
            case "endsearch": inSearch = false; list(path, 0); break;
            case "dir":
                sel.add(list.selected());
                list(d[1], 0);
                break;
            case "file": open(d[1], Long.parseLong(d[2]), 0); break;
            case "hit": open(d[1], -1, Integer.parseInt(d[2]) - 1); break;
            default: break;
        }
    }

    private void closeConnAsync() { io.execute(this::closeConn); }

    @Override boolean back() {
        if (page.hasFocus() || textBox.hasFocus() || full.hasFocus() || printBtn.hasFocus() || minus.hasFocus() || plus.hasFocus() || folderBtn.hasFocus()
                || query.hasFocus() || searchBtn.hasFocus()) {
            Ui.hideKeyboard(query);
            list.list.requestFocus();
            return true;
        }
        if (inSearch) {
            inSearch = false;
            list(path, 0);
            return true;
        }
        if (path.isEmpty()) return false;
        int i = path.lastIndexOf('/');
        int s = sel.isEmpty() ? 0 : sel.remove(sel.size() - 1);
        list(i < 0 ? "" : path.substring(0, i), s);
        return true;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (list.list.hasFocus()) {
            if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) { list.page(1); return true; }
            if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) { list.page(-1); return true; }
        }
        return false;
    }

    // ------------------------------------------------------------------ Dokument

    private void deleteCache() {
        File[] l = dir().listFiles();
        if (l != null) for (File f : l) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    private synchronized void closeDoc() {
        try { if (pdf != null) pdf.close(); } catch (Exception ignored) { }
        try { if (fd != null) fd.close(); } catch (Exception ignored) { }
        pdf = null;
        fd = null;
        if (file != null) //noinspection ResultOfMethodCallIgnored
            file.delete();
        file = null;
    }

    private void showDoc(boolean isPdf) {
        page.setVisibility(isPdf ? View.VISIBLE : View.GONE);
        textBox.setVisibility(isPdf ? View.GONE : View.VISIBLE);
    }

    private void open(String rel, long size, int startPage) {
        String name = rel.substring(rel.lastIndexOf('/') + 1);
        if (OfficeText.legacy(name)) {
            Ui.message(a, "Altes Dateiformat", "„" + name + "“ ist ein altes Office-Format (doc, xls, ppt, rtf), das hier nicht angezeigt werden kann.\n\n"
                    + "Bitte als PDF oder im neuen Format (docx, xlsx, pptx) speichern.");
            return;
        }
        if (size >= 0 && size > MAX) {
            Ui.message(a, "Zu groß", "„" + name + "“ ist " + Fmt.bytes(size) + " groß – angezeigt werden Dokumente bis " + Fmt.bytes(MAX) + ".");
            return;
        }
        final int my = ++docGen;
        renderGen++;
        status("Öffne " + name + " …");
        page.set(null);
        text.setText("");
        msg.setText("Lädt „" + name + "“ …");
        pageInfo.setText("");
        io.execute(() -> {
            String err = null, txt = null;
            int count = 0;
            try {
                closeDoc();
                File d = dir();
                //noinspection ResultOfMethodCallIgnored
                d.mkdirs();
                long sz = size >= 0 ? size : with(s -> s.size(full(rel)));
                if (sz > MAX) throw new java.io.IOException("Dokument ist " + Fmt.bytes(sz) + " groß – angezeigt werden Dokumente bis " + Fmt.bytes(MAX));
                if (d.getUsableSpace() < sz + 50L * 1024 * 1024) throw new java.io.IOException("Zu wenig freier Speicher auf dem Gerät");
                File f = new File(d, "doc." + OfficeText.ext(name));
                with(s -> {
                    try (OutputStream o = new FileOutputStream(f)) { s.ch.get(Sftp.esc(full(rel)), o); }
                    return null;
                });
                file = f;
                if (isPdf(name)) {
                    fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
                    pdf = new PdfRenderer(fd);
                    count = pdf.getPageCount();
                } else {
                    txt = OfficeText.read(f, name);
                    //noinspection ResultOfMethodCallIgnored
                    f.delete(); // Text ist gelesen, Datei wird nicht mehr gebraucht
                    file = null;
                }
            } catch (SecurityException e) {
                err = "Das PDF ist mit einem Passwort geschützt.";
            } catch (Exception | OutOfMemoryError e) {
                err = e instanceof Exception ? Sftp.explain((Exception) e) : "Dokument ist zu groß";
            }
            final String error = err, t = txt;
            final int n = count;
            a.runOnUiThread(() -> {
                if (my != docGen || !Ui.alive(a)) return;
                docName = name;
                if (error != null) {
                    msg.setText("„" + name + "“ lässt sich nicht anzeigen:\n" + error);
                    status("Fehler");
                    return;
                }
                msg.setText("");
                if (t != null) {
                    pages = 0;
                    showDoc(false);
                    text.setText(t.isEmpty() ? "(kein Text im Dokument)" : t);
                    textBox.scrollTo(0, 0);
                    pageInfo.setText("");
                    status(name);
                    textBox.requestFocus();
                } else {
                    pages = n;
                    showDoc(true);
                    status(name + " · " + n + (n == 1 ? " Seite" : " Seiten"));
                    page.requestFocus();
                    render(Math.max(0, Math.min(n - 1, startPage)), 0);
                }
            });
        });
    }

    /** Seite zeichnen; mode 0: oben, 1: unten, 2: Stelle behalten. */
    private void render(int no, int mode) {
        if (pdf == null || no < 0 || no >= pages) return;
        pageNo = no;
        pageInfo.setText("Seite " + (no + 1) + " / " + pages + "   " + ZoomFull.zoomText(page.zoom()));
        final int my = ++renderGen;
        int w = Math.min(2400, Math.round(Math.max(600, page.getWidth()) * page.zoom()));
        io.execute(() -> {
            Drawable d;
            try {
                d = draw(no, w);
            } catch (Exception | OutOfMemoryError e) {
                d = null;
            }
            final Drawable dr = d;
            a.runOnUiThread(() -> {
                if (my != renderGen || !Ui.alive(a)) return;
                if (dr == null) { msg.setText("Seite " + (no + 1) + " nicht darstellbar"); return; }
                msg.setText("");
                float z = page.zoom();
                page.set(dr);
                page.setZoom(z);
                if (mode == 0) page.top(); else if (mode == 1) page.bottom();
            });
        });
    }

    /** Im io-Thread oder synchronisiert aufrufen. */
    private synchronized Drawable draw(int no, int w) {
        if (pdf == null) throw new IllegalStateException("kein Dokument");
        try (PdfRenderer.Page p = pdf.openPage(no)) {
            int h = Math.max(1, Math.round((float) p.getHeight() * w / Math.max(1, p.getWidth())));
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.eraseColor(Color.WHITE);
            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return new BitmapDrawable(a.getResources(), b);
        }
    }

    private boolean pageKey(int k, KeyEvent e) {
        int step = Math.max(40, page.getHeight() / 5), side = Math.max(40, page.getWidth() / 5);
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!page.scroll(0, step) && e.getRepeatCount() == 0) render(pageNo + 1, 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (!page.scroll(0, -step) && e.getRepeatCount() == 0) {
                    if (pageNo > 0) render(pageNo - 1, 1); else full.requestFocus();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (!(page.wider() && page.scroll(side, 0))) render(pageNo + 1, 0);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return page.wider() && page.scroll(-side, 0); // am linken Rand: zurück in die Liste
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: render(pageNo + 1, 0); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: render(pageNo - 1, 0); return true;
            default: return false;
        }
    }

    private void zoom(int dir) {
        if (pages > 0) {
            float z = page.zoom();
            float[] zs = ZoomView.ZOOMS;
            float next = z;
            if (dir > 0) { for (float x : zs) if (x > z + 0.01f) { next = x; break; } }
            else { for (int i = zs.length - 1; i >= 0; i--) if (zs[i] < z - 0.01f) { next = zs[i]; break; } }
            page.setZoom(next);
            render(pageNo, 2);
        } else {
            int f = Math.max(10, Math.min(40, Prefs.sp(a).getInt("docFont", 17) + dir * 2));
            Prefs.sp(a).edit().putInt("docFont", f).apply();
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, f);
            status(docName + " · Schrift " + f);
        }
    }

    // ------------------------------------------------------------------ Drucken

    private void print() {
        String t = text.getText().toString();
        boolean isPdf = pages > 0 && pdf != null;
        if (!isPdf && (docName.isEmpty() || t.isEmpty())) {
            Ui.message(a, "Drucken", "Bitte zuerst links ein Dokument öffnen.");
            return;
        }
        final int my = docGen;
        final String name = docName;
        Printing.start(a, name, pageNo + 1, isPdf ? pages : 0, Printing.source(() -> {
            File d = new File(a.getCacheDir(), "druck");
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
            File out = File.createTempFile("druck", ".pdf", d);
            try {
                if (!isPdf) {
                    Printing.textPdf(name, t, out);
                } else {
                    io.submit(() -> { // im io-Thread, damit die Datei nicht mittendrin geschlossen wird
                        if (my != docGen || file == null) throw new java.io.IOException("Inzwischen ist ein anderes Dokument geöffnet");
                        try (java.io.InputStream in = new java.io.FileInputStream(file); OutputStream o = new FileOutputStream(out)) {
                            byte[] b = new byte[65536];
                            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                        }
                        return null;
                    }).get();
                }
                return out;
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                throw e instanceof java.util.concurrent.ExecutionException && e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
            }
        }, isPdf ? null : t));
    }

    private void fullscreen() {
        if (pages > 0 && pdf != null) {
            ZoomFull.show(a, docName, new ZoomFull.Pager() {
                @Override public int count() { return pages; }
                @Override public Drawable render(int no, int w) { return draw(no, w); }
                @Override public void closed(int no) { DocPanel.this.render(no, 0); }
            }, pageNo);
        } else if (text.length() > 0) {
            FullText.show(a, docName, text.getText().toString(), null);
        }
    }
}
