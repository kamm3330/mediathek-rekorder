package de.mediathek.rekorder;

import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/** Games: Kacheln, Start im Vollbild. */
final class GamesPanel extends Panel {
    private static final int[] ICONS = {R.drawable.game_solitaer, R.drawable.game_dame, R.drawable.game_muehle, R.drawable.game_scrabble,
            R.drawable.game_sudoku, R.drawable.game_reversi, R.drawable.game_yacht, R.drawable.game_2048,
            R.drawable.game_tetris, R.drawable.game_blockout, R.drawable.game_pacman, R.drawable.game_asteroids, R.drawable.game_invaders};
    private static final String[] SUBS = {"Kartenspiel", "gegen den Computer", "gegen den Computer", "gegen den Computer", "Zahlenrätsel", "gegen den Computer",
            "Würfelspiel", "Zahlen schieben", "Steine stapeln", "Tetris in 3D", "Punkte fressen", "Weltraum", "Außerirdische abwehren"};
    private TileGrid g;

    GamesPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Games"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        g = new TileGrid(a, 170, 150);
        List<TileGrid.Tile> t = new ArrayList<>();
        for (int i = 0; i < ICONS.length; i++) {
            final int n = i;
            TileGrid.Tile x = new TileGrid.Tile(GameActivity.NAMES[i], SUBS[i]);
            x.res = ICONS[i];
            x.click = () -> GameActivity.open(a, n);
            t.add(x);
        }
        g.set(t);
        p.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: spielen (angefangene Spiele gehen weiter)      Im Spiel: Zurück öffnet das Menü mit Regeln, Stufe und „Neues Spiel“", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() { status(ICONS.length + " Games"); }

    @Override void focus() { g.grid.requestFocus(); }
}
