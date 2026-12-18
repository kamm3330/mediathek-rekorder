package de.mediathek.rekorder;

import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** LIVE-TV: Internet-Livestreams der Sender (Das Erste bis hr), Adressen in den Einstellungen änderbar. */
final class LivePanel extends Panel {
    private TileGrid g;

    LivePanel(HomeActivity a) { super(a); }

    @Override String title() { return "Live-TV"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        g = new TileGrid(a, 160, 128);
        List<TileGrid.Tile> t = new ArrayList<>();
        for (int i = 0; i < Live.KEYS.length; i++) {
            final int n = i;
            TileGrid.Tile x = new TileGrid.Tile(Live.NAMES[i], "Livestream");
            x.res = Live.LOGOS[i];
            x.click = () -> Player.live(a, Live.NAMES[n], Live.url(a, n));
            t.add(x);
        }
        g.set(t);
        p.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: live ansehen (Internet-Stream)      Adressen: Einstellungen → Live-Sender", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() { status(Live.KEYS.length + " Sender"); }

    @Override void focus() { g.grid.requestFocus(); }
}
