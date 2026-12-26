package de.mediathek.rekorder;

import android.graphics.Canvas;

import de.mediathek.rekorder.game.Invaders;

/** Space Invaders. */
final class InvadersView extends ArcadeView<Invaders> {
    private static final float X = 16, Y = 20;
    /** Eigene Pixelbilder, je zwei Haltungen; linke Hälfte, die rechte ist gespiegelt (letzte Spalte doppelt). */
    private static final String[][] SHAPES = {
            {"...##|..###|.####|##.##|#####|..#.#|.#...|#.#..", "...##|..###|.####|##.##|#####|.#.##|#....|.#..."},
            {"..#...|#..#..|#.####|###.##|######|.#####|..#...|.#....", "..#...|...#..|..####|.##.##|######|#.####|#.#...|...##."},
            {"....##|.#####|######|###..#|######|..##..|.##.##|##....", "....##|.#####|######|###..#|######|...##.|..##.#|...##."}};
    private static final int[] COLORS = {0xFFFF6BD6, 0xFF6BE0FF, 0xFF7BEB6B};

    InvadersView(GameActivity a) { super(a, 12); }

    @Override Invaders create() { return Invaders.create(rnd); }
    @Override Invaders load(String s) { return Invaders.load(s); }

    @Override void draw(Canvas c, float side) {
        box(c, X, Y, Invaders.W, Invaders.H, 6, 0xFF05070C);
        c.save();
        c.clipRect(X, Y, X + Invaders.W, Y + Invaders.H);
        c.translate(X, Y);
        line(c, 0, Invaders.GROUND, Invaders.W, Invaders.GROUND, 2, 0xFF7BEB6B);
        for (int i = 0; i < g.alive.length; i++) {
            if (g.alive[i] == 0) continue;
            int r = i / Invaders.COLS, k = r == 0 ? 0 : r < 3 ? 1 : 2;
            alien(c, SHAPES[k][g.beat % 2], (float) (g.ax + i % Invaders.COLS * Invaders.STEPX), (float) (g.ay + r * Invaders.STEPY), COLORS[k]);
        }
        p.setColor(0xFF7BEB6B);
        for (int s = 0; s < Invaders.SHIELDS; s++) for (int i = 0; i < Invaders.SW * Invaders.SH; i++) {
            if (g.shields[s * Invaders.SW * Invaders.SH + i] == 0) continue;
            float x = (float) Invaders.shieldX(s) + i % Invaders.SW * Invaders.CELL, y = Invaders.SHIELDY + i / Invaders.SW * Invaders.CELL;
            c.drawRect(x, y, x + Invaders.CELL + .3f, y + Invaders.CELL + .3f, p);
        }
        if (g.ufo >= 0) {
            float x = (float) g.ufo;
            poly(c, 0, BAD, x - 20, 30, x - 9, 22, x + 9, 22, x + 20, 30, x + 10, 36, x - 10, 36);
            for (int k = -1; k <= 1; k++) disc(c, x + k * 9, 30, 2, 0xFF05070C);
        }
        for (Invaders.Shot s : g.shots) {
            float x = (float) s.x, y = (float) s.y;
            if (s.kind == 0) line(c, x, y, x, y + 11, 3, 0xFFFFFFFF);
            else { // Blitz
                float d = (int) (g.time * 12) % 2 == 0 ? 3 : -3;
                for (int k = 0; k < 3; k++) line(c, x + (k % 2 == 0 ? -d : d), y - 12 + k * 4, x + (k % 2 == 0 ? d : -d), y - 8 + k * 4, 2, 0xFFFFC766);
            }
        }
        for (Invaders.Shot b : g.booms) {
            int n = b.kind == 2 ? 14 : 8;
            double r = b.kind == 2 ? 26 : b.kind == 3 ? 7 : 15;
            for (int k = 0; k < n; k++) {
                double a = k * 2 * Math.PI / n + b.life * 3;
                line(c, b.x + Math.cos(a) * r * .4, b.y + Math.sin(a) * r * .4, b.x + Math.cos(a) * r, b.y + Math.sin(a) * r, 2.4f, b.kind == 2 ? 0xFFFF8A3B : 0xFFFFFFFF);
            }
        }
        if (g.gone <= 0 && !g.over) cannon(c, (float) g.x, Invaders.SHIPY, 1);
        for (int i = 0; i < Math.min(g.lives - 1, 6); i++) cannon(c, 20 + i * 28, 16, .6f);
        c.restore();
        side(c, side, points() + "\nWelle: " + g.wave + "\nLeben: " + g.lives, "◄ ►: fahren (halten)\nOK oder ▲: schießen\n(halten: Dauerfeuer)");
    }

    private void cannon(Canvas c, float x, float y, float s) {
        box(c, x - 15 * s, y, 30 * s, 12 * s, 3 * s, 0xFF8FE3FF);
        box(c, x - 5 * s, y - 5 * s, 10 * s, 7 * s, 2 * s, 0xFF8FE3FF);
        box(c, x - 1.6f * s, y - 9 * s, 3.2f * s, 6 * s, 0, 0xFF8FE3FF);
    }

    private void alien(Canvas c, String shape, float x, float y, int color) {
        int half = shape.indexOf('|'), w = 2 * half - 1;
        float s = 2.6f, x0 = x + (Invaders.AW - w * s) / 2;
        p.setColor(color);
        for (int i = 0; i < shape.length(); i++) {
            if (shape.charAt(i) != '#') continue;
            int cx = i % (half + 1), cy = i / (half + 1);
            float a = x0 + cx * s, b = x0 + (w - 1 - cx) * s, t = y + cy * s;
            c.drawRect(a, t, a + s + .2f, t + s + .2f, p);
            if (cx < half - 1) c.drawRect(b, t, b + s + .2f, t + s + .2f, p);
        }
    }

    @Override String rules() {
        return "Die Angreifer rücken Schritt für Schritt vor und werden schneller, je weniger übrig sind. Alle abschießen, bevor sie unten ankommen.\n\n"
                + "◄ ► fahren (halten), OK oder ▲ schießen (halten: Dauerfeuer). Es sind höchstens zwei eigene Schüsse zugleich unterwegs, auf „schwer“ einer.\n\n"
                + "Obere Reihe 30, mittlere 20, untere 10 Punkte, das Ufo 50 bis 300. Die vier Bunker schützen, bröckeln aber auch durch eigene Schüsse.\n\nDrei Leben, eines dazu bei 1500 Punkten.\n\nPause: Zurück oder ⏯.";
    }
}
