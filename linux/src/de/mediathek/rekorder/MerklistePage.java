package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.TxtLists;

import java.awt.Component;

/** Gemerkte Filme, dargestellt wie die Trefferliste der Suche. */
final class MerklistePage extends App.Page {
    private final FilmList fl = new FilmList();
    private final Ui.Label info;
    private final Runnable listener = this::reload;

    MerklistePage() {
        Lin top = Lin.row();
        top.add(new Ui.Label("★ Merkliste", 26, Ui.TEXT, true), -2, -2, 0, 0, 0, 20, 0);
        info = new Ui.Label("", 14, Ui.MUTED, false);
        info.right = true;
        top.add(info, 0, -2, 1, 0, 0, 0, 0);
        add(top, -1, -2, 0, 0, 0, 0, 10);
        fl.list.empty = "Die Merkliste ist leer.\n\nIn der Trefferliste einen Film auswählen und OK lang drücken (oder Taste M), "
                + "oder in der Filmansicht „☆ Merken“ wählen.";
        fl.onLong = this::askRemove;
        add(fl.body, -1, 0, 1, 0, 0, 0, 0);
        add(new Ui.Label("OK: Speichern      ► dann OK (oder P): Abspielen      OK lang (oder M): von der Merkliste entfernen      Zurück: zur Suche",
                13, Ui.MUTED, false), -1, -2, 0, 0, 6, 0, 0);
    }

    @Override Component firstFocus() { return fl.list; }

    @Override void shown() {
        TxtSync.listen(listener);
        reload();
        TxtSync.syncIfDue();
    }

    @Override void hidden() { TxtSync.unlisten(listener); }

    private void reload() {
        int sel = Math.max(0, fl.list.selected);
        fl.list.setItems(Merkliste.all(), sel);
        fl.refresh();
        int n = fl.films.size();
        String where = Prefs.targetReady() ? (Prefs.local() ? Prefs.localDir().getAbsolutePath() : Prefs.config().cleanDir())
                + "/" + TxtLists.WATCH_FILE : "nur auf diesem Gerät";
        String err = TxtSync.lastError;
        info.setText(n + (n == 1 ? " Film" : " Filme") + " · " + where + (err.isEmpty() ? "" : " · nicht gespeichert: " + err));
    }

    private void askRemove(int i) {
        Film f = fl.films.get(i);
        Dialogs.confirm("Von der Merkliste entfernen?", "„" + f.title + "“\n" + FilmList.meta(f, " · "), "Entfernen", () -> {
            Merkliste.remove(f);
            App.toast("Von der Merkliste entfernt");
            reload();
        });
    }
}
