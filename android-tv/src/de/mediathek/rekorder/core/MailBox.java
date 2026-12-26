package de.mediathek.rekorder.core;

import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

import javax.mail.Address;
import javax.mail.BodyPart;
import javax.mail.FetchProfile;
import javax.mail.Flags;
import javax.mail.Folder;
import javax.mail.Message;
import javax.mail.Multipart;
import javax.mail.Part;
import javax.mail.Session;
import javax.mail.Store;
import javax.mail.UIDFolder;
import javax.mail.internet.ContentType;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeUtility;

/**
 * Posteingang per IMAP. Zum Lesen wird der Ordner schreibgeschützt geöffnet, nichts wird als gelesen markiert; nur
 * {@link #delete} öffnet ihn kurz zum Schreiben. Die Verbindung ist immer verschlüsselt, das Zertifikat und der Servername werden geprüft.
 */
public final class MailBox implements AutoCloseable {
    public static final int MAX = 50;

    public static final class Config {
        public String user = "", pass = "", host = "";
        public int port = 993;
        /** false = SSL/TLS (Port 993), true = STARTTLS (Port 143). */
        public boolean startTls;

        public boolean isComplete() { return !user.isEmpty() && !pass.isEmpty() && !host.isEmpty(); }
    }

    public static final class Head {
        public long uid, time;
        public String from = "", subject = "";
        public boolean unread;
    }

    /** IMAP-Server zu bekannten Anbietern. */
    private static final String[][] SERVERS = {{"web.de", "imap.web.de"}, {"gmx.de gmx.net gmx.at gmx.ch gmx.com", "imap.gmx.net"},
            {"gmail.com googlemail.com", "imap.gmail.com"}, {"t-online.de magenta.de", "secureimap.t-online.de"}, {"freenet.de", "mx.freenet.de"},
            {"posteo.de posteo.net", "posteo.de"}, {"mailbox.org", "imap.mailbox.org"}, {"icloud.com me.com mac.com", "imap.mail.me.com"},
            {"yahoo.de yahoo.com", "imap.mail.yahoo.com"}, {"1und1.de online.de", "imap.ionos.de"}, {"arcor.de vodafone.de vodafonemail.de", "imap.vodafonemail.de"},
            {"aol.com", "imap.aol.com"}};

    public static String serverFor(String address) {
        String d = address.substring(address.indexOf('@') + 1).trim().toLowerCase(Locale.ROOT);
        for (String[] s : SERVERS) if (Arrays.asList(s[0].split(" ")).contains(d)) return s[1];
        return "";
    }

    private final Config cfg;
    private final Properties extra;
    private Store store;
    private Folder inbox;
    private boolean closed;

    public MailBox(Config c) { this(c, new Properties()); }

    /** extra: zusätzliche Eigenschaften (nur für Tests). */
    public MailBox(Config c, Properties extra) { cfg = c; this.extra = extra; }

    private void connect() throws Exception {
        if (closed) throw new java.io.IOException("Postfach geschlossen");
        if (store != null && store.isConnected()) {
            if (inbox != null && inbox.isOpen()) return;
            inbox = store.getFolder("INBOX"); // nach dem Löschen: mit frischem Stand öffnen
            inbox.open(Folder.READ_ONLY);
            return;
        }
        String pr = cfg.startTls ? "imap" : "imaps", k = "mail." + pr + ".";
        Properties p = new Properties();
        p.put("mail.store.protocol", pr);
        p.put(k + "host", cfg.host);
        p.put(k + "port", String.valueOf(cfg.port));
        p.put(k + "connectiontimeout", "15000");
        p.put(k + "timeout", "25000");
        p.put(k + "ssl.checkserveridentity", "true"); // sonst prüft JavaMail den Servernamen nicht
        p.put(k + "ssl.protocols", "TLSv1.2 TLSv1.3");
        p.put(k + "peek", "true"); // Lesen setzt nicht „gelesen“
        if (cfg.startTls) {
            p.put(k + "starttls.enable", "true");
            p.put(k + "starttls.required", "true"); // nie unverschlüsselt anmelden
        }
        p.putAll(extra);
        store = Session.getInstance(p).getStore(pr);
        store.connect(cfg.host, cfg.port, cfg.user, cfg.pass);
        inbox = store.getFolder("INBOX");
        inbox.open(Folder.READ_ONLY);
    }

    /** Verbindung und Anmeldung prüfen; Rückgabe = Zahl der E-Mails im Posteingang. */
    public synchronized int test() throws Exception {
        connect();
        return inbox.getMessageCount();
    }

    /** Die neuesten (höchstens 50) E-Mails, neueste zuerst. */
    public synchronized List<Head> latest() throws Exception {
        connect();
        int n = inbox.getMessageCount();
        List<Head> r = new ArrayList<>();
        if (n <= 0) return r;
        Message[] m = inbox.getMessages(Math.max(1, n - MAX + 1), n);
        FetchProfile fp = new FetchProfile();
        fp.add(FetchProfile.Item.ENVELOPE);
        fp.add(FetchProfile.Item.FLAGS);
        fp.add(UIDFolder.FetchProfileItem.UID);
        inbox.fetch(m, fp);
        for (Message x : m) {
            try {
                Head h = new Head();
                h.uid = ((UIDFolder) inbox).getUID(x);
                Date d = x.getReceivedDate() != null ? x.getReceivedDate() : x.getSentDate();
                h.time = d == null ? 0 : d.getTime() / 1000;
                h.from = names(x.getFrom(), false);
                h.subject = x.getSubject() == null ? "" : x.getSubject().replaceAll("\\s+", " ").trim();
                h.unread = !x.isSet(Flags.Flag.SEEN);
                if (!x.isSet(Flags.Flag.DELETED)) r.add(h); // zum Löschen vorgemerkt
            } catch (javax.mail.MessagingException ignored) { /* eine unlesbare E-Mail verdeckt nicht die übrigen */ }
        }
        Collections.reverse(r);
        r.sort((a, b) -> Long.compare(b.time, a.time));
        return r;
    }

    /** Es gibt keinen Papierkorb-Ordner. */
    public static class NoTrash extends Exception { NoTrash() { super("Im Postfach wurde kein Papierkorb gefunden"); } }

    private static final List<String> TRASH = Arrays.asList("papierkorb", "trash", "gelöscht", "gelöschte objekte", "gelöschte elemente", "deleted", "deleted items",
            "deleted messages", "bin", "corbeille");

    private static Folder trash(Store s) throws Exception {
        Folder byName = null;
        for (Folder f : s.getDefaultFolder().list("*")) {
            if ((f.getType() & Folder.HOLDS_MESSAGES) == 0) continue;
            for (String a : ((com.sun.mail.imap.IMAPFolder) f).getAttributes()) if (a.equalsIgnoreCase("\\Trash")) return f; // vom Server so gekennzeichnet
            if (byName == null && TRASH.contains(f.getName().toLowerCase(Locale.GERMAN))) byName = f;
        }
        return byName;
    }

    /** Eine E-Mail in den Papierkorb verschieben; forever = sofort endgültig löschen. Andere E-Mails bleiben unberührt. */
    public synchronized void delete(long uid, boolean forever) throws Exception {
        connect();
        Folder bin = forever ? null : trash(store);
        if (!forever && bin == null) throw new NoTrash();
        com.sun.mail.imap.IMAPFolder in = (com.sun.mail.imap.IMAPFolder) store.getFolder("INBOX");
        in.open(Folder.READ_WRITE);
        try {
            Message m = in.getMessageByUID(uid);
            if (m == null) throw new java.io.IOException("Die E-Mail ist nicht mehr im Posteingang.");
            Message[] one = {m};
            com.sun.mail.imap.IMAPStore st = (com.sun.mail.imap.IMAPStore) store;
            if (!forever && st.hasCapability("MOVE")) {
                in.moveMessages(one, bin);
                return;
            }
            if (!forever) in.copyMessages(one, bin); // erst kopieren; schlägt das fehl, bleibt alles, wie es ist
            m.setFlag(Flags.Flag.DELETED, true);
            // Nur diese eine Nachricht entfernen (UIDPLUS). Kann der Server das nicht, bleibt sie als gelöscht markiert.
            if (st.hasCapability("UIDPLUS")) in.expunge(one);
        } finally {
            try { in.close(false); } catch (Exception ignored) { }
            try { inbox.close(false); } catch (Exception ignored) { } // kennt die gelöschte E-Mail noch
            inbox = null;
        }
    }

    private static String names(Address[] a, boolean full) {
        if (a == null) return "";
        StringBuilder b = new StringBuilder();
        for (Address x : a) {
            String s = x.toString();
            if (x instanceof InternetAddress) {
                InternetAddress i = (InternetAddress) x;
                String p = i.getPersonal(), ad = i.getAddress() == null ? "" : i.getAddress();
                s = p == null || p.trim().isEmpty() ? ad : full ? p.trim() + " <" + ad + ">" : p.trim();
            }
            if (b.length() > 0) b.append(", ");
            b.append(s);
        }
        return b.toString();
    }

    /** Text einer E-Mail mit Absender, Empfänger, Datum und den Namen der Anhänge (Anhänge und Bilder werden nicht geladen). */
    public synchronized String text(long uid) throws Exception {
        connect();
        Message m = ((UIDFolder) inbox).getMessageByUID(uid);
        if (m == null) throw new java.io.IOException("Die E-Mail ist nicht mehr im Posteingang.");
        StringBuilder b = new StringBuilder();
        b.append("Von:  ").append(names(m.getFrom(), true)).append('\n');
        String to = names(m.getRecipients(Message.RecipientType.TO), true);
        if (!to.isEmpty()) b.append("An:  ").append(to.length() > 200 ? to.substring(0, 200) + " …" : to).append('\n');
        Date d = m.getSentDate() != null ? m.getSentDate() : m.getReceivedDate();
        if (d != null) b.append("Datum:  ").append(Fmt.date(d.getTime() / 1000)).append(" Uhr\n");
        String[] found = new String[2]; // Text, HTML
        List<String> files = new ArrayList<>();
        collect(m, found, files, 0);
        for (String f : files) b.append("📎  ").append(f).append('\n');
        String t = found[0] != null && !found[0].trim().isEmpty() ? found[0].replace("\r", "").replaceAll("\n{3,}", "\n\n").trim()
                : found[1] != null ? html(found[1]) : "";
        return b.append("──────────────\n\n").append(t.isEmpty() ? "(kein Text)" : t).toString();
    }

    private static void collect(Part p, String[] found, List<String> files, int depth) throws Exception {
        String name = null;
        try {
            name = p.getFileName();
            if (name != null) name = MimeUtility.decodeText(name);
        } catch (Exception ignored) { }
        boolean attached = Part.ATTACHMENT.equalsIgnoreCase(disposition(p));
        if (!attached && p.isMimeType("multipart/*") && depth < 12) {
            // Unabhängig von den mailcap-Dateien der Bibliothek, die im APK fehlen
            Object c = p.getContent();
            Multipart mp = c instanceof Multipart ? (Multipart) c : new javax.mail.internet.MimeMultipart(p.getDataHandler().getDataSource());
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart x = mp.getBodyPart(i);
                collect(x, found, files, depth + 1);
            }
        } else if (!attached && name == null && p.isMimeType("text/plain") && found[0] == null) {
            found[0] = read(p);
        } else if (!attached && name == null && p.isMimeType("text/html") && found[1] == null) {
            found[1] = read(p);
        } else if (name != null) {
            files.add(name + (p.getSize() > 0 ? "  (" + Fmt.bytes(p.getSize() * 3L / 4) + ")" : ""));
        }
    }

    private static String disposition(Part p) {
        try { return p.getDisposition(); } catch (Exception e) { return null; }
    }

    private static String read(Part p) throws Exception {
        Charset cs = StandardCharsets.UTF_8;
        try {
            String n = new ContentType(p.getContentType()).getParameter("charset");
            if (n != null) cs = Charset.forName(MimeUtility.javaCharset(n));
        } catch (Exception ignored) { }
        byte[] b = new byte[512 * 1024]; // mehr Text liest am Fernseher niemand
        int n = 0, k;
        try (InputStream in = p.getInputStream()) {
            while (n < b.length && (k = in.read(b, n, b.length - n)) > 0) n += k;
        }
        return new String(b, 0, n, cs);
    }

    static String html(String h) {
        h = h.replaceAll("(?is)<!--.*?-->", " ").replaceAll("(?is)<(style|script|head|title)\\b.*?</\\1\\s*>", " ");
        Set<String> links = new LinkedHashSet<>();
        String t = Feeds.htmlToText(h, links);
        // Unsichtbare Füllzeichen aus Werbe-Mails
        return t.replaceAll("[\\u00AD\\u034F\\u200B-\\u200F\\u2060\\uFEFF]", "").replaceAll("[ \\t\\u00A0]+", " ").replaceAll(" ?\n ?", "\n")
                .replaceAll("\n{3,}", "\n\n").trim();
    }

    @Override public synchronized void close() {
        closed = true;
        try { if (inbox != null && inbox.isOpen()) inbox.close(false); } catch (Exception ignored) { }
        try { if (store != null) store.close(); } catch (Exception ignored) { }
        inbox = null;
        store = null;
    }

    /** Verständliche Meldung. */
    public static String explain(Throwable e) {
        if (e instanceof javax.mail.AuthenticationFailedException)
            return "Anmeldung abgelehnt. Stimmen Adresse und Passwort? Bei vielen Anbietern muss IMAP erst in den Einstellungen des Postfachs "
                    + "erlaubt werden (z. B. WEB.DE, GMX), oder es ist ein eigenes App-Passwort nötig (z. B. Gmail, T-Online, iCloud).";
        for (Throwable x = e; x != null; x = x.getCause()) {
            if (x instanceof java.net.UnknownHostException) return "Mailserver nicht gefunden – Servername prüfen";
            if (x instanceof java.net.SocketTimeoutException) return "Zeitüberschreitung – der Mailserver antwortet nicht";
            if (x instanceof java.net.ConnectException) return "Verbindung abgelehnt – Server und Port prüfen";
            if (x instanceof javax.net.ssl.SSLException || x instanceof java.security.cert.CertificateException)
                return "Sichere Verbindung nicht möglich (Zertifikat oder Verschlüsselung passt nicht zu Server/Port).";
        }
        String m = e.getMessage();
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }
}
