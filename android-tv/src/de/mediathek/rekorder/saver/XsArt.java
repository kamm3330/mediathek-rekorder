package de.mediathek.rekorder.saver;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.Arrays;

/**
 * Schoner aus Flächen und Linien. Nach den gleichnamigen Schonern aus XScreenSaver (Jamie Zawinski und andere,
 * Urheber und Lizenzen in assets/xscreensaver-lizenzen.txt), für diese App neu in Java geschrieben.
 */
final class XsArt {
    private XsArt() {}

    // ------------------------------------------------------------------ BoxFit (Jamie Zawinski)

    static final class BoxFit extends Saver.Painted {
        private static final int LIVE = 50, PAD = 3;
        private int[] x = new int[512], y = new int[512], s = new int[512], col = new int[512], pal;
        private boolean[] alive = new boolean[512];
        private int n;
        private boolean circles, across, growing;
        private float pause;

        { fps = 30; }

        @Override void begin() {
            n = 0; pause = 0; growing = true;
            circles = rnd.nextBoolean(); across = rnd.nextBoolean();
            pal = Xs.smooth(rnd, 64);
        }

        private boolean hits(int a) {
            if (x[a] - PAD < 0 || y[a] - PAD < 0 || x[a] + s[a] + 2 * PAD >= bw || y[a] + s[a] + 2 * PAD >= bh) return true;
            for (int b = 0; b < n; b++) {
                if (a == b) continue;
                if (circles) {
                    int dx = 2 * x[a] + s[a] - 2 * x[b] - s[b], dy = 2 * y[a] + s[a] - 2 * y[b] - s[b], d = s[a] + s[b] + 2 * PAD;
                    if (dx * dx + dy * dy < d * d) return true;
                } else if (x[a] - PAD < x[b] + s[b] && x[b] < x[a] + s[a] + PAD && y[a] - PAD < y[b] + s[b] && y[b] < y[a] + s[a] + PAD) return true;
            }
            return false;
        }

        private void paint(int i, int grow, int c, boolean fill) {
            paint.setStyle(fill ? Paint.Style.FILL : Paint.Style.STROKE);
            paint.setStrokeWidth(1);
            paint.setColor(c);
            float l = x[i] - grow, t = y[i] - grow, d = s[i] + 2 * grow;
            if (circles) on.drawCircle(l + d / 2, t + d / 2, d / 2, paint); else on.drawRect(l, t, l + d, t + d, paint);
        }

        private void show(int i) {
            if (s[i] <= 0) return;
            paint(i, 0, pal[col[i]], true);
            paint(i, 0, pal[(col[i] + 32) % 64], false);
        }

        @Override void step(float dt) {
            if (pause > 0) { pause -= dt; if (pause <= 0 && !growing && n == 0) restart(); return; }
            for (int k = ticks(dt, 30, 1); k > 0; k--) if (growing) grow(); else shrink();
        }

        private void grow() {
            int live = 0;
            for (int i = 0; i < n; i++) {
                if (!alive[i]) continue;
                if (hits(i)) { alive[i] = false; continue; }
                live++;
                x[i]--; y[i]--; s[i] += 2;
                show(i);
            }
            for (; live < LIVE; live++) {
                if (n == x.length) {
                    int m = n * 2;
                    x = Arrays.copyOf(x, m); y = Arrays.copyOf(y, m); s = Arrays.copyOf(s, m); col = Arrays.copyOf(col, m); alive = Arrays.copyOf(alive, m);
                }
                boolean ok = false;
                for (int t = 0; t < 100 && !ok; t++) { x[n] = PAD + rnd.nextInt(bw - PAD); y[n] = PAD + rnd.nextInt(bh - PAD); s[n] = 0; ok = !hits(n); }
                if (!ok) { growing = false; pause = 4; return; }
                alive[n] = true;
                col[n] = (across ? x[n] * 64 / bw : y[n] * 64 / bh) % 64;
                n++;
            }
        }

        private void shrink() {
            int left = 0;
            for (int i = 0; i < n; i++) {
                if (s[i] <= 0) continue;
                paint(i, 2, Color.BLACK, true);
                x[i]++; y[i]++; s[i] -= 2;
                if (s[i] > 0) { left++; show(i); }
            }
            if (left == 0) { n = 0; pause = 1; }
        }
    }

    // ------------------------------------------------------------------ Deco (Jamie Zawinski, Michael Bayne, Lars Huttar)

    static final class Deco extends Saver.Painted {
        private static final int WHITE = 0xFFE8E8E8;
        private int mode, c, min;
        private float wait, line;
        private int[] pal;

        { fps = 10; div = 1; }

        @Override void begin() { wait = 0; }

        @Override void step(float dt) {
            wait -= dt;
            if (wait > 0) return;
            wait = 6;
            mode = rnd.nextInt(4); // 0 = zufällig, 1 = weiche Farben, 2 = Goldener Schnitt, 3 = Mondrian
            boolean mondrian = mode == 3;
            pal = mondrian ? new int[]{WHITE, WHITE, WHITE, WHITE, 0xFFCF0000, 0xFF2000CF, 0xFFDFCF00, WHITE} : mode == 1 ? Xs.smooth(rnd, 64) : Xs.random(rnd, 64);
            line = mondrian ? w / 60f : Math.max(2, w / 640f);
            min = mondrian ? w / 8 : w / 40;
            on.drawColor(Color.BLACK);
            split(0, 0, bw, bh, 0);
        }

        private void split(float x, float y, float dw, float dh, int depth) {
            if (rnd.nextInt(12) < depth || dw < min || dh < min) {
                c = (c + 1) % pal.length;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(pal[c]);
                on.drawRect(x, y, x + dw, y + dh, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(line);
                paint.setColor(Color.BLACK);
                on.drawRect(x, y, x + dw, y + dh, paint);
                return;
            }
            float f = mode == 2 ? (rnd.nextBoolean() ? 0.618f : 0.382f) : 0.5f;
            if (mode >= 2 ? dw > dh : rnd.nextBoolean()) {
                split(x, y, dw * f, dh, depth + 1);
                split(x + dw * f, y, dw - dw * f, dh, depth + 1);
            } else {
                split(x, y, dw, dh * f, depth + 1);
                split(x, y + dh * f, dw, dh - dh * f, depth + 1);
            }
        }
    }

    // ------------------------------------------------------------------ Euler2D (Stephen Montgomery-Smith)

    static final class Euler2D extends Saver.Painted {
        private static final int V = 20, N = V + 900, DEG = 6, TAIL = 10, RIM = 500, COLS = 45;
        private final double[] x = new double[2 * N], tmp = new double[2 * N], d = new double[2 * N], old = new double[2 * N], xs = new double[2 * V], weight = new double[V], coef = new double[2 * DEG];
        private final boolean[] dead = new boolean[N];
        private final float[] last = new float[2 * N], rim = new float[4 * RIM], one = new float[4 * N];
        private final float[][] seg = new float[TAIL][4 * N];
        private final int[] count = new int[TAIL];
        private int time, edge;
        private int[] pal;
        private double p1, p2, cs, sn, scale, shx, shy;

        { fps = 40; }

        /** Form des Beckens: Bild des Einheitskreises unter einem Polynom. */
        private void poly(double a, double b) {
            double r = 0, s = 0, t;
            for (int k = DEG; k >= 1; k--) {
                if (k == 1) r += 1; else { r += coef[2 * k - 4]; s += coef[2 * k - 3]; }
                t = r * a - s * b; s = r * b + s * a; r = t;
            }
            p1 = r; p2 = s;
        }

        private double slope(double a, double b) {
            double r = 0, s = 0, t;
            for (int k = DEG; k >= 2; k--) {
                r += k * coef[2 * k - 4]; s += k * coef[2 * k - 3];
                t = r * a - s * b; s = r * b + s * a; r = t;
            }
            r += 1;
            return r * r + s * s;
        }

        private float sx() { return (float) ((p1 * cs - p2 * sn) * scale + shx); }

        private float sy() { return (float) ((p1 * sn + p2 * cs) * scale + shy); }

        @Override void begin() {
            double mag = 0;
            for (int k = 2; k <= DEG; k++) {
                double r = rnd.nextDouble() / k, a = rnd.nextDouble() * 2 * Math.PI;
                coef[2 * k - 4] = r * Math.cos(a); coef[2 * k - 3] = r * Math.sin(a);
                mag += k * r;
            }
            if (mag > 1e-4) for (int k = 0; k < 2 * DEG - 2; k++) coef[k] /= mag;
            double[] rx = new double[RIM], ry = new double[RIM];
            for (int k = 0; k < RIM; k++) { double a = 2 * Math.PI * k / RIM; poly(Math.cos(a), Math.sin(a)); rx[k] = p1; ry[k] = p2; }
            scale = 0;
            for (int q = 0; q < 18; q++) { // so drehen, dass das Bild am besten gefüllt ist
                double c = Math.cos(q * Math.PI / 18), s = Math.sin(q * Math.PI / 18), x0 = 9, x1 = -9, y0 = 9, y1 = -9;
                for (int k = 0; k < RIM; k++) {
                    double a = rx[k] * c - ry[k] * s, b = rx[k] * s + ry[k] * c;
                    x0 = Math.min(x0, a); x1 = Math.max(x1, a); y0 = Math.min(y0, b); y1 = Math.max(y1, b);
                }
                double z = Math.min((bw - 6) / (x1 - x0), (bh - 6) / (y1 - y0));
                if (z > scale) { scale = z; cs = c; sn = s; shx = bw / 2.0 - (x0 + x1) / 2 * z; shy = bh / 2.0 - (y0 + y1) / 2 * z; }
            }
            for (int k = 0; k <= RIM; k++) {
                p1 = rx[k % RIM]; p2 = ry[k % RIM];
                float a = sx(), b = sy();
                if (k < RIM) { rim[4 * k] = a; rim[4 * k + 1] = b; }
                if (k > 0) { rim[4 * k - 2] = a; rim[4 * k - 1] = b; }
            }
            for (int i = V; i < N; i++) {
                do {
                    double r = Math.sqrt(rnd.nextDouble()), a = rnd.nextDouble() * 2 * Math.PI;
                    x[2 * i] = r * Math.cos(a); x[2 * i + 1] = r * Math.sin(a);
                } while (slope(x[2 * i], x[2 * i + 1]) < rnd.nextDouble() * 4);
            }
            int n = 2 + rnd.nextInt(4), np = rnd.nextInt(n + 1);
            for (int k = 0; k < n; k++) {
                double r = Math.sqrt(rnd.nextDouble() * 0.77), a = rnd.nextDouble() * 2 * Math.PI, mx = r * Math.cos(a), my = r * Math.sin(a);
                r = 0.02 + rnd.nextDouble() * 0.1;
                for (int i = V * k / n; i < V * (k + 1) / n; i++) {
                    a = rnd.nextDouble() * 2 * Math.PI;
                    x[2 * i] = mx + r * Math.cos(a); x[2 * i + 1] = my + r * Math.sin(a);
                    weight[i] = (k < np ? 1 : -1) * 2.0 / V;
                }
            }
            Arrays.fill(dead, false);
            Arrays.fill(count, 0);
            time = 0;
            pal = Xs.uniform(rnd, COLS);
            edge = pal[rnd.nextInt(COLS)];
        }

        private void derive(double[] q) {
            for (int j = 0; j < V; j++) {
                double m = q[2 * j] * q[2 * j] + q[2 * j + 1] * q[2 * j + 1];
                xs[2 * j] = m < 1e-10 ? 1e9 : q[2 * j] / m; xs[2 * j + 1] = m < 1e-10 ? 1e9 : q[2 * j + 1] / m;
            }
            for (int i = 0; i < N; i++) {
                if (dead[i]) continue;
                double a = q[2 * i], b = q[2 * i + 1], u = 0, v = 0;
                for (int j = 0; j < V; j++) {
                    if (dead[j]) continue;
                    double e = a - q[2 * j], f = b - q[2 * j + 1], m = e * e + f * f;
                    if (m >= 1e-4) { u += weight[j] * f / m; v -= weight[j] * e / m; }
                    e = a - xs[2 * j]; f = b - xs[2 * j + 1]; m = e * e + f * f;
                    if (m < 1e-5) { dead[i] = true; break; }
                    u -= weight[j] * f / m; v += weight[j] * e / m;
                }
                double m = slope(a, b);
                if (m < 1e-5) dead[i] = true;
                d[2 * i] = u / m; d[2 * i + 1] = v / m;
            }
        }

        private void push(double[] to, double f, double g) {
            for (int i = 0; i < N; i++) {
                if (dead[i]) continue;
                double a = x[2 * i], b = x[2 * i + 1], e = f * d[2 * i] + g * old[2 * i], k = f * d[2 * i + 1] + g * old[2 * i + 1];
                if (e * e + k * k > 0.1 || a * a + b * b > 1 - 1e-5) dead[i] = true;
                else { to[2 * i] = a + e; to[2 * i + 1] = b + k; }
            }
        }

        @Override void step(float dt) {
            if (resting(dt)) return;
            for (int q = ticks(dt, 60, 2); q > 0; q--) {
                final double h = 0.0012;
                derive(x);
                if (time == 0) {
                    push(tmp, h / 2, 0);
                    System.arraycopy(d, 0, old, 0, d.length);
                    derive(tmp);
                    push(x, h, 0);
                } else {
                    push(x, 1.5 * h, -0.5 * h);
                    System.arraycopy(d, 0, old, 0, d.length);
                }
                int s = time % TAIL, n = 0;
                paint.setAntiAlias(false);
                paint.setStrokeWidth(0);
                paint.setColor(Color.BLACK);
                on.drawLines(seg[s], 0, count[s], paint);
                float[] g = seg[s];
                for (int i = V; i < N; i++) {
                    if (dead[i]) continue;
                    poly(x[2 * i], x[2 * i + 1]);
                    float a = sx(), b = sy();
                    if (time > 0) { g[n++] = last[2 * i]; g[n++] = last[2 * i + 1]; g[n++] = a; g[n++] = b; }
                    last[2 * i] = a; last[2 * i + 1] = b;
                }
                count[s] = n;
                for (int c = 0, m = n / 4; c < COLS; c++) {
                    int from = c * m / COLS, to = (c + 1) * m / COLS;
                    paint.setColor(pal[c]);
                    on.drawLines(g, from * 4, (to - from) * 4, paint);
                }
                paint.setColor(edge);
                on.drawLines(rim, paint);
                if (++time > 4000) { rest = 1; return; }
            }
        }
    }

    // ------------------------------------------------------------------ FluidBalls (Peter Birtles, Jamie Zawinski)

    static final class FluidBalls extends Saver {
        private static final int N = 300;
        private static final float E = 0.97f;
        private final float[] x = new float[N], y = new float[N], vx = new float[N], vy = new float[N], r = new float[N], m = new float[N];
        private float ax, ay, since, calm;
        private int col;

        @Override void init() {
            float max = h / 30f;
            for (int i = 0; i < N; i++) {
                r[i] = max * r(0.2f, 1);
                m[i] = r[i] * r[i] * r[i];
                x[i] = r(r[i], w - r[i]); y[i] = r(r[i], h - r[i]);
                vx[i] = r(-0.2f, 0.2f); vy[i] = r(-0.2f, 0.2f);
            }
            ax = 0; ay = h / 54000f; since = 0;
            col = hsv(55, 0.9f, 1);
        }

        private void shake() {
            float a = ax, b = ay;
            switch (rnd.nextInt(3)) {
                case 0: ax = -a; ay = -b; break;
                case 1: ax = b; ay = a; break;
                default: ax = -b; ay = -a;
            }
            since = 0;
            col = hsv(r(0, 360), r(0.6f, 1), 1);
        }

        private void move() {
            for (int a = 0; a < N; a++) for (int b = a + 1; b < N; b++) {
                float dx = x[b] - x[a], dy = y[b] - y[a], s = r[a] + r[b], d = dx * dx + dy * dy;
                if (d >= s * s || d == 0) continue;
                d = (float) Math.sqrt(d);
                dx /= d; dy /= d;
                float o = (s - d) / 2, ma = m[a], mb = m[b];
                x[a] -= o * dx; y[a] -= o * dy; x[b] += o * dx; y[b] += o * dy;
                float va = vx[a] * dx + vy[a] * dy, vb = vx[b] * dx + vy[b] * dy;
                float da = ((va * (ma - mb) + vb * 2 * mb) / (ma + mb) - va) * E, db = ((vb * (mb - ma) + va * 2 * ma) / (ma + mb) - vb) * E;
                vx[a] += da * dx; vy[a] += da * dy; vx[b] += db * dx; vy[b] += db * dy;
            }
            float moved = 0;
            for (int a = 0; a < N; a++) {
                if (x[a] <= r[a]) { x[a] = r[a]; vx[a] *= -E; }
                if (x[a] >= w - r[a]) { x[a] = w - r[a]; vx[a] *= -E; }
                if (y[a] <= r[a]) { y[a] = r[a]; vy[a] *= -E; }
                if (y[a] >= h - r[a]) { y[a] = h - r[a]; vy[a] *= -E; }
                vx[a] += ax; vy[a] += ay; x[a] += vx[a]; y[a] += vy[a];
                moved = Math.max(moved, Math.abs(vx[a]) + Math.abs(vy[a]));
            }
            calm = moved;
        }

        @Override void draw(Canvas c, float dt) {
            for (int k = ticks(dt, 100, 3); k > 0; k--) move();
            since += dt;
            if (since > 5 && calm < h / 2000f || since > 22) shake();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(col);
            for (int i = 0; i < N; i++) c.drawCircle(x[i], y[i], r[i], paint);
        }
    }

    // ------------------------------------------------------------------ HexaDrop (Jamie Zawinski)

    static final class HexaDrop extends Saver.Painted {
        private static final class Cell { float x, y, r, th, at, speed; int sides, c0, c1; }
        private Cell[] cell;
        private int[] pal;
        private float life;
        private final Path path = new Path();

        { fps = 30; }

        @Override void begin() {
            pal = Xs.smooth(rnd, 128);
            life = 60;
            int sides = new int[]{3, 3, 3, 4, 6, 6, 6, 6, 8, 8, 8}[rnd.nextInt(11)];
            boolean uniform = rnd.nextBoolean(), lock = !uniform && rnd.nextBoolean();
            float size = bw / 15f, r, th = (float) Math.PI / sides, dx, dy;
            switch (sides) {
                case 8: r = size * 0.75f; dx = dy = size; break;
                case 6: r = size / 1.732f; dx = size; dy = size * 0.866f; break;
                case 4: r = size * 0.7071f; dx = dy = size; break;
                default: r = 2 * size / 1.732f; th = (float) Math.PI / 6; dx = size; dy = size * 1.732f;
            }
            int gw = (int) (bw / dx) + 4, gh = (int) (bh / dy) + 4;
            cell = new Cell[gw * gh];
            for (int y = 0; y < gh; y++) for (int x = 0; x < gw; x++) {
                Cell c = cell[y * gw + x] = new Cell();
                c.sides = sides; c.r = r; c.th = th;
                c.x = x * dx; c.y = y * dy;
                if (sides == 8) {
                    if ((x & 1) == 1) { c.r = r / 2 * 1.1f; c.th = (float) Math.PI / 4; c.sides = 4; } else c.r = r * 1.02f - 1;
                    if ((y & 1) == 1) c.x -= size;
                } else if (sides == 6 && (y & 1) == 1) c.x -= size / 2;
                else if (sides == 3 && ((x ^ y) & 1) == 1) { c.th += Math.PI; c.y -= r / 2; }
                c.speed = uniform ? 1 : r(0.1f, 1);
                c.at = lock ? 0 : r(0, r);
                c.c0 = lock ? 0 : rnd.nextInt(pal.length);
                c.r += 0.7f;
            }
        }

        private void poly(Cell c, float r, int col) {
            path.rewind();
            for (int i = 0; i < c.sides; i++) {
                float a = i * 6.2831855f / c.sides + c.th, x = c.x + r * Xs.cos(a), y = c.y + r * Xs.sin(a);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            paint.setColor(col);
            on.drawPath(path, paint);
        }

        @Override void step(float dt) {
            if (resting(dt)) return;
            if ((life -= dt) < 0) { rest = 1; return; }
            paint.setStyle(Paint.Style.FILL);
            for (Cell c : cell) {
                poly(c, c.r, pal[c.c0]);
                if (c.at > 0.5f) poly(c, c.at, pal[c.c1]);
                c.at -= 16 * dt * c.speed;
                if (c.at < 0) { c.at = c.r; c.c1 = c.c0; c.c0 = c == cell[0] ? rnd.nextInt(pal.length) : cell[0].c0; }
            }
        }
    }
}
