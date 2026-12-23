package de.mediathek.rekorder;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

/**
 * Zweite Spalte in einer Liste: ► springt auf den Wiedergabe-Knopf der Zeile, ◄ zurück.
 * Hoch/Runter bleibt in der Spalte, OK wird von der Liste gemeldet (active() abfragen).
 */
final class PlayColumn {
    private final ListView list;
    private final Runnable play;
    private boolean column;
    /** ► noch einmal, wenn der Wiedergabe-Knopf schon gewählt ist (z. B. zum Vollbild-Knopf). */
    Runnable beyond;

    PlayColumn(ListView l, Runnable play) {
        list = l;
        this.play = play;
        l.setOnKeyListener((v, k, e) -> key(k, e));
        l.setOnFocusChangeListener((v, f) -> { if (!f) column = false; update(); });
    }

    /** Ist gerade der Wiedergabe-Knopf ausgewählt? */
    boolean active() { return column && list.hasFocus(); }

    private boolean key(int k, KeyEvent e) {
        boolean media = k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        if (k != KeyEvent.KEYCODE_DPAD_RIGHT && k != KeyEvent.KEYCODE_DPAD_LEFT && !media) return false;
        // ◄ ohne gewählten Wiedergabe-Knopf: nicht verbrauchen (führt zur linken Menüleiste)
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && !column) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && list.getSelectedItemPosition() >= 0) {
            if (media) { if (e.getRepeatCount() == 0) play.run(); }
            else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && column && beyond != null) { if (e.getRepeatCount() == 0) beyond.run(); }
            else { column = k == KeyEvent.KEYCODE_DPAD_RIGHT; update(); }
        }
        return true;
    }

    /** Knopf für eine Zeile erzeugen. */
    static TextView chip(Context c) {
        TextView t = Ui.text(c, "▶", 16, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setTag("play");
        return t;
    }

    /** Alle sichtbaren Knöpfe neu einfärben. */
    void update() {
        for (int i = 0; i < list.getChildCount(); i++) paint(list.getChildAt(i), list.getFirstVisiblePosition() + i);
    }

    void paint(View row, int pos) {
        TextView t = row.findViewWithTag("play");
        if (t == null) return;
        boolean on = active() && pos == list.getSelectedItemPosition();
        t.setBackground(Ui.shape(list.getContext(), on ? Ui.ACCENT : Ui.BTN, 0));
        t.setTextColor(on ? Ui.ON_ACCENT : Ui.TEXT);
    }
}
