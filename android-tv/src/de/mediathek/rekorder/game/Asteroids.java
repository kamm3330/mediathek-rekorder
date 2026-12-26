package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Asteroids: Fläche 720×500, an den Rändern geht es gegenüber weiter. */
public final class Asteroids extends Arcade {
    public static final double W = 720, H = 500;
    private static final double[] RADIUS = {11, 22, 40};
    private static final int[] POINTS = {100, 50, 20};

    public static final class Body {
        public double x, y, vx, vy, life;
        /** Brocken: Größe 0–2 und Form; Schuss: seed 1 = vom Ufo. */
        public int size, seed;
        Body(double x, double y, double vx, double vy, double life, int size, int seed) { this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.life = life; this.size = size; this.seed = seed; }
        void move(double dt) { x = wrap(x + vx * dt, W); y = wrap(y + vy * dt, H); }
    }

    public final List<Body> rocks = new ArrayList<>(), shots = new ArrayList<>(), sparks = new ArrayList<>();
    /** Schiff: seed ungenutzt, life = Restzeit unverwundbar. */
    public final Body ship = new Body(W / 2, H / 2, 0, 0, 2.5, 0, 0);
    public Body ufo;
    /** Blickrichtung im Bogenmaß, 0 = rechts. */
    public double angle = -Math.PI / 2;
    public int wave, lives = 3;
    /** > 0: Schiff zerstört, kommt gleich wieder. */
    public double gone;
    public boolean thrust;
    private double reload, pause, ufoIn = 18, ufoShot;
    private int extra = 10000;

    private Asteroids() {}

    public static Asteroids create(java.util.Random r, int skill) {
        Asteroids a = new Asteroids();
        a.rnd = r;
        a.skill = skill;
        a.next();
        return a;
    }

    private static double wrap(double v, double m) { v %= m; return v < 0 ? v + m : v; }

    /** Kürzester Abstand über die Ränder hinweg. */
    private static double dist(Body a, Body b) {
        double x = Math.abs(a.x - b.x), y = Math.abs(a.y - b.y);
        return Math.hypot(Math.min(x, W - x), Math.min(y, H - y));
    }

    public static double radius(Body b) { return RADIUS[b.size]; }

    private void next() {
        wave++;
        for (int i = 0; i < Math.min(9, 2 + skill + wave); i++) {
            Body b = new Body(0, 0, 0, 0, 0, 2, 0);
            do { b.x = rnd.nextDouble() * W; b.y = rnd.nextDouble() * H; } while (dist(b, ship) < 150);
            rock(b.x, b.y, 2);
        }
    }

    private void rock(double x, double y, int size) {
        double d = rnd.nextDouble() * 2 * Math.PI, v = (22 + rnd.nextDouble() * 34) * (1 + .7 * (2 - size)) * (.75 + .2 * skill + .04 * Math.min(8, wave));
        rocks.add(new Body(x, y, Math.cos(d) * v, Math.sin(d) * v, 0, size, rnd.nextInt(1 << 20)));
    }

    private void burst(double x, double y, int n) {
        for (int i = 0; i < n && sparks.size() < 120; i++) {
            double d = rnd.nextDouble() * 2 * Math.PI, v = 20 + rnd.nextDouble() * 90;
            sparks.add(new Body(x, y, Math.cos(d) * v, Math.sin(d) * v, .3 + rnd.nextDouble() * .5, 0, 0));
        }
    }

    @Override public void press(int k) {
        if (over || gone > 0) return;
        if (k == OK || k == DROP) fire();
        else if (k == DOWN) { // Sprung an eine zufällige Stelle
            burst(ship.x, ship.y, 8);
            ship.x = rnd.nextDouble() * W;
            ship.y = rnd.nextDouble() * H;
            ship.vx = ship.vy = 0;
            ship.life = Math.max(ship.life, .5);
        }
    }

    private void fire() {
        int n = 0;
        for (Body s : shots) if (s.seed == 0) n++;
        if (n >= 6 || reload > 0) return;
        double c = Math.cos(angle), s = Math.sin(angle);
        shots.add(new Body(wrap(ship.x + c * 13, W), wrap(ship.y + s * 13, H), ship.vx + c * 380, ship.vy + s * 380, .95, 0, 0));
        reload = .16;
    }

    @Override public void step(double dt, boolean[] held) {
        if (over) return;
        time += dt;
        reload = Math.max(0, reload - dt);
        for (Iterator<Body> i = sparks.iterator(); i.hasNext(); ) { Body b = i.next(); b.move(dt); if ((b.life -= dt) <= 0) i.remove(); }
        for (Iterator<Body> i = shots.iterator(); i.hasNext(); ) { Body b = i.next(); b.move(dt); if ((b.life -= dt) <= 0) i.remove(); }
        for (Body b : rocks) b.move(dt);
        thrust = false;
        if (gone > 0) {
            if ((gone -= dt) <= 0) {
                if (lives <= 0) { gone = 0; over = true; return; }
                ship.x = W / 2; ship.y = H / 2; ship.vx = ship.vy = 0;
                ship.life = 2.5;
                angle = -Math.PI / 2;
                gone = 0;
            }
        } else {
            ship.life = Math.max(0, ship.life - dt);
            if (held[LEFT]) angle -= 4.2 * dt;
            if (held[RIGHT]) angle += 4.2 * dt;
            if (held[OK]) fire();
            thrust = held[UP];
            if (thrust) { ship.vx += Math.cos(angle) * 260 * dt; ship.vy += Math.sin(angle) * 260 * dt; }
            double k = Math.exp(-.45 * dt), v = Math.hypot(ship.vx, ship.vy);
            if (v > 330) k *= 330 / v;
            ship.vx *= k;
            ship.vy *= k;
            ship.move(dt);
        }
        ufo(dt);
        hits();
        if (rocks.isEmpty() && ufo == null && (pause += dt) > 1.5) { pause = 0; next(); }
    }

    private void ufo(double dt) {
        if (ufo == null) {
            if ((ufoIn -= dt) > 0 || rocks.isEmpty()) return;
            boolean l = rnd.nextBoolean();
            // kleines Ufo zielt genauer und bringt mehr Punkte
            ufo = new Body(l ? 0 : W - 1, 40 + rnd.nextDouble() * (H - 80), (l ? 1 : -1) * (70 + 10 * skill), 0, 11, score > 8000 && rnd.nextBoolean() ? 0 : 1, 0);
            ufoShot = 1.2;
            return;
        }
        ufo.move(dt);
        if (rnd.nextDouble() < dt * .8) ufo.vy = (rnd.nextInt(3) - 1) * 55;
        if ((ufo.life -= dt) <= 0) { ufo = null; ufoIn = 16 + rnd.nextDouble() * 12; return; }
        if ((ufoShot -= dt) > 0 || gone > 0) return;
        ufoShot = 1.7 - .3 * skill;
        double d = Math.atan2(ship.y - ufo.y, ship.x - ufo.x) + (rnd.nextDouble() - .5) * (ufo.size == 0 ? .3 : 1.5);
        shots.add(new Body(ufo.x, ufo.y, Math.cos(d) * 230, Math.sin(d) * 230, 1.6, 0, 1));
    }

    private void hits() {
        for (Iterator<Body> i = shots.iterator(); i.hasNext(); ) {
            Body s = i.next();
            if (s.seed == 0 && ufo != null && dist(s, ufo) < 9 + 7 * ufo.size) {
                add(ufo.size == 0 ? 1000 : 200);
                burst(ufo.x, ufo.y, 20);
                ufo = null;
                ufoIn = 16 + rnd.nextDouble() * 12;
                i.remove();
                continue;
            }
            if (s.seed == 1) {
                if (gone <= 0 && ship.life <= 0 && dist(s, ship) < 9) { i.remove(); crash(); }
                continue;
            }
            for (Body r : rocks) if (dist(s, r) < radius(r) + 1) { i.remove(); split(r, true); break; }
        }
        if (gone > 0 || ship.life > 0) return;
        for (Body r : rocks) if (dist(ship, r) < radius(r) * .88 + 7) { split(r, true); crash(); return; }
        if (ufo != null && dist(ship, ufo) < 18) { burst(ufo.x, ufo.y, 20); ufo = null; ufoIn = 20; crash(); }
    }

    private void split(Body r, boolean points) {
        rocks.remove(r);
        if (points) add(POINTS[r.size]);
        burst(r.x, r.y, 5 + 4 * r.size);
        if (r.size > 0) for (int i = 0; i < 2; i++) rock(r.x, r.y, r.size - 1);
    }

    private void add(int n) {
        score += n;
        if (score >= extra) { extra += 10000; lives++; }
    }

    private void crash() {
        burst(ship.x, ship.y, 26);
        lives--;
        gone = 1.6;
    }

    @Override public String save() {
        Out o = new Out().add(score, wave, lives, extra, time, angle, gone, ufoIn, ship.x, ship.y, ship.vx, ship.vy).add(over).add(rocks.size());
        for (Body r : rocks) o.add(r.x, r.y, r.vx, r.vy, r.size, r.seed);
        return o.toString();
    }

    public static Asteroids load(String s) {
        In i = new In(s);
        Asteroids a = new Asteroids();
        a.score = i.integer(); a.wave = i.integer(); a.lives = i.integer(); a.extra = i.integer(); a.time = i.num(); a.angle = i.num(); a.gone = i.num(); a.ufoIn = i.num();
        a.ship.x = i.num(); a.ship.y = i.num(); a.ship.vx = i.num(); a.ship.vy = i.num();
        a.over = i.bool();
        for (int n = i.count(500); n > 0; n--) {
            Body b = new Body(i.num(), i.num(), i.num(), i.num(), 0, i.integer(), i.integer());
            RADIUS[b.size] += 0; // Größe prüfen
            a.rocks.add(b);
        }
        i.done();
        return a;
    }
}
