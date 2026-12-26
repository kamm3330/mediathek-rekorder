package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Ein Spiel im Vollbild. Zurück öffnet das Spielmenü; der Spielstand wird nach jedem Zug gespeichert. */
public class GameActivity extends BaseActivity {
    static final String[] IDS = {"solitaer", "dame", "muehle", "scrabble", "sudoku", "reversi", "yacht", "2048", "tetris", "blockout", "pacman", "asteroids", "invaders"};
    static final String[] NAMES = {"Solitär", "Dame", "Mühle", "Scrabble", "Sudoku", "Reversi", "Yacht", "2048", "Tetris", "BlockOut", "Pac-Man", "Asteroids", "Space Invaders"};
    static final String[] LEVELS = {"leicht", "mittel", "schwer"};
    private GameView g;

    static void open(Activity a, int i) { a.startActivity(new Intent(a, GameActivity.class).putExtra("game", i)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        int i = Math.max(0, Math.min(IDS.length - 1, getIntent().getIntExtra("game", 0)));
        switch (i) {
            case 0: g = new SolitaireView(this); break;
            case 3: g = new ScrabbleView(this); break;
            case 4: g = new SudokuView(this); break;
            case 6: g = new YachtView(this); break;
            case 7: g = new SlideGameView(this); break;
            case 8: g = new TetrisView(this); break;
            case 9: g = new BlockOutView(this); break;
            case 10: g = new PacmanView(this); break;
            case 11: g = new AsteroidsView(this); break;
            case 12: g = new InvadersView(this); break;
            default: g = new BoardView(this, i);
        }
        setContentView(g);
        g.start();
        g.requestFocus();
    }

    @Override protected void onPause() {
        if (g != null) g.leave();
        super.onPause();
    }

    @Override public boolean onKeyUp(int k, KeyEvent e) { return g.release(k) || super.onKeyUp(k, e); }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (g != null) g.token++;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getRepeatCount() == 0 && !g.back()) menu(true);
            return true;
        }
        if (k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_INFO) { menu(false); return true; }
        if (!g.over() && g.press(k, e.getRepeatCount())) return true;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (ok) {
            if (e.getRepeatCount() > 0) return true;
            if (g.over()) { if (g.ready()) g.newGame(); } else g.key(KeyEvent.KEYCODE_DPAD_CENTER);
            g.invalidate();
            return true;
        }
        if (!g.over() && g.key(k)) { g.invalidate(); return true; }
        return k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT || super.onKeyDown(k, e);
    }

    private void menu(boolean leave) {
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        t.add("Weiterspielen"); r.add(() -> { });
        t.add("Spiel verlassen (Spielstand bleibt)"); r.add(this::finish);
        if (g.canUndo()) { t.add("Zug zurücknehmen"); r.add(g::undo); }
        g.extras(t, r);
        t.add("Neues Spiel"); r.add(() -> {
            if (g.over()) g.newGame();
            else Ui.confirm(this, "Neues Spiel?", "Das laufende Spiel geht verloren.", "Neues Spiel", g::newGame);
        });
        if (g.levels) { t.add("Schwierigkeit: " + LEVELS[g.level] + " …"); r.add(() -> Ui.choose(this, "Schwierigkeit", LEVELS, g.level, g::setLevel)); }
        t.add("Spielregeln und Tasten"); r.add(() -> Ui.message(this, g.name, g.rules()));
        if (g.hasStats()) { t.add("Statistik zurücksetzen"); r.add(() -> Ui.confirm(this, "Statistik zurücksetzen?", "Siege und Rekorde von " + g.name + " werden gelöscht.", "Zurücksetzen", g::clearStats)); }
        Ui.menu(this, g.name, t.toArray(new String[0]), leave ? 1 : 0, i -> { r.get(i).run(); g.invalidate(); });
    }
}
