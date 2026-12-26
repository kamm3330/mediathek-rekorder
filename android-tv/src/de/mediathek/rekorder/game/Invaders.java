package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Space Invaders: Fläche 720×500, 5 Reihen zu 11 Angreifern, vier Bunker. */
public final class Invaders extends Arcade {
    public static final int W = 720, H = 500, COLS = 11, ROWS = 5, SHIPY = 462, GROUND = 484;
    public static final int STEPX = 46, STEPY = 34, AW = 30, AH = 22;
    /** Bunker aus kleinen Klötzen. */
    public static final int SHIELDS = 4, SW = 18, SH = 12, CELL = 4, SHIELDY = 388;

    /** Schuss: kind 0 eigener, 1 Bombe; Explosion: kind = Farbe. */
    public static final class Shot {
        public double x, y, life;
        public int kind;
        Shot(double x, double y, int kind, double life) { this.x = x; this.y = y; this.kind = kind; this.life = life; }
    }

    /** Je Angreifer 1 = lebt; Reihe 0 ist oben. */
    public final int[] alive = new int[COLS * ROWS], shields = new int[SHIELDS * SW * SH];
    public final List<Shot> shots = new ArrayList<>(), booms = new ArrayList<>();
    public double x = W / 2.0, ax, ay;
    public int wave, lives = 3, left, dir = 1;
    /** Schrittzähler für die zwei Bilder der Angreifer. */
    public int beat;
    public double gone, ufo = -1, ufoDir, pause;
    private double tick, bomb = 1, ufoIn = 15, reload;
    private boolean extra;

    private Invaders() {}

    public static Invaders create(java.util.Random r) {
        Invaders i = new Invaders();
        i.rnd = r;
        i.next();
        return i;
    }

    private void next() {
        wave++;
        java.util.Arrays.fill(alive, 1);
        left = alive.length;
        ax = (W - (COLS - 1) * STEPX - AW) / 2.0;
        ay = 52 + Math.min(5, wave - 1) * 18;
        dir = 1;
        shots.clear();
        for (int s = 0; s < SHIELDS; s++) for (int i = 0; i < SW * SH; i++) {
            int cx = i % SW, cy = i / SW, edge = Math.min(cx, SW - 1 - cx);
            boolean hole = edge + cy < 3 || cy > 7 && edge > 4 - (cy > 8 ? 0 : -1);
            shields[s * SW * SH + i] = hole ? 0 : 1;
        }
    }

    public static double shieldX(int s) { return 90 + s * 156; }

    public static int points(int row) { return row == 0 ? 30 : row < 3 ? 20 : 10; }

    @Override public void press(int k) { if (k == OK || k == UP || k == DROP) fire(); }

    private void fire() {
        if (over || gone > 0 || pause > 0 || reload > 0) return;
        int n = 0;
        for (Shot s : shots) if (s.kind == 0) n++;
        if (n >= (skill == 2 ? 1 : 2)) return;
        shots.add(new Shot(x, SHIPY - 10, 0, 0));
        reload = .28;
    }

    @Override public void step(double dt, boolean[] held) {
        if (over) return;
        time += dt;
        reload = Math.max(0, reload - dt);
        for (Iterator<Shot> i = booms.iterator(); i.hasNext(); ) if ((i.next().life -= dt) <= 0) i.remove();
        if (pause > 0) { if ((pause -= dt) <= 0) { pause = 0; next(); } return; }
        if (gone > 0) {
            if ((gone -= dt) > 0) return;
            gone = 0;
            if (lives <= 0) { over = true; return; }
            x = W / 2.0;
            shots.clear();
        }
        if (held[LEFT] != held[RIGHT]) x = Math.max(20, Math.min(W - 20, x + (held[LEFT] ? -1 : 1) * 230 * dt));
        if (held[OK] || held[UP]) fire();
        march(dt);
        if (over || gone > 0) return;
        ufo(dt);
        fly(dt);
        if (left == 0) pause = 1.2;
    }

    /** Je weniger übrig sind, desto schneller rücken sie. */
    private void march(double dt) {
        double every = (.03 + .72 * left / alive.length) * Math.pow(.93, wave - 1) * (1.25 - .25 * skill);
        if ((tick += dt) < every) return;
        tick = 0;
        beat++;
        double lo = 1e9, hi = -1e9, low = 0;
        for (int i = 0; i < alive.length; i++) if (alive[i] != 0) {
            lo = Math.min(lo, ax + i % COLS * STEPX);
            hi = Math.max(hi, ax + i % COLS * STEPX + AW);
            low = Math.max(low, ay + i / COLS * STEPY + AH);
        }
        if (dir > 0 ? hi + 9 > W - 8 : lo - 9 < 8) { dir = -dir; ay += 15; low += 15; } else ax += 9 * dir;
        // Bunker werden überrannt
        for (int i = 0; i < alive.length; i++) if (alive[i] != 0) wipe(ax + i % COLS * STEPX, ay + i / COLS * STEPY, AW, AH);
        if (low >= SHIPY - 6) { lives = 0; crash(); }
    }

    private void wipe(double x, double y, double w, double h) {
        if (y + h < SHIELDY || y > SHIELDY + SH * CELL) return;
        for (int s = 0; s < SHIELDS; s++) for (int i = 0; i < SW * SH; i++) {
            double cx = shieldX(s) + i % SW * CELL, cy = SHIELDY + i / SW * CELL;
            if (cx + CELL > x && cx < x + w && cy + CELL > y && cy < y + h) shields[s * SW * SH + i] = 0;
        }
    }

    private void ufo(double dt) {
        if (ufo < 0) {
            if ((ufoIn -= dt) > 0 || left < 6) return;
            ufoDir = rnd.nextBoolean() ? 1 : -1;
            ufo = ufoDir > 0 ? 0 : W;
            return;
        }
        ufo += ufoDir * 105 * dt;
        if (ufo < 0 || ufo > W) { ufo = -1; ufoIn = 18 + rnd.nextDouble() * 10; }
    }

    private void fly(double dt) {
        if ((bomb -= dt) <= 0 && left > 0) {
            bomb = (.55 + rnd.nextDouble() * .9) * (1.5 - .35 * skill) * Math.pow(.94, wave - 1);
            // Bomben wirft der unterste Angreifer einer Spalte, jede zweite über dem Schiff
            int col = rnd.nextBoolean() ? (int) Math.round((x - ax - AW / 2.0) / STEPX) : rnd.nextInt(COLS), from = -1;
            for (int t = 0; t < COLS && from < 0; t++, col++) for (int r = ROWS - 1; r >= 0; r--) if (alive[r * COLS + Math.floorMod(col, COLS)] != 0) { from = r * COLS + Math.floorMod(col, COLS); break; }
            shots.add(new Shot(ax + from % COLS * STEPX + AW / 2.0, ay + from / COLS * STEPY + AH, 1, 0));
        }
        for (Iterator<Shot> i = shots.iterator(); i.hasNext(); ) {
            Shot s = i.next();
            // in kleinen Schritten, damit nichts übersprungen wird
            double way = (s.kind == 0 ? 520 : 175 + 25 * skill) * dt;
            boolean hit = false;
            for (int n = 0, m = (int) Math.ceil(way / 4); n < m && !hit; n++) { s.y += (s.kind == 0 ? -1 : 1) * way / m; hit = strike(s); }
            if (hit) i.remove();
            if (gone > 0) return;
        }
        // Schuss gegen Bombe
        for (Shot a : new ArrayList<>(shots)) if (a.kind == 0) for (Shot b : new ArrayList<>(shots))
            if (b.kind == 1 && Math.abs(a.x - b.x) < 5 && Math.abs(a.y - b.y) < 10) { shots.remove(a); shots.remove(b); booms.add(new Shot(b.x, b.y, 3, .2)); break; }
    }

    private boolean strike(Shot s) {
        if (s.y < 8 || s.y > GROUND) return true;
        for (int k = 0; k < SHIELDS; k++) {
            int cx = (int) Math.floor((s.x - shieldX(k)) / CELL), cy = (int) Math.floor((s.y - SHIELDY) / CELL);
            if (cx < 0 || cx >= SW || cy < 0 || cy >= SH || shields[(k * SH + cy) * SW + cx] == 0) continue;
            for (int y = Math.max(0, cy - 1); y <= Math.min(SH - 1, cy + 1); y++) for (int z = Math.max(0, cx - 1); z <= Math.min(SW - 1, cx + 1); z++)
                if (y == cy && z == cx || rnd.nextInt(3) > 0) shields[(k * SH + y) * SW + z] = 0;
            return true;
        }
        if (s.kind == 1) {
            if (Math.abs(s.x - x) > 15 || s.y < SHIPY - 6 || s.y > SHIPY + 12) return false;
            lives--;
            crash();
            return true;
        }
        if (ufo >= 0 && Math.abs(s.x - ufo) < 20 && s.y > 18 && s.y < 38) {
            add(50 * (1 + rnd.nextInt(6)));
            booms.add(new Shot(ufo, 28, 1, .5));
            ufo = -1;
            ufoIn = 18 + rnd.nextDouble() * 10;
            return true;
        }
        int c = (int) Math.floor((s.x - ax) / STEPX), r = (int) Math.floor((s.y - ay) / STEPY);
        if (c < 0 || c >= COLS || r < 0 || r >= ROWS || alive[r * COLS + c] == 0) return false;
        double ox = s.x - ax - c * STEPX, oy = s.y - ay - r * STEPY;
        if (ox > AW || oy > AH) return false;
        alive[r * COLS + c] = 0;
        left--;
        add(points(r));
        booms.add(new Shot(ax + c * STEPX + AW / 2.0, ay + r * STEPY + AH / 2.0, 0, .25));
        return true;
    }

    private void add(int n) {
        score += n;
        if (!extra && score >= 1500) { extra = true; lives++; }
    }

    private void crash() {
        booms.add(new Shot(x, SHIPY, 2, 1.2));
        gone = 1.4;
    }

    @Override public String save() {
        return new Out().add(score, wave, lives, x, ax, ay, dir, beat, gone, pause, ufoIn, time).add(extra).add(over).add(alive).add(shields).toString();
    }

    public static Invaders load(String s) {
        In i = new In(s);
        Invaders g = new Invaders();
        g.score = i.integer(); g.wave = i.integer(); g.lives = i.integer(); g.x = i.num(); g.ax = i.num(); g.ay = i.num(); g.dir = i.integer(); g.beat = i.integer();
        g.gone = i.num(); g.pause = i.num(); g.ufoIn = i.num(); g.time = i.num();
        g.extra = i.bool(); g.over = i.bool();
        i.into(g.alive);
        i.into(g.shields);
        i.done();
        for (int a : g.alive) g.left += a;
        return g;
    }
}
