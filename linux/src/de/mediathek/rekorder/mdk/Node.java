package de.mediathek.rekorder.mdk;

import de.mediathek.rekorder.core.Film;

import java.util.List;

/** Ein Eintrag im Textmenü: Ordner, Video, Audio, TV-/Radio-Livestream, Aktion oder nur Hinweis. */
public final class Node {
    public enum Kind { FOLDER, VIDEO, AUDIO, LIVE, RADIO, ACTION, NOTE }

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
    /** Zuletzt gewählte Zeile in diesem Ordner. */
    public int selected = -1;
    /** Diese Zeile beim ersten Öffnen der Liste vorwählen (z. B. laufende Sendung im EPG). */
    public boolean current;
    /** Name für den Player (Livestreams), sonst der Titel. */
    public String label;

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

    public static Node note(String title, String info) { return new Node(Kind.NOTE, title, info, null, null, null, null); }

    /** Ordner mit fester Liste. */
    public static Node menu(String title, String info, List<Node> items) { return folder(title, info, () -> items); }
}
