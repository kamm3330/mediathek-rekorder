package de.mediathek.rekorder.game;


/** BlockOut: Tetris in einem Schacht von 5×5 Feldern und 10 Ebenen, Blick von oben. z = 0 ist die oberste Ebene. */
public final class BlockOut extends Arcade {
    public static final int W = 5, D = 10;
    /** Würfel als Ziffern xyz. Flache Steine, dann räumliche, dann schwere. */
    private static final String[] PIECES = {
            "000", "000 100", "000 100 200", "000 100 010", "000 100 010 110", "000 100 200 010", "000 100 200 110", "000 100 110 210",
            "000 100 010 001", "000 100 110 111", "000 100 110 001",
            "000 100 200 010 210", "000 100 200 110 111", "100 010 110 210 120", "000 100 200 010 001", "000 100 200 300", "000 100 110 210 211"};
    private static final int[] SET = {8, 11, 17};
    public final int[] b = new int[W * W * D];
    /** Würfel des fallenden Steins, je x, y, z im Schacht. */
    public int[] cubes;
    public int next, layers, count;
    private double fall, lock, repeat;
    private int resets;
    public double flash;
    /** Pfeiltasten drehen statt schieben. */
    public boolean turning;
    /** Drehung bzw. Schritt noch sichtbar nachziehen (1 → 0), nur für die Anzeige. */
    public double anim;

    private BlockOut() {}

    public static BlockOut create(java.util.Random r, int skill) {
        BlockOut o = new BlockOut();
        o.rnd = r;
        o.skill = skill;
        o.next = o.draw();
        o.spawn();
        return o;
    }

    public int level() { return 1 + layers / 5; }

    private int draw() { return rnd.nextInt(SET[skill]); }

    public static int[] shape(int piece) {
        String[] p = PIECES[piece].split(" ");
        int[] r = new int[p.length * 3];
        for (int i = 0; i < p.length; i++) for (int k = 0; k < 3; k++) r[i * 3 + k] = p[i].charAt(k) - '0';
        return r;
    }

    private void spawn() {
        cubes = shape(next);
        int mx = 0, my = 0;
        for (int i = 0; i < cubes.length; i += 3) { mx = Math.max(mx, cubes[i]); my = Math.max(my, cubes[i + 1]); }
        cubes = shifted(cubes, (W - mx) / 2, (W - my) / 2, 0);
        next = draw();
        fall = lock = 0;
        resets = 0;
        turning = false;
        if (!fits(cubes)) over = true;
    }

    private static int[] shifted(int[] c, int dx, int dy, int dz) {
        int[] r = c.clone();
        for (int i = 0; i < r.length; i += 3) { r[i] += dx; r[i + 1] += dy; r[i + 2] += dz; }
        return r;
    }

    private boolean fits(int[] c) {
        for (int i = 0; i < c.length; i += 3) {
            int x = c[i], y = c[i + 1], z = c[i + 2];
            if (x < 0 || x >= W || y < 0 || y >= W || z < 0 || z >= D || b[at(x, y, z)] != 0) return false;
        }
        return true;
    }

    public static int at(int x, int y, int z) { return (z * W + y) * W + x; }

    private void move(int dx, int dy) {
        int[] c = shifted(cubes, dx, dy, 0);
        if (fits(c)) take(c);
    }

    private void take(int[] c) {
        cubes = c;
        if (lock > 0 && resets++ < 12) lock = 0;
    }

    /** Vierteldrehung um die Achse axis (0 x, 1 y, 2 z); passt sie nicht, wird der Stein von Wänden und Steinen weggeschoben. */
    public void rotate(int axis, int dir) {
        int u = (axis + 1) % 3, v = (axis + 2) % 3;
        int[] lo = {99, 99, 99}, hi = {-99, -99, -99};
        for (int i = 0; i < cubes.length; i++) { lo[i % 3] = Math.min(lo[i % 3], cubes[i]); hi[i % 3] = Math.max(hi[i % 3], cubes[i]); }
        int[] c = cubes.clone();
        // um die Mitte drehen, danach die Ecke wieder auf ganze Felder legen
        int su = lo[u] + hi[u], sv = lo[v] + hi[v], odd = Math.floorMod(su + sv, 2);
        for (int i = 0; i < c.length; i += 3) {
            int a = 2 * cubes[i + u] - su, e = 2 * cubes[i + v] - sv;
            c[i + u] = Math.floorDiv(-dir * e + su + odd, 2);
            c[i + v] = Math.floorDiv(dir * a + sv + odd, 2);
        }
        int up = 0;
        for (int i = 2; i < c.length; i += 3) up = Math.max(up, -c[i]);
        c = shifted(c, 0, 0, up); // ragt oben heraus
        for (int z = 0; z <= 2; z++) for (int d = 0; d <= 4; d++) for (int dx = -d; dx <= d; dx++) for (int s = -1; s <= 1; s += 2) {
            int[] t = shifted(c, dx, s * (d - Math.abs(dx)), -z);
            if (fits(t)) { take(t); anim = 1; return; }
        }
    }

    /** Um so viele Ebenen kann der Stein noch fallen. */
    public int room() {
        int n = 0;
        while (fits(shifted(cubes, 0, 0, n + 1))) n++;
        return n;
    }

    @Override public void press(int k) {
        if (over || flash > 0) return;
        switch (k) {
            case OK: turning = !turning; return;
            case TURN: rotate(2, 1); return;
            case DROP: { int n = room(); score += 2 * n; cubes = shifted(cubes, 0, 0, n); settle(); return; }
            default:
        }
        if (k > RIGHT) return;
        repeat = -.3;
        if (turning) { if (k <= DOWN) rotate(0, k == UP ? 1 : -1); else rotate(2, k == RIGHT ? 1 : -1); }
        else move(k == LEFT ? -1 : k == RIGHT ? 1 : 0, k == UP ? -1 : k == DOWN ? 1 : 0);
    }

    private double pace() { return Math.max(.25, (3.2 - skill * .5) * Math.pow(.87, level() - 1)); }

    @Override public void step(double dt, boolean[] held) {
        if (over) return;
        time += dt;
        anim = Math.max(0, anim - dt * 8);
        if (flash > 0) {
            flash -= dt;
            if (flash <= 0) { flash = 0; clear(); spawn(); }
            return;
        }
        int k = held[LEFT] ? LEFT : held[RIGHT] ? RIGHT : held[UP] ? UP : held[DOWN] ? DOWN : -1;
        if (k >= 0 && !turning) {
            repeat += dt;
            if (repeat >= .12) { press(k); repeat = 0; }
        }
        fall += dt;
        int[] c = shifted(cubes, 0, 0, 1);
        if (fits(c)) {
            if (fall >= pace()) { fall = 0; cubes = c; }
            lock = 0;
        } else if ((lock += dt) > Math.min(1, pace())) settle();
    }

    public boolean full(int z) {
        for (int i = 0; i < W * W; i++) if (b[z * W * W + i] == 0) return false;
        return true;
    }

    private void settle() {
        for (int i = 0; i < cubes.length; i += 3) b[at(cubes[i], cubes[i + 1], cubes[i + 2])] = 1;
        score += cubes.length / 3 * level();
        count++;
        int n = 0;
        for (int z = 0; z < D; z++) if (full(z)) n++;
        if (n == 0) { spawn(); return; }
        score += 100 * n * n * level() * (skill + 1);
        flash = .4;
    }

    private void clear() {
        int s = W * W, to = D - 1;
        for (int z = D - 1; z >= 0; z--) {
            if (full(z)) { layers++; continue; }
            if (to != z) System.arraycopy(b, z * s, b, to * s, s);
            to--;
        }
        for (int i = 0; i < (to + 1) * s; i++) b[i] = 0;
    }

    /** Höchste belegte Ebene von unten gezählt. */
    public int height() {
        for (int i = 0; i < b.length; i++) if (b[i] != 0) return D - i / (W * W);
        return 0;
    }

    static int pieces() { return PIECES.length; }

    void test(int piece) { next = piece; spawn(); }

    @Override public String save() {
        return new Out().add(score, layers, count, next, time).add(flash > 0).add(over).add(b).add(cubes.length).add(cubes).toString();
    }

    public static BlockOut load(String s) {
        In i = new In(s);
        BlockOut o = new BlockOut();
        o.score = i.integer(); o.layers = i.integer(); o.count = i.integer(); o.next = i.integer(); o.time = i.num();
        shape(o.next);
        o.flash = i.bool() ? .1 : 0;
        o.over = i.bool();
        i.into(o.b);
        o.cubes = new int[i.count(18)];
        i.into(o.cubes);
        i.done();
        if (o.cubes.length % 3 != 0 || !o.over && o.flash == 0 && !o.fits(o.cubes)) throw new IllegalArgumentException();
        return o;
    }
}
