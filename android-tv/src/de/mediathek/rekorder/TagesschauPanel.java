package de.mediathek.rekorder;

import de.mediathek.rekorder.mdk.Tagesschau;

import java.util.ArrayList;
import java.util.List;

/** Tagesschau: Kacheln für Startseite, Nachrichten, Ressorts, Länder, Sendungen und Suche. */
final class TagesschauPanel extends TilesPanel {
    TagesschauPanel(HomeActivity a) { super(a, "Tagesschau"); }

    @Override List<TileGrid.Tile> tiles() {
        List<TileGrid.Tile> t = new ArrayList<>();
        t.add(tile("Startseite", "Die wichtigsten Themen", R.drawable.ic_home, () -> open(Tagesschau::home)));
        t.add(tile("Nachrichten", "Alle neuen Meldungen", R.drawable.ic_news, () -> open(Tagesschau::news)));
        t.add(tile("Sendungen", "Live, 100 Sekunden, 20 Uhr", R.drawable.ic_tv, () -> open(Tagesschau::channels)));
        t.add(tile("Videos", "Neueste Videos", R.drawable.ic_play, () -> open(() -> Tagesschau.ressort("Videos", "video"))));
        t.add(tile("Regional", "Nach Bundesland", R.drawable.ic_map, () -> open(Tagesschau::regional)));
        t.add(tile("Inland", "Politik in Deutschland", R.drawable.ic_inland, () -> open(() -> Tagesschau.ressort("Inland", "inland"))));
        t.add(tile("Ausland", "Europa und die Welt", R.drawable.ic_globe, () -> open(() -> Tagesschau.ressort("Ausland", "ausland"))));
        t.add(tile("Wirtschaft", "Börse und Verbraucher", R.drawable.ic_money, () -> open(() -> Tagesschau.ressort("Wirtschaft", "wirtschaft"))));
        t.add(tile("Sport", "sportschau.de", R.drawable.ic_sport, () -> open(() -> Tagesschau.ressort("Sport", "sport"))));
        t.add(tile("Wissen", "Forschung, Klima, Gesundheit", R.drawable.ic_science, () -> open(() -> Tagesschau.ressort("Wissen", "wissen"))));
        t.add(tile("Investigativ", "Recherchen, Faktenfinder", R.drawable.ic_detective, () -> open(() -> Tagesschau.ressort("Investigativ", "investigativ"))));
        t.add(tile("Suche", "In allen Meldungen", R.drawable.ic_search, () -> open(() -> searchRoot("tagesschauSearches", "Tagesschau durchsuchen",
                "Durchsucht die Meldungen und Videos von tagesschau.de.", Tagesschau::search))));
        return t;
    }

    @Override String footer() { return "OK: öffnen      Quelle: tagesschau.de"; }
}
