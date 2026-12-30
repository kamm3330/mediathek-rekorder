package de.mediathek.rekorder.saver;

import java.util.Arrays;

/**
 * Schoner, die Punkt für Punkt malen. Nach den gleichnamigen Schonern aus XScreenSaver (Jamie Zawinski und andere,
 * Urheber und Lizenzen in assets/xscreensaver-lizenzen.txt), für diese App neu in Java geschrieben.
 */
abstract class XsPix extends Saver.Painted {
    int[] px;
    int back = 0xFF000000;

    { fps = 30; }

    @Override final void begin() {
        if (px == null || px.length != bw * bh) px = new int[bw * bh];
        Arrays.fill(px, back);
        start();
        show();
    }

    abstract void start();

    abstract void tick(float dt);

    @Override void step(float dt) {
        if (resting(dt)) return;
        tick(dt);
        show();
    }

    private void show() { if (bmp != null) bmp.setPixels(px, 0, bw, 0, 0, bw, bh); }

    final void dot(int x, int y, int c) { if (x >= 0 && y >= 0 && x < bw && y < bh) px[y * bw + x] = c; }

    final void blend(int x, int y, int c, int a) {
        if (x < 0 || y < 0 || x >= bw || y >= bh) return;
        int i = y * bw + x;
        px[i] = Xs.mix(px[i], c, a);
    }

    // ------------------------------------------------------------------ BinaryRing (J. Tarbell, E. Del Tessandoro)

    static final class BinaryRing extends XsPix {
        private static final int N = 5000, AGE = 400;
        private final float[] x = new float[N], y = new float[N], vx = new float[N], vy = new float[N];
        private final int[] age = new int[N], col = new int[N];
        private boolean white;
        private int cur;
        private float ring;

        @Override void start() {
            ring = bh / 18f; white = true; cur = 0xFFFFFFFF;
            for (int i = 0; i < N; i++) {
                double a = 2 * Math.PI * i / N, d = Math.PI * i / N;
                x[i] = (float) (-ring * Math.sin(a)); y[i] = (float) (-ring * Math.cos(a));
                vx[i] = (float) Math.cos(d) * 1.4f; vy[i] = (float) Math.sin(d) * 1.4f;
                age[i] = rnd.nextInt(AGE);
                col[i] = next();
            }
        }

        private int next() {
            if (!white) return 0xFF000000;
            int c = 0xFF;
            for (int s = 16; s >= 0; s -= 8) c = c << 8 | Math.max(0, Math.min(255, (cur >> s & 255) + rnd.nextInt(5) - 2));
            return cur = c;
        }

        private void line(float x0, float y0, float x1, float y1, int c) {
            float dx = x1 - x0, dy = y1 - y0;
            int n = (int) Math.max(Math.abs(dx), Math.abs(dy)) + 1;
            for (int i = 0; i < n; i++) blend((int) (x0 + dx * i / n), (int) (y0 + dy * i / n), c, 38);
        }

        @Override void tick(float dt) {
            for (int k = ticks(dt, 40, 2); k > 0; k--) {
                float mx = bw / 2f, my = bh / 2f;
                for (int i = 0; i < N; i++) {
                    float ox = x[i], oy = y[i];
                    x[i] += vx[i]; y[i] += vy[i];
                    vx[i] += (rnd.nextFloat() - 0.5f) * 0.6f; vy[i] += (rnd.nextFloat() - 0.5f) * 0.6f;
                    line(mx + ox, my + oy, mx + x[i], my + y[i], col[i]);
                    line(mx - ox, my + oy, mx - x[i], my + y[i], col[i]);
                    if (++age[i] <= AGE) continue;
                    float a = rnd.nextFloat() * 6.2832f;
                    x[i] = ring * Xs.sin(a); y[i] = ring * Xs.cos(a); vx[i] = vy[i] = 0; age[i] = 0;
                    col[i] = next();
                }
                if (rnd.nextInt(200) == 0) { white = !white; if (white && (cur & 0xFFFFFF) == 0) cur = 0xFFFFFFFF; }
            }
        }
    }

    // ------------------------------------------------------------------ CloudLife (Don Marti)

    static final class CloudLife extends XsPix {
        private static final int CELL = 4, AGE = 64;
        private int gw, gh, cycles;
        private int[] cell, other, pal;

        @Override void start() {
            gw = bw / CELL + 2; gh = bh / CELL + 2;
            cell = new int[gw * gh]; other = new int[gw * gh];
            pal = Xs.smooth(rnd, 128);
            cycles = 0;
            populate();
        }

        private void populate() { for (int i = 0; i < cell.length; i++) cell[i] = one(true); }

        private int one(boolean some) { return some && rnd.nextInt(256) < 77 ? 1 : 0; }

        private void edges(boolean some) {
            for (int i = 0; i < gw; i++) { cell[i] = one(some); cell[(gh - 1) * gw + i] = one(some); }
            for (int i = 0; i < gh; i++) { cell[i * gw] = one(some); cell[i * gw + gw - 1] = one(some); }
        }

        private static int val(int c) { return c == 0 ? 0 : c > AGE ? 3 : 1; }

        private int life() {
            int sum = 0;
            for (int y = 1; y < gh - 1; y++) for (int i = y * gw + 1; i < y * gw + gw - 1; i++) {
                int n = val(cell[i - gw - 1]) + val(cell[i - gw]) + val(cell[i - gw + 1]) + val(cell[i - 1]) + val(cell[i + 1])
                        + val(cell[i + gw - 1]) + val(cell[i + gw]) + val(cell[i + gw + 1]), c = cell[i];
                other[i] = c != 0 ? (n == 2 || n == 3 ? c + 1 & 255 : 0) : n == 3 ? 1 : 0;
                sum += other[i];
            }
            int[] t = cell; cell = other; other = t;
            return sum;
        }

        @Override void tick(float dt) {
            for (int k = ticks(dt, 40, 2); k > 0; k--) {
                int col = pal[cycles / 2 % pal.length];
                for (int y = 1; y < gh - 1; y++) for (int x = 1; x < gw - 1; x++) {
                    int r = rnd.nextInt();
                    dot(x * CELL - (r & CELL - 1) - 1, y * CELL - (r >> 4 & CELL - 1) - 1, cell[y * gw + x] != 0 ? col : 0xFF000000);
                }
                if (life() < (gw + gh) / 4) populate();
                if (cycles++ % (AGE / 2) == 0) { edges(true); life(); edges(false); }
            }
        }
    }

    // ------------------------------------------------------------------ Coral (Frederick Roeber)

    static final class Coral extends XsPix {
        private boolean[] sticky;
        private int[] walk, pal;
        private int n, col, sloth;

        @Override void start() {
            sticky = new boolean[bw * bh];
            n = bw * bh / 4;
            walk = new int[n];
            pal = Xs.uniform(rnd, 200);
            col = rnd.nextInt(200);
            sloth = n * 2 / 200;
            for (int i = 0; i < 20; i++) grow((1 + rnd.nextInt(bh - 2)) * bw + 1 + rnd.nextInt(bw - 2));
            for (int i = 0; i < n; i++) walk[i] = (1 + rnd.nextInt(bh - 2)) * bw + 1 + rnd.nextInt(bw - 2);
        }

        private void grow(int p) {
            px[p] = pal[col];
            for (int d = -bw; d <= bw; d += bw) { sticky[p + d - 1] = true; sticky[p + d] = true; sticky[p + d + 1] = true; }
        }

        @Override void tick(float dt) {
            long end = System.nanoTime() + 14_000_000;
            do {
                int bits = 0, left = 0;
                for (int i = 0; i < n; i++) {
                    int p = walk[i];
                    if (sticky[p]) {
                        grow(p);
                        walk[i] = walk[--n];
                        if (n % sloth == 0) col = (col + 1) % pal.length;
                        continue;
                    }
                    if (left == 0) { bits = rnd.nextInt(); left = 16; }
                    int d = bits & 3;
                    bits >>>= 2; left--;
                    if (d < 2) { int x = p % bw + (d == 0 ? -1 : 1); if (x >= 1 && x <= bw - 2) walk[i] = d == 0 ? p - 1 : p + 1; }
                    else { int q = d == 2 ? p - bw : p + bw; if (q >= bw && q < (bh - 1) * bw) walk[i] = q; }
                }
            } while (n > 0 && System.nanoTime() < end);
            if (n == 0) rest = 7;
        }
    }

    // ------------------------------------------------------------------ FadePlot (Charles Vidal)

    static final class FadePlot extends XsPix {
        private static final int N = 1500, STEPS = 10;
        private int angles, sx, sy, vx, vy, stepY, time, pix;
        private float[] tab;
        private int[] pal;

        @Override void start() {
            angles = 250 + rnd.nextInt(950);
            tab = new float[angles];
            for (int i = 0; i < angles; i++) { float s = (float) Math.sin(2 * Math.PI * i / angles); tab[i] = s * Math.abs(s); }
            pal = Xs.smooth(rnd, 200);
            sx = sy = time = 0; vx = 8; vy = 10; stepY = 1;
        }

        @Override void tick(float dt) {
            for (int k = ticks(dt, 33, 1); k > 0; k--) {
                Arrays.fill(px, back);
                pix = (pix + 1) % pal.length;
                for (int j = 0; j < STEPS; j++) for (int i = 0; i < N / STEPS; i++) {
                    int x = (int) (bw / 2f + tab[(sx + vx * j + i) % angles] * (bw / 2f - 4)), y = (int) (bh / 2f + tab[(sy + vy * j + i * stepY) % angles] * (bh / 2f - 4));
                    int c = pal[(pix + j * 3) % pal.length];
                    dot(x, y, c); dot(x + 1, y, c); dot(x, y + 1, c); dot(x + 1, y + 1, c);
                }
                sx = (sx + vx) % angles; sy = (sy + vy) % angles;
                if (++time % (angles / 2) != 0) continue;
                vy = (vy + 1) % 30 + 1;
                if (time % angles == 0) vx = 1 + (vx + 2) % 20;
                if (time % (angles * 3 / 2) == 0) stepY = stepY % 2 + 1;
            }
        }
    }

    // ------------------------------------------------------------------ Flame (Scott Draves, Jamie Zawinski)

    static final class Flame extends XsPix {
        private static final int LEVELS = 25, POINTS = 10000;
        private final double[][] f = new double[4][6];
        private int level, kind, forms, alt, total, color, pixcol;
        private boolean plain;
        private int[] pal;

        @Override void start() { level = 0; pal = Xs.smooth(rnd, 64); for (int i = 0; i < 64; i++) pal[i] = Xs.lerp(pal[i], -1, 0.3f); pixcol = rnd.nextInt(64); kind = rnd.nextInt(10); }

        @Override void tick(float dt) {
            for (int k = ticks(dt, 14, 1); k > 0; k--) {
                if (level == LEVELS) { rest = 3; plain = !plain; return; }
                level++;
                pixcol = (pixcol + pal.length - 1) % pal.length;
                color = pal[pixcol];
                forms = 2 + level % 3;
                alt = plain ? 0 : rnd.nextInt(forms) + 2;
                for (int i = 0; i < forms; i++) for (int j = 0; j < 6; j++) f[i][j] = rnd.nextInt(1024) / 512.0 - 1;
                total = 0;
                go(0, 0, 0);
            }
        }

        private boolean go(double x, double y, int l) {
            if (l == LEVELS) {
                if (++total > POINTS) return false;
                if (x > -1 && x < 1 && y > -1 && y < 1) dot((int) (bw / 2f * (x + 1)), (int) (bh / 2f * (y + 1)), color);
                return true;
            }
            for (int i = 0; i < forms; i++) {
                if (Math.abs(x) > 1e5 || Math.abs(y) > 1e5) x /= y;
                double a = f[i][0] * x + f[i][1] * y + f[i][2], b = f[i][3] * x + f[i][4] * y + f[i][5], t, r;
                if (i < alt) switch (kind) {
                    case 0: a = Math.sin(a); b = Math.sin(b); break;
                    case 1: r = a * a + b * b + 1e-6; a /= r; b /= r; break;
                    case 2: if (a < 0) a *= 2; if (b < 0) b /= 2; break;
                    case 3: r = a * a + b * b; t = a; b = Math.abs(a) > 1e4 || Math.abs(b) > 1e4 ? 1e4 : Math.cos(r) * t + Math.sin(r) * b; a = Math.sin(r) * t - Math.cos(r) * b; break;
                    case 4: r = Math.atan2(a, b); t = a; a = Math.sin(r) * a - Math.cos(r) * b; b = Math.cos(r) * t + Math.sin(r) * b; break;
                    case 5: t = Math.atan2(a, b) / Math.PI; b = Math.abs(a) > 1e4 || Math.abs(b) > 1e4 ? 1e4 : Math.sqrt(a * a + b * b) - 1; a = t; break;
                    case 6: a = a > 1 ? a - 1 : a < -1 ? a + 1 : a; b = b > 1 ? b - 1 : b < -1 ? b + 1 : b; break;
                    case 7: r = 0.5 + Math.sqrt(a * a + b * b + 1e-6); a /= r; b /= r; break;
                    case 8: a = Math.atan(a) / (Math.PI / 2); b = Math.atan(b) / (Math.PI / 2); break;
                    default: t = Math.exp(b); r = Math.exp(-b); b = (t - r) * Math.cos(a) / 2; a = (t + r) * Math.sin(a) / 2;
                }
                if (!go(a, b, l + 1)) return false;
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ Galaxy (Uli Siegmund, Harald Backert, Hubert Feyrer)

    static final class Galaxy extends XsPix {
        private static final float DT = 0.005f, Q = 0.001f;
        private static final int HIT = 250;
        private int n, step;
        private float[][] star, vel;
        private final float[][] pos = new float[5][3], gv = new float[5][3];
        private final float[] mass = new float[5];
        private final int[] col = new int[5];
        private float rx, ry;

        @Override void start() {
            n = 2 + rnd.nextInt(4);
            step = 0; rx = ry = 0;
            star = new float[n][]; vel = new float[n][];
            float hue = r(0, 360);
            for (int g = 0; g < n; g++) {
                col[g] = hsv(hue + g * 360f / n + r(-20, 20), r(0.35f, 0.8f), 1);
                double a = rnd.nextDouble() * 2 * Math.PI, b = rnd.nextDouble() * 2 * Math.PI, sa = Math.sin(a), ca = Math.cos(a), sb = Math.sin(b), cb = Math.cos(b);
                double[][] m = {{cb, -sa * sb, ca * sb}, {0, ca, sa}, {-sb, -sa * cb, ca * cb}};
                for (int i = 0; i < 3; i++) { gv[g][i] = r(-1, 1); pos[g][i] = -gv[g][i] * DT * HIT + r(-0.5f, 0.5f); }
                mass[g] = 1 + rnd.nextInt(1000);
                float size = r(0.15f, 0.25f);
                int c = 1500 + rnd.nextInt(1500);
                star[g] = new float[c * 3]; vel[g] = new float[c * 3];
                for (int j = 0; j < c; j++) {
                    double w = rnd.nextDouble() * 2 * Math.PI, d = rnd.nextDouble() * size, h = rnd.nextDouble() * Math.exp(-2 * d / size) / 5 * size * (rnd.nextBoolean() ? 1 : -1);
                    double v = Math.sqrt(mass[g] * Q / Math.sqrt(d * d + h * h + 1e-9)), sw = Math.sin(w), cw = Math.cos(w);
                    for (int i = 0; i < 3; i++) {
                        star[g][j * 3 + i] = (float) (m[0][i] * d * cw + m[1][i] * d * sw + m[2][i] * h + pos[g][i]);
                        vel[g][j * 3 + i] = (float) ((-m[0][i] * v * sw + m[1][i] * v * cw + gv[g][i]) * DT);
                    }
                }
            }
        }

        @Override void tick(float dt) {
            for (int k = ticks(dt, 45, 2); k > 0; k--) move();
            if (step > HIT * 4) { rest = 1; return; }
            Arrays.fill(px, back);
            float cy = Xs.cos(ry), sy = Xs.sin(ry), cx = Xs.cos(rx), sx = Xs.sin(rx), sc = (bw + bh) / 8f;
            for (int g = 0; g < n; g++) {
                float[] s = star[g];
                for (int j = 0; j < s.length; j += 3)
                    dot((int) ((cy * s[j] - sy * s[j + 2]) * sc + bw / 2f), (int) ((cx * s[j + 1] - sx * (sy * s[j] + cy * s[j + 2])) * sc + bh / 2f), col[g]);
            }
        }

        private void move() {
            step++; ry += 0.01f; rx += 0.004f;
            for (int g = 0; g < n; g++) {
                float[] s = star[g], v = vel[g];
                for (int j = 0; j < s.length; j += 3) {
                    float x = s[j], y = s[j + 1], z = s[j + 2];
                    for (int k = 0; k < n; k++) {
                        float a = pos[k][0] - x, b = pos[k][1] - y, c = pos[k][2] - z, d = a * a + b * b + c * c + 1e-6f;
                        d = mass[k] / (d * (float) Math.sqrt(d)) * DT * DT * Q;
                        v[j] += a * d; v[j + 1] += b * d; v[j + 2] += c * d;
                    }
                    s[j] = x + v[j]; s[j + 1] = y + v[j + 1]; s[j + 2] = z + v[j + 2];
                }
                for (int k = g + 1; k < n; k++) {
                    float a = pos[k][0] - pos[g][0], b = pos[k][1] - pos[g][1], c = pos[k][2] - pos[g][2], d = a * a + b * b + c * c + 1e-6f;
                    d = DT * Q / (d * (float) Math.sqrt(d));
                    float[] e = {a * d, b * d, c * d};
                    for (int i = 0; i < 3; i++) { gv[g][i] += e[i] * mass[k]; gv[k][i] -= e[i] * mass[g]; }
                }
                for (int i = 0; i < 3; i++) pos[g][i] += gv[g][i] * DT;
            }
        }
    }

    // ------------------------------------------------------------------ Halo (Jamie Zawinski)

    static final class Halo extends XsPix {
        private int n, row, k, max, phase, fg, bg;
        private float[] cx, cy, r0, inc;
        private short[] t;
        private boolean ramp, flip;
        private int[] pal;
        private float wait;

        @Override void start() {
            t = new short[bw * bh];
            pal = rnd.nextBoolean() ? Xs.uniform(rnd, 100) : Xs.smooth(rnd, 100);
            circles();
        }

        private void circles() {
            n = 3 + rnd.nextInt(Math.max(1, h / 100)) + rnd.nextInt(Math.max(1, h / 100));
            cx = new float[n]; cy = new float[n]; r0 = new float[n]; inc = new float[n];
            for (int i = 0; i < n; i++) {
                cx[i] = r(0, bw); cy[i] = r(0, bh);
                int j = rnd.nextInt(8) + rnd.nextInt(8) + rnd.nextInt(8) - 12;
                inc[i] = (j < 0 ? 3 - j : j) + 3;
                r0[i] = r(0, inc[i]);
            }
            ramp = rnd.nextInt(4) == 1;
            row = 0; max = 0; phase = 0; flip = false;
            fg = rnd.nextInt(pal.length); bg = (fg + pal.length / 2) % pal.length;
        }

        @Override void tick(float dt) {
            if (phase == 0) { // Abstände zeilenweise vorausrechnen, das alte Bild steht solange
                for (int e = Math.min(bh, row + 24); row < e; row++) for (int x = 0; x < bw; x++) {
                    float m = 30000;
                    for (int i = 0; i < n; i++) { float a = x - cx[i], b = row - cy[i], d = ((float) Math.sqrt(a * a + b * b) - r0[i]) / inc[i]; if (d < m) m = d; }
                    int v = Math.max(0, (int) m + 1);
                    t[row * bw + x] = (short) v;
                    if (v > max) max = v;
                }
                if (row < bh) return;
                phase = 1; k = ramp ? 0 : -1;
            }
            wait += dt;
            if (wait < (ramp ? 0.07f : 0.13f)) return;
            wait = 0;
            if (ramp) {
                k++;
                for (int i = 0; i < px.length; i++) px[i] = pal[(t[i] * 4 + k) % pal.length];
                if (k > 260) circles();
                return;
            }
            k += phase == 2 ? -2 : 2;
            int a = pal[fg], b = pal[bg];
            for (int i = 0; i < px.length; i++) {
                boolean in = t[i] <= k, odd = (t[i] & 1) == 0;
                px[i] = flip ? (in != odd ? a : b) : in && odd ? a : b;
            }
            if (phase == 1 && k > max + 6) {
                if (!flip && rnd.nextInt(3) == 0) { flip = true; k = -1; }
                else if (flip) circles();
                else phase = 2;
            } else if (phase == 2 && k < 0) circles();
        }
    }

    // ------------------------------------------------------------------ Halftone (Peter Jaric)

    static final class Halftone extends XsPix {
        private static final int P = 10, GAP = 14;
        private final float[] gx = new float[P], gy = new float[P], mass = new float[P], vx = new float[P], vy = new float[P];
        private int[] pal;
        private float shift;

        @Override void start() {
            for (int i = 0; i < P; i++) { gx[i] = rnd.nextFloat(); gy[i] = rnd.nextFloat(); mass[i] = r(0.001f, 0.02f); vx[i] = r(0.02f, 0.4f); vy[i] = r(0.02f, 0.4f); }
            pal = Xs.smooth(rnd, 400);
        }

        @Override void tick(float dt) {
            shift += dt * 8;
            int c = (int) shift % pal.length;
            int dot = pal[(c + pal.length / 2) % pal.length];
            Arrays.fill(px, pal[c]);
            for (int i = 0; i < P; i++) {
                gx[i] += vx[i] * dt * 0.5f; gy[i] += vy[i] * dt * 0.5f;
                if (gx[i] < 0) vx[i] = Math.abs(vx[i]); if (gx[i] > 1) vx[i] = -Math.abs(vx[i]);
                if (gy[i] < 0) vy[i] = Math.abs(vy[i]); if (gy[i] > 1) vy[i] = -Math.abs(vy[i]);
            }
            int nx = bw / GAP + 2, ny = bh / GAP + 2;
            for (int y = 0; y < ny; y++) for (int x = 0; x < nx; x++) {
                float a = 0, b = 0;
                for (int i = 0; i < P; i++) {
                    float dx = x - gx[i] * nx, dy = y - gy[i] * ny, d = dx * dx + dy * dy + 1e-4f, g = mass[i] * nx * ny / (d * (float) Math.sqrt(d));
                    a += dx * g; b += dy * g;
                }
                float s = Math.min(1, (float) Math.sqrt(a * a + b * b)) * GAP * 0.75f;
                if (s < 0.5f) continue;
                for (int cy = y * GAP, k = Math.max(0, (int) Math.ceil(cy - s)), e = Math.min(bh - 1, (int) (cy + s)); k <= e; k++) {
                    int half = (int) Math.sqrt(s * s - (k - cy) * (k - cy)), l = Math.max(0, x * GAP - half), r = Math.min(bw, x * GAP + half + 1);
                    if (l < r) Arrays.fill(px, k * bw + l, k * bw + r, dot);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Interaggregate (J. Tarbell, William Ngan, Robert Hodgin, Dragan Ivanov)

    static final class Interaggregate extends XsPix {
        private static final int N = 100, P = 3;
        private static final int[] COL = {0xFFFFFFFF, 0xFF000000, 0xFF000000, 0xFF4E3E2E, 0xFF694D35, 0xFFB0A085, 0xFFE6D3AE};
        private final float[] x = new float[N], y = new float[N], dx = new float[N], dy = new float[N], rad = new float[N], gain = new float[N * P], pp = new float[N * P];
        private final int[] col = new int[N * P];
        private int cycles;

        { back = 0xFFFFFFFF; }

        @Override void start() {
            cycles = 0;
            for (int i = 0; i < N; i++) { x[i] = r(0, bw); y[i] = r(0, bh); dx[i] = r(-0.25f, 0.25f); dy[i] = r(-0.25f, 0.25f); rad[i] = r(5, 60); }
            for (int i = 0; i < N * P; i++) { gain[i] = r(0.01f, 0.1f); pp[i] = rnd.nextFloat(); col[i] = COL[rnd.nextInt(COL.length)]; }
        }

        private void grain(float gx, float gy, int c, int a) { blend(Math.floorMod((int) gx, bw), Math.floorMod((int) gy, bh), c, a); }

        @Override void tick(float dt) {
            for (int q = ticks(dt, 45, 2); q > 0; q--) {
                for (int i = 0; i < N; i++) {
                    x[i] += dx[i]; y[i] += dy[i];
                    if (x[i] < 0) x[i] += bw; else if (x[i] >= bw) x[i] -= bw;
                    if (y[i] < 0) y[i] += bh; else if (y[i] >= bh) y[i] -= bh;
                }
                for (int i = 0; i < N; i++) for (int j = i + 1; j < N; j++) {
                    float a = x[j] - x[i], b = y[j] - y[i], sum = rad[i] + rad[j];
                    if (Math.abs(a) >= sum || Math.abs(b) >= sum) continue;
                    float s = a * a + b * b, d = (float) Math.sqrt(s);
                    if (d >= sum || d <= Math.abs(rad[i] - rad[j]) || d == 0) continue;
                    float d1 = 0.5f * (rad[i] * rad[i] - rad[j] * rad[j] + s) / d, d2 = (float) Math.sqrt(Math.max(0, rad[i] * rad[i] - d1 * d1));
                    float mx = x[i] + d1 * a / d, my = y[i] + d1 * b / d, ox = d2 * b / d, oy = -d2 * a / d;
                    for (int k = i * P; k < i * P + P; k++) sand(k, mx + ox, my + oy, mx - ox, my - oy);
                }
                if (++cycles > 9000) { rest = 5; return; }
            }
        }

        private void sand(int k, float ax, float ay, float bx, float by) {
            gain[k] += r(-0.025f, 0.025f);
            if (gain[k] > 0.22f) gain[k] = -0.22f; else if (gain[k] < -0.22f) gain[k] = 0.22f;
            pp[k] = Math.max(0, Math.min(1, pp[k] + r(-0.05f, 0.05f)));
            for (int i = 0; i <= 10; i++) {
                int a = (int) ((0.1f - 0.009f * i) * 256);
                float o = gain[k] * 0.1f * i, s = Xs.sin(pp[k] + o), m = Xs.sin(pp[k] - o);
                grain(ax + (bx - ax) * s, ay + (by - ay) * s, col[k], a);
                grain(ax + (bx - ax) * m, ay + (by - ay) * m, col[k], a);
            }
        }
    }

    // ------------------------------------------------------------------ Moire (Jamie Zawinski, Michael Bayne)

    static final class Moire extends XsPix {
        private int y, ox, oy, factor;
        private int[] pal;
        private float hold;

        @Override void start() { y = 0; hold = 0; next(); }

        private void next() {
            float[][] p = new float[2][];
            for (int i = 0; i < 2; i++) p[i] = new float[]{r(0, 360), r(0.2f, 1), i == 0 ? r(0.6f, 1) : r(0, 0.7f)};
            pal = Xs.loop(p, 64);
            ox = rnd.nextInt(bw) - bw / 2; oy = rnd.nextInt(bh) - bh / 2;
            factor = 1 + rnd.nextInt(50);
        }

        @Override void tick(float dt) {
            if (hold > 0) { hold -= dt; if (hold <= 0) { y = 0; next(); } return; }
            for (int e = Math.min(bh, y + 20); y < e; y++) {
                int b = (y + oy) * (y + oy);
                for (int x = 0; x < bw; x++) px[y * bw + x] = pal[((x + ox) * (x + ox) + b) / factor & 63];
            }
            if (y >= bh) hold = 5;
        }
    }

    // ------------------------------------------------------------------ Squiral (Jeff Epler)

    static final class Squiral extends XsPix {
        private static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};
        private int gw, gh, count, cov, clear;
        private boolean[] fill;
        private int[] wx, wy, dir, col, pal;
        private boolean[] cw;

        { sharp = true; }

        @Override void start() {
            gw = bw / 2; gh = bh / 2;
            count = Math.max(1, gw / 32);
            fill = new boolean[gw * gh];
            pal = Xs.uniform(rnd, 100);
            wx = new int[count]; wy = new int[count]; dir = new int[count]; col = new int[count]; cw = new boolean[count];
            for (int i = 0; i < count; i++) place(i);
            cov = 0; clear = gh;
        }

        private void place(int i) { wx[i] = rnd.nextInt(gw); wy[i] = rnd.nextInt(gh); col[i] = rnd.nextInt(pal.length); cw[i] = rnd.nextBoolean(); dir[i] = rnd.nextInt(4); }

        private int at(int x, int y) { return Math.floorMod(y, gh) * gw + Math.floorMod(x, gw); }

        private void cell(int i, int c) {
            int p = i / gw * 2 * bw + i % gw * 2;
            px[p] = px[p + 1] = px[p + bw] = px[p + bw + 1] = c;
        }

        private boolean go(int i, int d) {
            int a = at(wx[i] + DX[d], wy[i] + DY[d]), b = at(wx[i] + 2 * DX[d], wy[i] + 2 * DY[d]);
            if (fill[a] || fill[b]) return false;
            fill[a] = fill[b] = true;
            cell(a, pal[col[i]]); cell(b, pal[col[i]]);
            cov += 2;
            wx[i] = b % gw; wy[i] = b / gw; dir[i] = d;
            return true;
        }

        private void wipe(int y) { for (int i = y * gw; i < y * gw + gw; i++) { fill[i] = false; cell(i, back); } }

        @Override void tick(float dt) {
            for (int k = ticks(dt, 75, 4); k > 0; k--) {
                if (clear < gh) {
                    for (int j = 0; j < 2 && clear < gh; j++) { wipe(clear); wipe(gh - 1 - clear); if (++clear > gh / 2) clear = gh; }
                } else if (cov > 0.75f * gw * gh) { clear = 0; cov = 0; }
                for (int i = 0; i < count; i++) {
                    if (rnd.nextInt(200) == 0) cw[i] = rnd.nextBoolean();
                    int t = cw[i] ? 1 : 3, d = dir[i];
                    if (!go(i, d + t & 3) && !go(i, d) && !go(i, d - t & 3)) place(i);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Substrate (J. Tarbell, Mike Kershaw)

    static final class Substrate extends XsPix {
        private static final int MAX = 100, GRAINS = 64, OPEN = 10001;
        private static final float STEP = 0.42f, RAD = 0.017453293f;
        private static final int[] COL = {0x201F21, 0x262C2E, 0x352626, 0x372B27, 0x302C2E, 0x392B2D, 0x323229, 0x3F3229, 0x38322E, 0x2E333D, 0x333A3D, 0x473329, 0x40392C, 0x47402E,
                0x4E402C, 0x4E4738, 0x584037, 0x65472D, 0x6D5D3D, 0x745530, 0x745D32, 0x746433, 0x7C6C36, 0x523152, 0x444842, 0x4C5647, 0x655D45, 0x6C5D4E, 0x746C43, 0x7C6C4B,
                0x6B734B, 0x7B7B4A, 0x6B6C55, 0x696D5E, 0x7B6C5D, 0x6A745D, 0x727B52, 0x57746E, 0x687466, 0x9C542B, 0x9D5B35, 0x936B36, 0xAA7330, 0xC45A27, 0xD95223, 0xD85A20,
                0xE57037, 0x836C4B, 0x82735C, 0x937352, 0x817B63, 0x927B63, 0xD9893B, 0xE49832, 0xDFA133, 0xF0AB3B, 0x8A8A59, 0xB29A58, 0x89826B, 0x9A8262, 0x888B7C, 0x909A7A,
                0xA28262, 0xA99968, 0x99A160, 0xCA8148, 0xEB8D43, 0xC29160, 0xD1A977, 0xC9B97F, 0xF0E27B, 0x9F928B, 0xC0B999, 0xE6B88F, 0xC8C187, 0xE0C886, 0xF2CC85, 0xF5DA83,
                0xECDE9D, 0xF5D294, 0xF4E784, 0xF4E18A, 0xE7D8A7, 0xF1D4A5, 0xF4DBAD, 0xF4DBB5, 0xF4E2AD, 0xF5E9AD, 0xF4E3BE, 0xF7F0B6, 0xD9D1C1, 0xE0D0C0, 0xF1DDC6, 0xE8E1C0,
                0xF3EDC7, 0xF6ECCE, 0xEFEFD0};
        private static final class Crack { float x, y, t, ys, xs, inc, deg, p, g; boolean curved; int col; }
        private final Crack[] c = new Crack[MAX];
        private int n, cycles;
        private int[] grid;

        { back = 0xFFFFFFFF; }

        @Override void start() {
            grid = new int[bw * bh];
            Arrays.fill(grid, OPEN);
            n = cycles = 0;
            for (int i = 0; i < 3; i++) make();
        }

        private void make() {
            if (n >= MAX) return;
            Crack k = new Crack();
            k.g = r(-0.01f, 0.19f);
            k.col = COL[rnd.nextInt(COL.length)];
            k.x = rnd.nextInt(bw); k.y = rnd.nextInt(bh); k.t = rnd.nextInt(360);
            c[n++] = k;
            find(k);
        }

        private void find(Crack k) {
            int at = -1;
            for (int i = 0; i < 10000 && at < 0; i++) { int p = rnd.nextInt(grid.length); if (grid[p] < 10000) at = p; }
            if (at < 0) {
                at = Math.max(0, Math.min(bh - 1, (int) k.y)) * bw + Math.max(0, Math.min(bw - 1, (int) k.x));
                grid[at] = (int) k.t;
            }
            float a = grid[at] + (rnd.nextBoolean() ? 90 : -90) + r(-2, 2.1f);
            k.curved = rnd.nextInt(100) < 33;
            if (k.curved) {
                float rr = (10 + rnd.nextInt((bw + bh) / 2)) * (rnd.nextBoolean() ? 1 : -1), i = STEP / rr;
                k.deg = 0; k.inc = i / RAD;
                k.ys = rr * (float) Math.sin(i); k.xs = rr * (1 - (float) Math.cos(i));
            }
            k.x = at % bw + 0.61f * Xs.cos(a * RAD); k.y = at / bw + 0.61f * Xs.sin(a * RAD); k.t = a;
        }

        private void sand(Crack k) {
            float rx = k.x, ry = k.y, sx = 0.81f * Xs.sin(k.t * RAD), sy = -0.81f * Xs.cos(k.t * RAD);
            int cx, cy;
            do { rx += sx; ry += sy; cx = (int) rx; cy = (int) ry; } while (rx >= 0 && ry >= 0 && cx < bw && cy < bh && grid[cy * bw + cx] > 10000);
            k.g = Math.max(0, Math.min(1, k.g + r(-0.05f, 0.05f)));
            float w = k.g / (GRAINS - 1);
            for (int i = 0; i < GRAINS; i++) {
                float s = Xs.sin(k.p + Xs.sin(i * w));
                blend((int) (k.x + (rx - k.x) * s), (int) (k.y + (ry - k.y) * s), k.col, (int) ((0.1f - i / (GRAINS * 10f)) * 256));
            }
        }

        private void move(Crack k) {
            float cs = Xs.cos(k.t * RAD), sn = Xs.sin(k.t * RAD);
            if (!k.curved) { k.x += STEP * cs; k.y += STEP * sn; }
            else { k.x += k.ys * cs + k.xs * sn; k.y += k.ys * sn - k.xs * cs; k.t += k.inc; k.deg += Math.abs(k.inc); }
            float fx = k.x + r(-0.33f, 0.33f), fy = k.y + r(-0.33f, 0.33f);
            int cx = (int) fx, cy = (int) fy;
            if (fx < 0 || fy < 0 || cx >= bw || cy >= bh) {
                k.x = rnd.nextInt(bw); k.y = rnd.nextInt(bh); k.t = rnd.nextInt(360);
                find(k); make();
                return;
            }
            sand(k);
            int p = cy * bw + cx;
            px[p] = 0xFF000000;
            if (k.curved && k.deg > 360) { find(k); make(); }
            else if (grid[p] > 10000 || Math.abs(grid[p] - k.t) < 5) grid[p] = (int) k.t;
            else { find(k); make(); }
        }

        @Override void tick(float dt) {
            for (int q = ticks(dt, 55, 3); q > 0; q--) {
                for (int i = 0, m = n; i < m; i++) move(c[i]);
                if (++cycles >= 7000) { rest = 6; return; }
            }
        }
    }

    // ------------------------------------------------------------------ Thornbird (Tim Auckland)

    static final class Thornbird extends XsPix {
        private static final int N = 1200, KEEP = 16;
        private final int[][] pts = new int[KEEP][N];
        private final int[] col = new int[KEEP];
        private double b, i, j, f1, f2, th, ph, dth, dph;
        private int inc, pix;
        private int[] pal;

        @Override void start() {
            b = i = j = 0.1; inc = 0;
            f1 = 500 + rnd.nextInt(4500); f2 = 200 + rnd.nextInt(1800);
            th = ph = 0; dth = r(-0.0015f, 0.0015f); dph = r(-0.005f, 0.005f);
            pal = Xs.smooth(rnd, 64);
            for (int[] p : pts) Arrays.fill(p, -1);
        }

        @Override void tick(float dt) {
            for (int q = ticks(dt, 60, 3); q > 0; q--) {
                double a = 1.99 + 0.4 * Math.sin(inc / f1) + 0.05 * Math.cos(inc / f2), c = 0.80 + 0.15 * Math.cos(inc / f1) + 0.05 * Math.sin(inc / f2);
                th += dth; ph += dph;
                float st = Xs.sin((float) th), ct = Xs.cos((float) th), sp = Xs.sin((float) ph), cp = Xs.cos((float) ph);
                int s = inc % KEEP;
                for (int k = 0; k < N; k++) {
                    double oj = j, oi = i;
                    j = oi;
                    i = (1 - c) * Xs.cos((float) (Math.PI * a * oj)) + c * b;
                    b = oj;
                    int x = (int) (bw / 2f * (1 + st * j + ct * cp * i - ct * sp * b)), y = (int) (bh / 2f * (1 - ct * j + st * cp * i - st * sp * b));
                    pts[s][k] = x < 0 || y < 0 || x >= bw || y >= bh ? -1 : y * bw + x;
                }
                if (inc % 6 == 0) pix = (pix + 1) % pal.length;
                col[s] = pal[pix];
                inc++;
            }
            Arrays.fill(px, back);
            for (int k = 0; k < KEEP; k++) { int s = (inc + k) % KEEP, c = col[s]; for (int p : pts[s]) if (p >= 0) px[p] = c; }
        }
    }
}
