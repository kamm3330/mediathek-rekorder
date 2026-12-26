package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import java.util.List;

/**
 * Ein Eintrag im Menü: Ordner, Video, Audio, TV-/Radio-Livestream, Datei (z. B. Aufnahme am Receiver), Aktion,
 * Auswahl (Untermenü als Dialog), Hintergrund-Aufgabe (z. B. Timer setzen) oder nur Hinweis.
 */
public final class Node {
    public enum Kind { FOLDER, VIDEO, AUDIO, LIVE, RADIO, FILE, ACTION, CHOICE, TASK, NOTE }

    /** Läuft im Hintergrund; Rückgabe = Meldung für die Anzeige. */
    public interface Task { String run() throws Exception; }

    /** Lädt die Einträge eines Ordners (im Hintergrund). */
    public interface Loader { List<Node> load() throws Exception; }

    /** Ermittelt die Stream-Adressen eines Videos (im Hintergrund). */
    public interface Resolver { Film resolve() throws Exception; }

    /** Aktion im UI-Thread; true = übergeordnetes Menü neu laden. */
    public interface Action { boolean run(); }

    public final Kind kind;
    public final String title;
    public final String info;
    public final Loader loader;
    public final Resolver resolver;
    public final Action action;
    /** Radio: Stream-Adresse. */
    public final String url;
    /** Zwischenspeicher der geladenen Einträge (nur Ordner). */
    public List<Node> children;
    /** Ordner beim Zurückkehren neu laden (Inhalt kann sich geändert haben, z. B. Gemerktes). */
    public boolean fresh;
    /** Zuletzt gewählte Zeile in diesem Ordner. */
    public int selected = -1;
    /** Diese Zeile beim ersten Öffnen der Liste vorwählen (z. B. laufende Sendung im EPG). */
    public boolean current;
    /** Name für den Player (Livestreams), sonst der Titel. */
    public String label;
    /** Vorschaubild (Adresse) oder null. */
    public String image;
    /** CHOICE: die angebotenen Einträge. */
    public List<Node> options;
    /** TASK: Aufgabe; confirm != null = vorher nachfragen; reload = danach die Liste neu laden. */
    public Task task;
    public String confirm;
    public boolean reload;
    /** Ausführliche Infos, erst beim Anwählen geladen (HBV: Sendungsdetails, Wiki: Artikel); Ergebnis {Text, Bild oder null}. */
    public More more;
    public String moreText, moreImage;
    /** Video: schon ermittelte Streams (beim Laden der Details), damit OK nicht noch einmal abfragt. */
    public Film film;
    /** Freie Angaben des Bereichs (BOOK: Buch und Kapitel). */
    public String[] tag;

    /** Videos/Audios zu diesem Eintrag, die im rechten Bereich laufen können (Tagesschau, YouTube); evtl. erst nach „more“ bekannt. */
    public final List<Media> media = new java.util.ArrayList<>();

    /** Abspielbares zu einem Eintrag: Stream-Adresse (Film zum Speichern/Merken) oder YouTube-Kennung. */
    public static final class Media {
        public final String title, url, youtube;
        public final boolean audio, live;
        public final Film film;

        public Media(String title, String url, String youtube, boolean audio, boolean live, Film film) {
            this.title = title; this.url = url; this.youtube = youtube; this.audio = audio; this.live = live; this.film = film;
        }
    }

    public interface More { String[] load() throws Exception; }

    public Node img(String url) {
        image = url == null || url.trim().isEmpty() ? null : url.trim();
        return this;
    }

    private Node(Kind k, String title, String info, Loader l, Resolver r, Action a, String url) {
        kind = k;
        this.title = title == null ? "" : title.trim();
        this.info = info == null ? "" : info.trim();
        loader = l;
        resolver = r;
        action = a;
        this.url = url;
    }

    public static Node folder(String title, String info, Loader l) { return new Node(Kind.FOLDER, title, info, l, null, null, null); }

    public static Node video(String title, String info, Resolver r) { return new Node(Kind.VIDEO, title, info, null, r, null, null); }

    public static Node audio(String title, String info, Film f) { return new Node(Kind.AUDIO, title, info, null, () -> f, null, null); }

    public static Node radio(String title, String info, String url) { return new Node(Kind.RADIO, title, info, null, null, null, url); }

    /** TV-Livestream (z. B. vom Enigma2-Receiver). */
    public static Node live(String title, String info, String url) { return new Node(Kind.LIVE, title, info, null, null, null, url); }

    public static Node action(String title, String info, Action a) { return new Node(Kind.ACTION, title, info, null, null, a, null); }

    /** Datei zum Abspielen (mit gemerkter Position), z. B. Aufnahme vom Receiver. */
    public static Node file(String title, String info, String url) { return new Node(Kind.FILE, title, info, null, null, null, url); }

    /** OK zeigt die Einträge als Auswahl-Dialog. */
    public static Node choice(String title, String info, List<Node> options) {
        Node n = new Node(Kind.CHOICE, title, info, null, null, null, null);
        n.options = options;
        return n;
    }

    public static Node task(String title, String info, Task t) {
        Node n = new Node(Kind.TASK, title, info, null, null, null, null);
        n.task = t;
        return n;
    }

    public static Node note(String title, String info) { return new Node(Kind.NOTE, title, info, null, null, null, null); }

    /** Ordner mit fester Liste. */
    public static Node menu(String title, String info, List<Node> items) { return folder(title, info, () -> items); }
}
