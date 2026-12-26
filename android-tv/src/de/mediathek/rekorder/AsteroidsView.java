package de.mediathek.rekorder;

import android.graphics.Canvas;

import java.util.Random;

import de.mediathek.rekorder.game.Asteroids;

/** Asteroids im Stil der Vektorgrafik. */
final class AsteroidsView extends ArcadeView<Asteroids> {
    private static final float X = 16, Y = 20;
    private static final int LINE = 0xFFE4F2FF;
    private final Random form = new Random();

    AsteroidsView(GameActivity a) { super(a, 11); }

    @Override Asteroids create() { return Asteroids.create(rnd, level); }
    @Override Asteroids load(String s) { return Asteroids.load(s); }

    @Override void draw(Canvas c, float side) {
        float w = (float) Asteroids.W, h = (float) Asteroids.H;
        box(c, X, Y, w, h, 6, 0xFF05070C);
        c.save();
        c.clipRect(X, Y, X + w, Y + h);
        c.translate(X, Y);
        form.setSeed(7);
        for (int i = 0; i < 60; i++) disc(c, form.nextFloat() * w, form.nextFloat() * h, .8f, 0xFF4A5666);
        for (Asteroids.Body b : g.rocks) rock(c, b);
        for (Asteroids.Body b : g.shots) disc(c, (float) b.x, (float) b.y, 2.4f, b.seed == 1 ? BAD : 0xFFFFFFFF);
        for (Asteroids.Body b : g.sparks) disc(c, (float) b.x, (float) b.y, 1.4f, 0xFFFFC766);
        if (g.ufo != null) ufo(c);
        if (g.gone <= 0 && !g.over && (g.ship.life <= 0 || (int) (g.ship.life * 8) % 2 == 0)) ship(c, (float) g.ship.x, (float) g.ship.y, g.angle, g.thrust && (int) (g.time * 20) % 2 == 0);
        for (int i = 0; i < Math.min(g.lives - (g.gone > 0 ? 0 : 1), 8); i++) ship(c, 18 + i * 20, 20, -Math.PI / 2, false);
        c.restore();
        side(c, side, points() + "\nWelle: " + g.wave + "\nSchiffe: " + g.lives, "◄ ►: drehen\n▲: Schub\nOK: schießen (halten)\n▼: Sprung");
    }

    /** Am Rand auch auf der Gegenseite zeichnen. */
    private void rock(Canvas c, Asteroids.Body b) {
        float r = (float) Asteroids.radius(b), w = (float) Asteroids.W, h = (float) Asteroids.H;
        form.setSeed(b.seed);
        float[] v = new float[22];
        double turn = g.time * (form.nextDouble() - .5) * 1.4;
        for (int i = 0; i < 11; i++) {
            double a = turn + i * 2 * Math.PI / 11, q = r * (.74 + .34 * form.nextDouble());
            v[2 * i] = (float) (Math.cos(a) * q);
            v[2 * i + 1] = (float) (Math.sin(a) * q);
        }
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            float x = (float) b.x + dx * w, y = (float) b.y + dy * h;
            if (x < -r * 1.1f || x > w + r * 1.1f || y < -r * 1.1f || y > h + r * 1.1f) continue;
            c.save();
            c.translate(x, y);
            poly(c, 0, 0xFF161C24, v);
            poly(c, 1.8f, LINE, v);
            c.restore();
        }
    }

    private void ship(Canvas c, float x, float y, double angle, boolean flame) {
        c.save();
        c.translate(x, y);
        c.rotate((float) Math.toDegrees(angle));
        if (flame) poly(c, 1.8f, 0xFFFFB02E, -7, -4, -17, 0, -7, 4);
        poly(c, 2, 0xFF8FE3FF, 13, 0, -9, -8, -5, 0, -9, 8);
        c.restore();
    }

    private void ufo(Canvas c) {
        float s = g.ufo.size == 0 ? .6f : 1;
        c.save();
        c.translate((float) g.ufo.x, (float) g.ufo.y);
        c.scale(s, s);
        poly(c, 2, BAD, -18, 2, -7, -5, 7, -5, 18, 2, 8, 9, -8, 9);
        poly(c, 2, BAD, -7, -5, -4, -11, 4, -11, 7, -5);
        line(c, -18, 2, 18, 2, 2, BAD);
        c.restore();
    }

    @Override String rules() {
        return "Alle Brocken zerschießen, ohne getroffen zu werden. Große zerfallen in zwei mittlere, mittlere in zwei kleine (20, 50, 100 Punkte). Was an einem Rand hinausfliegt, kommt gegenüber wieder herein.\n\n"
                + "◄ ► drehen, ▲ Schub (das Schiff gleitet weiter), OK schießen (halten: Dauerfeuer), ▼ Sprung an eine zufällige Stelle – hilft in der Not, kann aber danebengehen.\n\n"
                + "Das Ufo schießt zurück und bringt 200, das kleine 1000 Punkte. Drei Schiffe, eines dazu alle 10.000 Punkte.\n\nPause: Zurück oder ⏯.";
    }
}
