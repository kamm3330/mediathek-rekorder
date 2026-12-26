package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Feeds;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bücher von projekt-gutenberg.org zum Lesen. Laut Nutzungsbedingungen (Ziffer 3) nur zum privaten Gebrauch; daher holt die App
 * wie ein Browser immer nur die Seite, die gerade geöffnet wird: kein Vorausladen, kein Speichern, keine Weitergabe.
 */
public final class Gutenberg {
    private Gutenberg() {}

    public static final String BASE = "https://projekt-gutenberg.org";
    public static final String TERMS = "Die Texte kommen direkt von projekt-gutenberg.org und werden erst beim Öffnen geladen; die App speichert keine Bücher.\n\n"
            + "Erlaubt ist laut Nutzungsbedingungen (projekt-gutenberg.org/nutzungsbedingungen) das Lesen ausschließlich zum privaten Gebrauch. "
            + "Nicht erlaubt sind darüber hinaus Vervielfältigung, Weitergabe, Veröffentlichung und Bearbeitung.\n\n"
            + "Die Werke sind nach Angabe des Anbieters nach bestem Wissen gemeinfrei; eine Garantie dafür gibt er nicht.";

    /** Buch oder Autor in einer Liste. extra = Autor bzw. Zahl der Bücher. */
    public static final class Item {
        public String url, title, extra = "";
        public boolean author;
    }

    public static final class Page {
        public final List<Item> items = new ArrayList<>();
        /** Text über der Liste (Autor: Lebenslauf). */
        public String text = "";
        public String next;
        public String position = "";
    }

    public static final class Book {
        public String url, title = "", author = "", info = "";
        /** Kapitel: {Adresse, Name}. */
        public final List<String[]> chapters = new ArrayList<>();
    }

    private static final Pattern ITEM = Pattern.compile("(?s)<li class=\"book-app__index-item[^\"]*\">(.*?)</li>"),
            LINK = Pattern.compile("(?s)class=\"book-app__index-link\" href=\"([^\"]+)\".*?book-app__index-title\">(.*?)</span>"),
            META = Pattern.compile("(?s)book-app__index-meta[^\"]*\">(.*?)</span>"),
            NEXT = Pattern.compile("(?s)book-app__pagination-link\" href=\"([^\"]+)\" rel=\"next\""),
            STATUS = Pattern.compile("(?s)book-app__pagination-status\">(.*?)</span>"),
            BIO = Pattern.compile("(?s)book-app__author-bio\">(.*?)</div>"),
            OPTION = Pattern.compile("(?s)<option value=\"([^\"]+/chapter/\\d+)/?\"[^>]*>(.*?)</option>");

    private static String get(String url) throws Exception { return Net.text(Net.abs(BASE + "/", url)); }

    private static String one(Pattern p, String h) {
        Matcher m = p.matcher(h);
        return m.find() ? Net.clean(m.group(1).replaceAll("\\s+", " ")) : "";
    }

    /** Titel- oder Autorenliste, Suche, Meistgelesene und Autorenseiten haben denselben Aufbau. */
    public static Page list(String url) throws Exception { return parseList(get(url)); }

    static Page parseList(String h) {
        Page r = new Page();
        Matcher m = ITEM.matcher(h);
        while (m.find()) {
            Matcher l = LINK.matcher(m.group(1));
            if (!l.find()) continue;
            Item i = new Item();
            i.url = Net.abs(BASE + "/", l.group(1));
            i.title = Net.clean(l.group(2).replaceAll("\\s+", " "));
            i.extra = one(META, m.group(1));
            i.author = !i.url.contains("/books/");
            if (i.author && i.extra.matches("\\d+")) i.extra += i.extra.equals("1") ? " Buch" : " Bücher";
            r.items.add(i);
        }
        Matcher b = BIO.matcher(h);
        if (b.find()) r.text = Feeds.htmlToText(b.group(1), null).trim();
        Matcher n = NEXT.matcher(h);
        if (n.find()) r.next = Net.abs(BASE + "/", n.group(1).replace("&#038;", "&").replace("&amp;", "&"));
        r.position = one(STATUS, h);
        return r;
    }

    public static String titles(char letter) { return "/bibliothek/?gl_letter=" + letter; }

    public static String authors(char letter) { return "/autoren/?gl_letter=" + letter; }

    public static final String TOP = "/bibliothek/meistgelesen/";

    public static String search(String q) {
        return "/suche/?gutenberg_search=1&q=" + Net.enc(q) + "&gl_scope%5B%5D=authors&gl_scope%5B%5D=titles";
    }

    public static Book book(String url) throws Exception { return parseBook(url, get(url + "/")); }

    static Book parseBook(String url, String h) throws java.io.IOException {
        Book b = new Book();
        b.url = url;
        b.title = one(Pattern.compile("(?s)book-reader__title\">(.*?)</h1>"), h);
        b.author = one(Pattern.compile("(?s)book-reader__author-link\">(.*?)</a>"), h);
        b.info = one(Pattern.compile("(?s)book-reader__description\">(.*?)</p>"), h);
        Matcher m = OPTION.matcher(h);
        while (m.find()) b.chapters.add(new String[]{m.group(1), Net.clean(m.group(2).replaceAll("\\s+", " "))});
        if (b.chapters.isEmpty() && h.contains("book-reader__chapter-content-wrapper")) b.chapters.add(new String[]{url + "/chapter/1", b.title}); // nur ein Kapitel
        if (b.chapters.isEmpty()) throw new java.io.IOException("Das Buch lässt sich nicht lesen (Aufbau der Webseite geändert?)");
        return b;
    }

    public static String chapter(String url) throws Exception { return parseChapter(get(url + "/")); }

    static String parseChapter(String h) throws java.io.IOException {
        String mark = "book-reader__chapter-content-wrapper\">";
        int a = h.indexOf(mark);
        if (a < 0) throw new java.io.IOException("Kapitel nicht lesbar (Aufbau der Webseite geändert?)");
        int e = h.indexOf("id=\"gl-reading-mode\"", a); // danach steht derselbe Text noch einmal
        if (e < 0) e = h.indexOf("book-reader__navigation", a);
        String t = h.substring(a + mark.length(), e < 0 ? h.length() : h.lastIndexOf('<', e));
        t = Feeds.htmlToText(t.replaceAll("\\s+", " "), null).replaceAll("[ \\t\\u00A0]+", " ").replaceAll(" ?\n ?", "\n").replaceAll("\n{3,}", "\n\n").trim();
        return t.isEmpty() ? "(Dieses Kapitel enthält keinen Text, vermutlich nur ein Bild.)" : t;
    }
}
