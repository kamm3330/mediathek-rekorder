package de.mediathek.rekorder;

import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.TxtLists;

/** Favoriten = Merkliste (Merkliste.txt im Aufnahme-Ordner), dargestellt wie die Trefferliste. */
final class FavoritesPanel extends Panel {
    private FilmList fl;
    private TextView empty;
    private final Runnable listener = this::reload;

    FavoritesPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Favoriten"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        empty = Ui.text(a, "Die Merkliste ist leer.\n\nIn der Mediathek einen Film auswählen und OK lang drücken "
                + "(oder in der Filmansicht „☆ Merken“ wählen).", 16, Ui.MUTED, false);
        p.addView(empty, Ui.lp(a, -1, -2, 0, 0, 10, 0, 0));
        fl = new FilmList(a, 2f);
        fl.onLong = this::askRemove;
        p.addView(fl.body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: Speichern      ► dann OK: Abspielen      ►►: Vollbild-Text      OK lang: aus den Favoriten entfernen", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() {
        TxtSync.listen(listener);
        reload();
        TxtSync.syncIfDue(a);
    }

    @Override void hidden() { TxtSync.unlisten(listener); }

    @Override void resume() { reload(); }

    @Override void focus() { if (!fl.films.isEmpty()) fl.list.requestFocus(); }

    private void reload() {
        int sel = Math.max(0, fl.list.getSelectedItemPosition());
        fl.films.clear();
        fl.films.addAll(Merkliste.all(a));
        fl.refresh();
        if (!fl.films.isEmpty()) {
            fl.list.setSelection(Math.min(sel, fl.films.size() - 1));
            fl.detail(Math.max(0, fl.list.getSelectedItemPosition()));
        }
        int n = fl.films.size();
        empty.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
        fl.body.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
        String where = Prefs.targetReady(a) ? (Prefs.local(a) ? Prefs.localDir().getAbsolutePath()
                : Prefs.config(a).cleanDir()) + "/" + TxtLists.WATCH_FILE : "nur auf diesem Gerät";
        String err = TxtSync.lastError;
        status(n + (n == 1 ? " Film" : " Filme") + " · " + where + (err.isEmpty() ? "" : " · nicht gespeichert: " + err));
    }

    private void askRemove(int i) {
        Film f = fl.films.get(i);
        Ui.confirm(a, "Aus den Favoriten entfernen?", "„" + f.title + "“\n" + FilmList.meta(f, " · "), "Entfernen", () -> {
            Merkliste.remove(a, f);
            Toast.makeText(a, "Aus den Favoriten entfernt", Toast.LENGTH_SHORT).show();
            reload();
        });
    }

    @Override boolean key(int k, KeyEvent e) { return fl.key(k); }
}
