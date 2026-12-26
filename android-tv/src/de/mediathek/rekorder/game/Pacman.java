package de.mediathek.rekorder.game;

/** Pac-Man in einem eigenen Labyrinth (21×22 Felder), vier Geister mit unterschiedlichem Verhalten. */
public final class Pacman extends Arcade {
    public static final int W = 21, H = 22;
    /** Linke Hälfte samt Mittelspalte, die rechte ist gespiegelt. o = Kraftpille, - = Tür. */
    private static final String[] HALF = {
            "###########",
            "#.........#",
            "#.###.###.#",
            "#o###.###.#",
            "#..........",
            "#.###.#.###",
            "#.....#...#",
            "#####.###.#",
            "#####.#....",
            "#####.#.##-",
            "     . .#  ",
            "#####.#.###",
            "#####.#....",
            "#####.#.###",
            "#.........#",
            "#.###.###.#",
            "#o..#......",
            "###.#.#.###",
            "#.....#...#",
            "#.#######.#",
            "#..........",
            "###########"};
    private static final int DOORX = 10, OUTY = 8, HOMEY = 10, STARTY = 16, FRUITY = 12;
    private static final int[] DX = {0, 0, -1, 1}, DY = {-1, 1, 0, 0};

    public static boolean wall(int x, int y) { return ch(x, y) == '#'; }
    public static boolean door(int x, int y) { return ch(x, y) == '-'; }
    private static char ch(int x, int y) {
        x = Math.floorMod(x, W);
        return y < 0 || y >= H ? '#' : HALF[y].charAt(x < 11 ? x : 20 - x);
    }

    /** Figur auf dem Weg von x/y in Richtung dir, t = Anteil 0–1. */
    public static class Actor {
        public int x, y, dir = LEFT;
        public double t;
        public double px() { return x + DX[dir] * t; }
        public double py() { return y + DY[dir] * t; }
        void set(int x, int y, int dir) { this.x = x; this.y = y; this.dir = dir; t = 0; }
        void reverse() {
            if (t > 0) { x = Math.floorMod(x + DX[dir], W); y += DY[dir]; t = 1 - t; }
            dir ^= 1;
        }
    }

    public static final int HOME = 0, LEAVE = 1, HUNT = 2, EYES = 3;
    public static final class Ghost extends Actor {
        public int state;
        public boolean scared;
        double wait;
    }

    public final int[] dots = new int[W * H];
    public final Actor pac = new Actor();
    public final Ghost[] ghosts = {new Ghost(), new Ghost(), new Ghost(), new Ghost()};
    public int level = 1, lives = 3, left, want = LEFT;
    /** Restliche Zeit der Kraftpille, der Bereitschaft vor dem Start, der Sterbeszene, des geschafften Levels, der Frucht. */
    public double power, ready, dying, won, fruit;
    /** Zuletzt gefressener Geist: Punkte und Ort zur Anzeige. */
    public double shown;
    public int gain, gainX, gainY;
    private double phase;
    private int combo;
    private boolean extra;
    private static final int[] DIST = distances();

    private Pacman() {}

    public static Pacman create(java.util.Random r) {
        Pacman p = new Pacman();
        p.rnd = r;
        p.fill();
        p.place();
        return p;
    }

    private void fill() {
        left = 0;
        for (int i = 0; i < dots.length; i++) {
            char c = ch(i % W, i / W);
            dots[i] = c == '.' ? 1 : c == 'o' ? 2 : 0;
            if (dots[i] > 0) left++;
        }
        fruit = 0;
    }

    private void place() {
        pac.set(DOORX, STARTY, LEFT);
        want = LEFT;
        for (int i = 0; i < 4; i++) {
            Ghost g = ghosts[i];
            g.set(i == 0 ? DOORX : 8 + i, i == 0 ? OUTY : HOMEY, i == 0 ? LEFT : UP);
            g.state = i == 0 ? HUNT : HOME;
            g.scared = false;
            g.wait = i * Math.max(1, 4 - level * .5);
        }
        power = phase = 0;
        ready = 1.6;
    }

    /** Schritte von jedem Feld bis zur Tür (für Augen und Verlassen des Hauses). */
    private static int[] distances() {
        int[] d = new int[W * H], q = new int[W * H];
        java.util.Arrays.fill(d, 9999);
        int a = 0, e = 0;
        q[e++] = OUTY * W + DOORX;
        d[q[0]] = 0;
        while (a < e) {
            int c = q[a++];
            for (int k = 0; k < 4; k++) {
                int x = Math.floorMod(c % W + DX[k], W), y = c / W + DY[k], n = y * W + x;
                if (y < 0 || y >= H || wall(x, y) || d[n] < 9999) continue;
                d[n] = d[c] + 1;
                q[e++] = n;
            }
        }
        return d;
    }

    static int distance(int x, int y) { return DIST[y * W + x]; }

    private static boolean free(int x, int y, int dir) { return !wall(x + DX[dir], y + DY[dir]) && !door(x + DX[dir], y + DY[dir]); }

    @Override public void press(int k) { if (k <= RIGHT) want = k; }

    public boolean moving() { return pac.t > 0; }

    @Override public void step(double dt, boolean[] held) {
        if (over) return;
        time += dt;
        shown = Math.max(0, shown - dt);
        if (dying > 0) {
            if ((dying -= dt) > 0) return;
            dying = 0;
            if (--lives <= 0) { lives = 0; over = true; } else place();
            return;
        }
        if (won > 0) {
            if ((won -= dt) > 0) return;
            won = 0;
            level++;
            fill();
            place();
            return;
        }
        if (ready > 0) { ready -= dt; return; }
        double fast = Math.min(1.35, .85 + .1 * skill + .04 * (level - 1));
        if (power > 0) {
            if ((power -= dt) <= 0) { power = 0; for (Ghost g : ghosts) g.scared = false; }
        } else phase += dt;
        fruit = Math.max(0, fruit - dt);
        movePac(dt * 6.6 * Math.min(1.15, fast + .1));
        if (won > 0) return;
        for (int i = 0; i < 4; i++) moveGhost(i, dt, fast);
        for (Ghost g : ghosts) {
            if (g.state == EYES || g.state == HOME || Math.abs(g.px() - pac.px()) + Math.abs(g.py() - pac.py()) > .7) continue;
            if (g.scared) {
                g.scared = false;
                g.state = EYES;
                gain(200 << Math.min(3, combo++), pac.x, pac.y);
            } else { dying = 1.4; return; }
        }
    }

    private void gain(int n, int x, int y) {
        add(n);
        gain = n; gainX = x; gainY = y;
        shown = 1;
    }

    private void add(int n) {
        score += n;
        if (!extra && score >= 10000) { extra = true; lives++; }
    }

    private void movePac(double way) {
        if (pac.t > 0 && want == (pac.dir ^ 1)) pac.reverse();
        while (way > 1e-9) {
            if (pac.t == 0) {
                if (free(pac.x, pac.y, want)) pac.dir = want;
                if (!free(pac.x, pac.y, pac.dir)) return;
            }
            double s = Math.min(way, 1 - pac.t);
            pac.t += s;
            way -= s;
            if (pac.t < 1 - 1e-9) return;
            pac.x = Math.floorMod(pac.x + DX[pac.dir], W);
            pac.y += DY[pac.dir];
            pac.t = 0;
            eat();
            if (won > 0) return;
        }
    }

    private void eat() {
        int i = pac.y * W + pac.x;
        if (fruit > 0 && pac.x == DOORX && pac.y == FRUITY) { fruit = 0; gain(100 * Math.min(10, level * 2 - 1), pac.x, pac.y); }
        if (dots[i] == 0) return;
        add(dots[i] == 1 ? 10 : 50);
        if (dots[i] == 2) {
            power = Math.max(1.5, 7.5 - skill - .5 * (level - 1));
            combo = 0;
            for (Ghost g : ghosts) if (g.state != EYES) { g.scared = true; if (g.state == HUNT) g.reverse(); }
        }
        dots[i] = 0;
        left--;
        if (left == 110 || left == 45) fruit = 10;
        if (left == 0) won = 1.6;
    }

    private void moveGhost(int i, double dt, double fast) {
        Ghost g = ghosts[i];
        if (g.state == HOME) {
            if ((g.wait -= dt) <= 0) g.state = LEAVE;
            return;
        }
        double v = g.state == EYES ? 13 : g.state == LEAVE ? 3.5 : g.scared ? 3.8 : 6.1 * fast;
        if (g.state == HUNT && g.y == HOMEY && (g.x < 5 || g.x > 15)) v *= .6; // im Tunnel langsamer
        double way = v * dt;
        while (way > 1e-9) {
            if (g.t == 0) choose(i);
            if (g.state == HOME) return;
            double s = Math.min(way, 1 - g.t);
            g.t += s;
            way -= s;
            if (g.t < 1 - 1e-9) return;
            g.x = Math.floorMod(g.x + DX[g.dir], W);
            g.y += DY[g.dir];
            g.t = 0;
        }
    }

    /** An jeder Kreuzung neu entscheiden; umkehren dürfen Geister nur, wenn es sonst nicht weitergeht. */
    private void choose(int i) {
        Ghost g = ghosts[i];
        if (g.state == LEAVE && g.y == OUTY && g.x == DOORX) { g.state = HUNT; g.dir = rnd.nextBoolean() ? LEFT : RIGHT; }
        if (g.state == EYES && g.x == DOORX && g.y == HOMEY) { g.state = HOME; g.wait = 1; g.dir = UP; return; }
        if (g.state == LEAVE) {
            for (int k = 0; k < 4; k++) if (!wall(g.x + DX[k], g.y + DY[k]) && distance(Math.floorMod(g.x + DX[k], W), g.y + DY[k]) < distance(g.x, g.y)) { g.dir = k; return; }
            return;
        }
        if (g.state == EYES) {
            if (g.x == DOORX && g.y >= OUTY && g.y < HOMEY) { g.dir = DOWN; return; }
            for (int k = 0; k < 4; k++) if (free(g.x, g.y, k) && distance(Math.floorMod(g.x + DX[k], W), g.y + DY[k]) < distance(g.x, g.y)) { g.dir = k; return; }
            return;
        }
        int back = g.dir ^ 1, best = back, n = 0;
        double near = 1e9;
        int[] t = target(i);
        for (int k = 0; k < 4; k++) {
            if (k == back || !free(g.x, g.y, k)) continue;
            double d = g.scared ? rnd.nextDouble() : Math.hypot(g.x + DX[k] - t[0], g.y + DY[k] - t[1]);
            if (d < near) { near = d; best = k; }
            n++;
        }
        g.dir = n == 0 ? back : best;
    }

    /** Abwechselnd ausschwärmen (Ecke) und jagen. */
    private int[] target(int i) {
        double p = phase % 27;
        boolean scatter = p < 6 && phase < 100;
        if (scatter) return new int[]{i % 2 == 0 ? W - 2 : 1, i < 2 ? 0 : H - 1};
        int x = pac.x, y = pac.y, dx = DX[pac.dir], dy = DY[pac.dir];
        switch (i) {
            case 1: return new int[]{x + 4 * dx, y + 4 * dy};
            case 2: return new int[]{2 * (x + 2 * dx) - ghosts[0].x, 2 * (y + 2 * dy) - ghosts[0].y};
            case 3: if (Math.hypot(ghosts[3].x - x, ghosts[3].y - y) < 7) return new int[]{1, H - 1}; // zu nah: ab in die Ecke
            default: return new int[]{x, y};
        }
    }

    @Override public String save() {
        Out o = new Out().add(score, level, lives, want, power, fruit, phase, combo, time).add(extra).add(over).add(dying > 0).add(won > 0).add(pac.x, pac.y, pac.dir, pac.t);
        for (Ghost g : ghosts) o.add(g.x, g.y, g.dir, g.t, g.state, g.wait).add(g.scared);
        return o.add(dots).toString();
    }

    private static void check(Actor a) {
        if (a.x < 0 || a.x >= W || a.y < 0 || a.y >= H || a.dir < 0 || a.dir > 3 || a.t < 0 || a.t >= 1 || wall(a.x, a.y)) throw new IllegalArgumentException();
    }

    public static Pacman load(String s) {
        In i = new In(s);
        Pacman p = new Pacman();
        p.score = i.integer(); p.level = i.integer(); p.lives = i.integer(); p.want = i.integer() & 3; p.power = i.num(); p.fruit = i.num(); p.phase = i.num(); p.combo = i.integer(); p.time = i.num();
        p.extra = i.bool(); p.over = i.bool();
        p.dying = i.bool() ? .1 : 0;
        p.won = i.bool() ? .1 : 0;
        p.pac.x = i.integer(); p.pac.y = i.integer(); p.pac.dir = i.integer(); p.pac.t = i.num();
        check(p.pac);
        for (Ghost g : p.ghosts) {
            g.x = i.integer(); g.y = i.integer(); g.dir = i.integer(); g.t = i.num(); g.state = i.integer(); g.wait = i.num(); g.scared = i.bool();
            check(g);
        }
        i.into(p.dots);
        i.done();
        for (int d : p.dots) if (d > 0) p.left++;
        return p;
    }
}
