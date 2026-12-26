package de.mediathek.rekorder.game;

/** Tetris: 10×20 Felder, darüber zwei unsichtbare Zeilen. */
public final class Tetris extends Arcade {
    public static final int W = 10, H = 22, HIDDEN = 2;
    /** I J L O S T Z als Felder in einem Quadrat der Größe SIZE. */
    private static final int[] SIZE = {4, 3, 3, 2, 3, 3, 3};
    private static final int[][] CELLS = {{4, 5, 6, 7}, {0, 3, 4, 5}, {2, 3, 4, 5}, {0, 1, 2, 3}, {1, 2, 3, 4}, {1, 3, 4, 5}, {0, 1, 4, 5}};
    private static final int[] POINTS = {0, 100, 300, 500, 800};
    public final int[] b = new int[W * H];
    public int lines, piece, turn, x, y;
    /** Vorschau, nächster Stein zuerst. */
    public final int[] next = new int[3];
    private int bag;
    private double fall, lock, repeat;
    private int resets;
    /** Volle Zeilen blinken so lange, dann verschwinden sie. */
    public double flash;

    private Tetris() {}

    public static Tetris create(java.util.Random r) {
        Tetris t = new Tetris();
        t.rnd = r;
        for (int i = 0; i < 3; i++) t.next[i] = t.draw();
        t.spawn();
        return t;
    }

    public int level() { return 1 + lines / 10 + skill * 3; }

    /** Alle sieben Steine kommen gleich oft (Beutel). */
    private int draw() {
        if (bag == 0) bag = 127;
        int k = rnd.nextInt(Integer.bitCount(bag));
        for (int i = 0; ; i++) if ((bag >> i & 1) != 0 && k-- == 0) { bag &= ~(1 << i); return i; }
    }

    private void spawn() {
        piece = next[0];
        next[0] = next[1];
        next[1] = next[2];
        next[2] = draw();
        turn = 0;
        x = (W - SIZE[piece]) / 2;
        y = piece == 0 ? 0 : HIDDEN - 2;
        fall = lock = 0;
        resets = 0;
        if (!fits(x, y, turn)) over = true;
    }

    /** Spalte + Zeile · 8 des k-ten Feldes im Quadrat. */
    private static int cell(int piece, int turn, int k) {
        int n = SIZE[piece], c = CELLS[piece][k] % n, r = CELLS[piece][k] / n;
        for (int i = 0; i < turn; i++) { int t = c; c = n - 1 - r; r = t; }
        return c + r * 8;
    }

    public interface Each { void at(int x, int y); }

    public static void each(int piece, int turn, Each e) {
        for (int k = 0; k < 4; k++) { int c = cell(piece, turn, k); e.at(c % 8, c / 8); }
    }

    private boolean fits(int px, int py, int t) {
        for (int k = 0; k < 4; k++) {
            int c = cell(piece, t, k), cx = px + c % 8, cy = py + c / 8;
            if (cx < 0 || cx >= W || cy < 0 || cy >= H || b[cy * W + cx] != 0) return false;
        }
        return true;
    }

    /** Zeile, in der der Stein landen würde. */
    public int ghost() {
        int g = y;
        while (fits(x, g + 1, turn)) g++;
        return g;
    }

    private boolean move(int dx) {
        if (!fits(x + dx, y, turn)) return false;
        x += dx;
        moved();
        return true;
    }

    /** Am Boden schiebt jede Bewegung das Festsetzen etwas hinaus, aber nicht endlos. */
    private void moved() { if (lock > 0 && resets++ < 15) lock = 0; }

    private void rotate() {
        int t = (turn + 1) % 4;
        int[] kick = {0, 0, -1, 0, 1, 0, 0, -1, -1, -1, 1, -1, -2, 0, 2, 0, 0, -2};
        for (int i = 0; i < kick.length; i += 2) {
            if (!fits(x + kick[i], y + kick[i + 1], t)) continue;
            x += kick[i];
            y += kick[i + 1];
            turn = t;
            moved();
            return;
        }
    }

    @Override public void press(int k) {
        if (over || flash > 0) return;
        switch (k) {
            case LEFT: case RIGHT: move(k == LEFT ? -1 : 1); repeat = -.18; break;
            case UP: case TURN: rotate(); break;
            case OK: case DROP: { int g = ghost(); score += 2 * (g - y); y = g; settle(); break; }
            case DOWN: down(); break;
            default:
        }
    }

    private void down() {
        if (!fits(x, y + 1, turn)) return;
        y++;
        score++;
        fall = lock = 0;
    }

    /** Sekunden je Zeile. */
    private double pace() { int l = Math.min(level(), 20) - 1; return Math.pow(.8 - l * .007, l); }

    @Override public void step(double dt, boolean[] held) {
        if (over) return;
        time += dt;
        if (flash > 0) {
            flash -= dt;
            if (flash <= 0) { flash = 0; clear(); spawn(); }
            return;
        }
        if (held[LEFT] != held[RIGHT]) {
            repeat += dt;
            while (repeat >= .05) { repeat -= .05; move(held[LEFT] ? -1 : 1); }
        } else repeat = -.18;
        boolean soft = held[DOWN];
        fall += dt;
        double pace = soft ? Math.min(.045, pace()) : pace();
        while (fall >= pace && fits(x, y + 1, turn)) { fall -= pace; y++; lock = 0; if (soft) score++; }
        if (fits(x, y + 1, turn)) return;
        fall = 0;
        lock += dt;
        if (lock > .5) settle();
    }

    public boolean full(int row) {
        for (int i = 0; i < W; i++) if (b[row * W + i] == 0) return false;
        return true;
    }

    private void settle() {
        each(piece, turn, (cx, cy) -> b[(y + cy) * W + x + cx] = piece + 1);
        int n = 0;
        for (int r = 0; r < H; r++) if (full(r)) n++;
        if (n == 0) { spawn(); return; }
        score += POINTS[n] * level();
        flash = .3;
    }

    private void clear() {
        int to = H - 1;
        for (int r = H - 1; r >= 0; r--) {
            if (full(r)) { lines++; continue; }
            if (to != r) System.arraycopy(b, r * W, b, to * W, W);
            to--;
        }
        for (int i = 0; i < (to + 1) * W; i++) b[i] = 0;
    }

    @Override public String save() {
        return new Out().add(score, lines, piece, turn, x, y, bag, time).add(flash > 0).add(over).add(next).add(b).toString();
    }

    public static Tetris load(String s) {
        In i = new In(s);
        Tetris t = new Tetris();
        t.score = i.integer(); t.lines = i.integer(); t.piece = i.integer(); t.turn = i.integer(); t.x = i.integer(); t.y = i.integer(); t.bag = i.integer(); t.time = i.num();
        t.flash = i.bool() ? .1 : 0;
        t.over = i.bool();
        i.into(t.next);
        i.into(t.b);
        i.done();
        if (!t.over && t.flash == 0 && !t.fits(t.x, t.y, t.turn)) throw new IllegalArgumentException();
        return t;
    }
}
