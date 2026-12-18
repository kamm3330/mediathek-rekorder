package de.mediathek.rekorder;

import android.view.KeyEvent;
import android.view.View;

/** Inhalt der rechten Seite der Startseite (ein Menüpunkt der linken Leiste). */
abstract class Panel {
    final HomeActivity a;
    private View view;
    private String status = "";
    /** Eingebettet in einen anderen Bereich (z. B. Liste im TV-Bereich): Status dorthin melden. */
    Panel host;

    Panel(HomeActivity a) { this.a = a; }

    final View view() {
        if (view == null) view = create();
        return view;
    }

    final boolean created() { return view != null; }

    /** Ansicht einmalig aufbauen. */
    protected abstract View create();

    /** Überschrift (oben rechts neben der Uhr). */
    abstract String title();

    /** Wird sichtbar (auch beim ersten Mal; danach z. B. Daten laden). */
    void shown() { }

    void hidden() { }

    /** Startseite kommt wieder in den Vordergrund, während dieser Bereich sichtbar ist. */
    void resume() { }

    void pause() { }

    /** Fokus in den Bereich setzen (► aus der Leiste). */
    abstract void focus();

    /** Zurück innerhalb des Bereichs; false = zur Leiste. */
    boolean back() { return false; }

    /** Weitere Tasten (Kanal ▲▼, Menü …). */
    boolean key(int k, KeyEvent e) { return false; }

    /** Statuszeile oben (rechts, klein). */
    final void status(String s) {
        status = s == null ? "" : s;
        if (host != null) host.status(s);
        else a.statusChanged(this);
    }

    final String status() { return status; }

    /** Ist dieser Bereich gerade sichtbar? */
    final boolean visible() { return host != null ? host.visible() : a.current() == this; }
}
