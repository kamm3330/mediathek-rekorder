package de.mediathek.rekorder;

import android.graphics.Canvas;

import de.mediathek.rekorder.game.Tetris;

/** Tetris. */
final class TetrisView extends ArcadeView<Tetris> {
    private static final int[] COLORS = {0xFF35C6E8, 0xFF4A72E8, 0xFFF0963A, 0xFFF2CF3B, 0xFF5CC95A, 0xFFB065E0, 0xFFE8504A};
    private static final float S = 25, X = 251, Y = 20;

    TetrisView(GameActivity a) { super(a, 8); }

    @Override Tetris create() { return Tetris.create(rnd); }
    @Override Tetris load(String s) { return Tetris.load(s); }

    private void stone(Canvas c, float x, float y, float s, int color) {
        box(c, x + .7f, y + .7f, s - 1.4f, s - 1.4f, 3, shade(color, .72));
        box(c, x + 3, y + 2.4f, s - 6, s - 6.4f, 2, color);
    }

    @Override void draw(Canvas c, float sx) {
        box(c, X - 5, Y - 5, 10 * S + 10, 20 * S + 10, 6, 0xFF3A4650);
        box(c, X, Y, 10 * S, 20 * S, 0, 0xFF0B0F14);
        for (int i = 1; i < 10; i++) line(c, X + i * S, Y, X + i * S, Y + 20 * S, 1, 0xFF18202A);
        for (int i = 1; i < 20; i++) line(c, X, Y + i * S, X + 10 * S, Y + i * S, 1, 0xFF18202A);
        for (int r = Tetris.HIDDEN; r < Tetris.H; r++) {
            boolean blink = g.flash > 0 && g.full(r) && (int) (g.flash * 20) % 2 == 0;
            for (int i = 0; i < Tetris.W; i++) {
                int v = g.b[r * Tetris.W + i];
                if (v > 0) stone(c, X + i * S, Y + (r - Tetris.HIDDEN) * S, S, blink ? 0xFFFFFFFF : COLORS[v - 1]);
            }
        }
        if (g.flash <= 0 && !g.over) {
            int ghost = g.ghost(), col = COLORS[g.piece];
            Tetris.each(g.piece, g.turn, (x, y) -> { if (ghost + y >= Tetris.HIDDEN) frame(c, X + (g.x + x) * S + 2, Y + (ghost + y - Tetris.HIDDEN) * S + 2, S - 4, S - 4, 3, 1.5f, col & 0x99FFFFFF); });
            Tetris.each(g.piece, g.turn, (x, y) -> { if (g.y + y >= Tetris.HIDDEN) stone(c, X + (g.x + x) * S, Y + (g.y + y - Tetris.HIDDEN) * S, S, col); });
        }
        left(c, "Nächste", 540, 32, 14, Ui.MUTED, false);
        for (int n = 0; n < 3; n++) {
            float s = n == 0 ? 22 : 16, y0 = n == 0 ? 52 : 74 + n * 58;
            int k = g.next[n];
            Tetris.each(k, 0, (x, y) -> stone(c, 540 + x * s, y0 + (k == 0 ? y - .5f : y) * s, s, COLORS[k]));
        }
        side(c, sx, points() + "\nZeilen: " + g.lines + "\nLevel: " + g.level(), "◄ ►: schieben\n▲: drehen\n▼: schneller\nOK: fallen lassen");
    }

    @Override String rules() {
        return "Fallende Steine so drehen und schieben, dass volle Zeilen entstehen. Volle Zeilen verschwinden; je mehr auf einmal, desto mehr Punkte (4 Zeilen: 800 × Level).\n\n"
                + "◄ ► schieben (halten: schnell), ▲ drehen, ▼ schneller fallen, OK sofort fallen lassen. Der helle Umriss zeigt, wo der Stein landet.\n\n"
                + "Alle 10 Zeilen steigt das Level und damit das Tempo. Die Stufe legt das Anfangstempo fest. Das Spiel endet, wenn oben kein Platz mehr ist.\n\nPause: Zurück oder ⏯.";
    }
}
