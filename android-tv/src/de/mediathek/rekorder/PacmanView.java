package de.mediathek.rekorder;

import android.graphics.Canvas;

import de.mediathek.rekorder.game.Pacman;

/** Pac-Man. */
final class PacmanView extends ArcadeView<Pacman> {
    private static final int[] GHOSTS = {0xFFFF3B30, 0xFFFFA6D8, 0xFF38D6E8, 0xFFFFA940};
    private static final float S = 24, X = 124, Y = 6;
    private static final int WALL = 0xFF2F5BFF;

    PacmanView(GameActivity a) { super(a, 10); }

    @Override Pacman create() { return Pacman.create(rnd); }
    @Override Pacman load(String s) { return Pacman.load(s); }

    private static float sx(double x) { return (float) (X + (x + .5) * S); }
    private static float sy(double y) { return (float) (Y + (y + .5) * S); }

    @Override void draw(Canvas c, float side) {
        box(c, X - 4, Y - 4, Pacman.W * S + 8, Pacman.H * S + 8, 6, 0xFF05070C);
        boolean blink = g.won > 0 && (int) (g.won * 6) % 2 == 0;
        maze(c, blink ? 0xFFFFFFFF : WALL);
        for (int i = 0; i < g.dots.length; i++) {
            if (g.dots[i] == 0) continue;
            if (g.dots[i] == 1) disc(c, sx(i % Pacman.W), sy(i / Pacman.W), 2.6f, 0xFFFFD9B0);
            else if ((int) (g.time * 4) % 2 == 0) disc(c, sx(i % Pacman.W), sy(i / Pacman.W), 7, 0xFFFFD9B0);
        }
        if (g.fruit > 0) {
            float x = sx(10), y = sy(12);
            line(c, x - 4, y + 3, x + 3, y - 9, 2, 0xFF5CC95A);
            line(c, x + 5, y + 4, x + 3, y - 9, 2, 0xFF5CC95A);
            disc(c, x - 5, y + 4, 5, 0xFFE83A3A);
            disc(c, x + 5, y + 5, 5, 0xFFE83A3A);
        }
        c.save();
        c.clipRect(X, Y, X + Pacman.W * S, Y + Pacman.H * S);
        if (g.won <= 0 && g.dying <= 0) for (int i = 0; i < 4; i++) ghost(c, i);
        if (!g.over) pac(c);
        c.restore();
        if (g.shown > 0) mid(c, String.valueOf(g.gain), sx(g.gainX), sy(g.gainY) - 14, 14, 0xFF6FF0FF, true);
        for (int i = 0; i < Math.min(g.lives - 1, 6); i++) { p.setColor(0xFFFFD83B); c.drawArc(30, 470 - i * 34, 56, 496 - i * 34, 30, 300, true, p); }
        side(c, side, points() + "\nLevel: " + g.level + "\nLeben: " + g.lives, "Pfeiltasten: Richtung\n(gilt ab der nächsten\nAbzweigung)");
    }

    /** Wände als Linien entlang der Gänge. */
    private void maze(Canvas c, int color) {
        for (int y = 0; y < Pacman.H; y++) for (int x = 0; x < Pacman.W; x++) {
            float l = X + x * S, t = Y + y * S;
            if (Pacman.door(x, y)) { box(c, l, t + S / 2 - 2, S, 4, 0, 0xFFFFA6D8); continue; }
            if (!Pacman.wall(x, y)) continue;
            boolean w = x > 0 && Pacman.wall(x - 1, y), e = x < Pacman.W - 1 && Pacman.wall(x + 1, y), n = y > 0 && Pacman.wall(x, y - 1), s = y < Pacman.H - 1 && Pacman.wall(x, y + 1);
            box(c, l + (w ? 0 : 4), t + (n ? 0 : 4), S - (w ? 0 : 4) - (e ? 0 : 4), S - (n ? 0 : 4) - (s ? 0 : 4), 0, shade(color, .28));
            float a = l + (w ? 0 : 4), b = l + S - (e ? 0 : 4), o = t + (n ? 0 : 4), u = t + S - (s ? 0 : 4);
            if (!n) line(c, a, t + 4, b, t + 4, 2, color);
            if (!s) line(c, a, t + S - 4, b, t + S - 4, 2, color);
            if (!w) line(c, l + 4, o, l + 4, u, 2, color);
            if (!e) line(c, l + S - 4, o, l + S - 4, u, 2, color);
        }
    }

    private void pac(Canvas c) {
        float x = sx(g.pac.px()), y = sy(g.pac.py()), r = 11, open = g.moving() ? (float) (24 + 22 * Math.sin(g.time * 22)) : 24;
        if (g.dying > 0) open = (float) Math.min(179, 24 + (1.4 - g.dying) * 130);
        int[] turn = {270, 90, 180, 0};
        p.setColor(0xFFFFD83B);
        c.drawArc(x - r, y - r, x + r, y + r, (g.dying > 0 ? 270 : turn[g.pac.dir]) + open, 360 - 2 * open, true, p);
    }

    private void ghost(Canvas c, int i) {
        Pacman.Ghost h = g.ghosts[i];
        float x = sx(h.px()), y = sy(h.py());
        boolean eyes = h.state == Pacman.EYES;
        if (!eyes) {
            int color = !h.scared ? GHOSTS[i] : g.power < 2 && (int) (g.power * 6) % 2 == 0 ? 0xFFF0F0FF : 0xFF2A3CE0;
            p.setColor(color);
            path.rewind();
            path.addArc(x - 10, y - 11, x + 10, y + 9, 180, 180);
            float wave = (int) (g.time * 8) % 2 == 0 ? 0 : 3;
            path.lineTo(x + 10, y + 10);
            path.lineTo(x + 6.7f, y + 7 + wave);
            path.lineTo(x + 3.3f, y + 10);
            path.lineTo(x, y + 7 + wave);
            path.lineTo(x - 3.3f, y + 10);
            path.lineTo(x - 6.7f, y + 7 + wave);
            path.lineTo(x - 10, y + 10);
            path.close();
            c.drawPath(path, p);
            if (h.scared) {
                disc(c, x - 4, y - 2, 2, 0xFFFFD9B0);
                disc(c, x + 4, y - 2, 2, 0xFFFFD9B0);
                for (int k = 0; k < 4; k++) line(c, x - 6 + k * 3, y + (k % 2 == 0 ? 5 : 3), x - 3 + k * 3, y + (k % 2 == 0 ? 3 : 5), 1.4f, 0xFFFFD9B0);
                return;
            }
        }
        float ex = h.dir == 2 ? -1.6f : h.dir == 3 ? 1.6f : 0, ey = h.dir == 0 ? -1.8f : h.dir == 1 ? 1.8f : 0;
        for (int k = -1; k <= 1; k += 2) {
            disc(c, x + k * 4, y - 2.5f, 3.4f, 0xFFFFFFFF);
            disc(c, x + k * 4 + ex, y - 2.5f + ey, 1.8f, 0xFF1B2BC0);
        }
    }

    @Override String rules() {
        return "Alle Punkte im Labyrinth fressen, ohne erwischt zu werden. Die Pfeiltasten geben die Richtung vor; sie gilt ab der nächsten Abzweigung, die Taste muss nicht gehalten werden.\n\n"
                + "Die vier großen Punkte machen die Geister kurz wehrlos (blau). Gefressen bringen sie 200, 400, 800 und 1600 Punkte. Kirschen gibt es zweimal je Level. "
                + "Der Gang links und rechts führt auf die andere Seite; dort sind Geister langsamer.\n\nDrei Leben, eines dazu bei 10.000 Punkten. Mit jedem Level werden die Geister schneller.\n\nPause: Zurück oder ⏯.";
    }
}
