package de.mediathek.rekorder.saver;

import android.graphics.Color;
import android.graphics.Paint;

import java.util.Arrays;

/** Abstractile: Mosaike aus Linien. Nach dem gleichnamigen Schoner aus XScreenSaver von Steve Sundstrom (Lizenz: assets/xscreensaver-lizenzen.txt). */
final class Abstractile extends Saver.Painted {
    private static final int FLAT = 0, BLOCK = 1, NEON = 2, TILED = 3, UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3;
    private static final int[] BASE = {0x333333, 0x663300, 0x990000, 0xFF6600, 0xFFCC00, 0x666600, 0x006600, 0x009900, 0x336666, 0x000099, 0x3333FF, 0x6600CC, 0x6633FF, 0x993399, 0xCC33CC,
            0x333333, 0x996633, 0xCC9933, 0xFF0000, 0xFF9900, 0xFFFF00, 0x999900, 0x33CC00, 0x33FF33, 0x00CCCC, 0x33FFFF, 0x3366FF, 0x33CCFF, 0x9999FF, 0xFF99FF};

    private int lw, gx, gy, gn, li, objs, zi, filled, style, maxLen, ratio, open, block;
    private int elw, eli, phase, at, dmap, emap, dvar, evar, ddir, edir, layers;
    private boolean round, outline, force;
    private int[] line, z, pal, rco;
    private boolean[] hz, vt;
    private int[] lx, ly, ll, lc, lo, ex, ey, el;
    private boolean[] lh, eh;
    private long[] order, eorder;
    private float hold;
    private final int[] pattern = new int[4], shape = new int[4], mix = new int[4], csw = new int[4], wsx = new int[4], wsy = new int[4], sec = new int[4], c1 = new int[4], c2 = new int[4],
            c3 = new int[4], c4 = new int[4], wave = new int[4], wavel = new int[4], waveh = new int[4], rx1 = new int[4], ry1 = new int[4], rx2 = new int[4], ry2 = new int[4], rx3 = new int[4], ry3 = new int[4];

    { fps = 30; sharp = true; }

    private int rn(int n) { return rnd.nextInt(Math.max(1, n)); }

    @Override void begin() { eli = 0; plan(); }

    // ------------------------------------------------------------------ Bild planen

    private void plan() {
        style = rn(5) % 4;
        outline = rn(5) == 0;
        round = style == NEON || style != BLOCK && !outline && rn(6) == 0;
        lw = 2 + rn(6) % 4;
        if (style != FLAT || outline || round) lw += 2; else if (lw > 3) lw -= 2;
        if (style == TILED) lw++;
        gx = bw / lw; gy = bh / lw; gn = gx * gy;
        line = new int[gn]; hz = new boolean[gn]; vt = new boolean[gn]; z = new int[gn];
        lx = new int[gn + 2]; ly = new int[gn + 2]; ll = new int[gn + 2]; lc = new int[gn + 2]; lo = new int[gn + 2]; lh = new boolean[gn + 2]; order = new long[gn + 2];
        for (int i = 0; i < gn; i++) z[i] = i;
        for (int i = 0; i < gn; i++) { int k = rn(gn), t = z[k]; z[k] = z[i]; z[i] = t; }
        li = objs = zi = filled = 0;
        maxLen = lw > 6 ? 2 + rn(4) : lw > 4 ? 2 + rn(8) % 6 : lw > 2 ? 2 + rn(12) % 8 : 2 + rn(15) % 10;
        ratio = 4 + rn(4) + rn(4);
        force = rn(6) == 0;
        colors();
        layers = rnd.nextBoolean() ? 2 : rnd.nextBoolean() ? 1 : rnd.nextBoolean() ? 3 : 4;
        for (int i = 0; i < 4; i++) {
            pattern[i] = rn(40); shape[i] = rn(18); mix[i] = rn(20);
            int n = lw == 2 ? 20 + rn(12) : lw == 3 ? 16 + rn(8) : lw == 4 ? 12 + rn(6) : lw == 5 ? 10 + rn(5) : lw == 6 ? 8 + rn(4) : 5 + rn(5);
            csw[i] = Math.max(5, gy / n);
            wsx[i] = rn(8); wsy[i] = rn(8); sec[i] = rn(5);
            if (sec[i] < 2) csw[i] /= 2;
            c1[i] = 2 + rn(5); c2[i] = 2 + rn(5); c3[i] = 2 + rn(5); c4[i] = 2 + rn(5);
            wave[i] = rn(6); wavel[i] = csw[i] * (2 + rn(6)); waveh[i] = csw[i] * (1 + rn(3));
            rx1[i] = gx / 10 + rn(gx * 8 / 10); ry1[i] = gy / 10 + rn(gy * 8 / 10);
            rx2[i] = gx * 2 / 10 + rn(gx * 6 / 10); ry2[i] = gy * 2 / 10 + rn(gy * 6 / 10);
            rx3[i] = gx * 3 / 10 + rn(gx * 4 / 10); ry3[i] = gy * 3 / 10 + rn(gy * 4 / 10);
        }
        dmap = 20 + rn(20); dvar = dmap > 22 ? 100 : 10 + csw[0] * rn(5); ddir = rnd.nextBoolean() ? 1 : -1;
        emap = (dmap + 10 + rn(10)) % 20; evar = 10 + csw[0] * rn(5); edir = rnd.nextBoolean() ? 1 : -1;
        phase = 0;
    }

    private void colors() {
        int k = rn(15), n;
        if (style != FLAT) {
            n = 4 + rn(4);
            pal = new int[n];
            int c = rn(15), way = rn(4);
            for (int i = 0; i < n; i++) {
                c = way == 0 ? rn(30) : way == 1 ? rn(15) : way == 2 ? (c + 1 + rn(2)) % 15 : (c + 1) % 15;
                pal[i] = Xs.lerp(0xFF000000 | BASE[c], 0xFF000000 | rnd.nextInt(0x1000000), 0.12f);
            }
        } else if (k < 4) {
            int a = k % 2 == 0 ? rnd.nextInt() : BASE[rn(30)], b = k < 2 ? rnd.nextInt() : -1;
            n = 5 + rn(5);
            pal = new int[n];
            for (int i = 0; i < n; i++) pal[i] = Xs.lerp(a, b, (float) i / n);
        } else if (k < 8) {
            float[][] p = new float[3][];
            for (int i = 0; i < 3; i++) p[i] = new float[]{r(0, 360), r(0.4f, 1), r(0.4f, 1)};
            pal = Xs.loop(p, 8 + rn(12));
        } else if (k < 10) pal = Xs.smooth(rnd, 12 + 6 * rn(4));
        else if (k == 10) pal = Xs.uniform(rnd, 12 + 6 * rn(4));
        else if (k < 14) {
            int m = k < 12 ? 2 : 3, c = rn(15);
            pal = new int[5 * m];
            for (int j = 0; j < m; j++, c = (c + 3 + rn(5)) % 15) for (int i = 0; i < 5; i++) pal[i * m + j] = Xs.lerp(BASE[c], -1, i / 7f);
        } else pal = Xs.random(rnd, 12 + 6 * rn(4));
        for (int i = 0; i < pal.length; i++) pal[i] |= 0xFF000000;
        rco = new int[pal.length];
        for (int i = 0; i < rco.length; i++) rco[i] = i;
        for (int i = 0; i < rco.length; i++) { int j = rn(rco.length), t = rco[i]; rco[i] = rco[j]; rco[j] = t; }
    }

    // ------------------------------------------------------------------ Muster

    private int dist(int x1, int x2, int y1, int y2, int s) {
        double a = x1 - x2, b = y1 - y2;
        a *= a; b *= b;
        switch (s) {
            case 0: break;
            case 1: a *= c1[0] * 2; break;
            case 2: b *= c2[0] * 2; break;
            default: a = a * c1[0] / c2[0]; b = b * c3[0] / c4[0];
        }
        return (int) Math.sqrt(a + b);
    }

    private int wave(int x, int h, int l, int kind) {
        l = Math.max(1, l + 1);
        switch (kind) {
            case 0: return (int) (Math.cos(x * Math.PI / l) * h);
            case 1: case 2: return (int) (Math.cos(x * Math.PI / l) * h) + (int) (Math.sin(x * Math.PI / l / c1[1]) * h);
            case 3: return Math.abs(x % (l * 2) - l) * h / l;
            case 4: return Math.abs(x % (l * 4) - l * 2) * h * 3 / l;
            case 5: return x % l * h / l;
            default: return 0;
        }
    }

    private static int min(int a, int b, int c) { return Math.min(Math.min(a, b), c); }

    private int shape(int x, int y, int rx, int ry, int n) {
        int ax = Math.abs(x - rx), ay = Math.abs(y - ry);
        switch (shape[n]) {
            case 0: case 1: case 2: return 1 + Math.max(ax * c1[n] / c2[n], ay * c3[n] / c4[n]);
            case 3: case 4: return 1 + ax * c1[n] / c2[n] + ay * c3[n] / c4[n];
            case 5: return 1 + Math.min(Math.max(ax, ay) * 3 / 2, ax + ay);
            case 6: case 7: case 8: return 1 + dist(x, rx, y, ry, c1[n]);
            case 9: return 1 + gn / (1 + dist(x, rx, y, ry, c2[n]));
            case 10: return 1 + Math.min(ax * gx / (ay + 1), ay * gx / (ax + 1));
            case 11: return 1 + dist(x, rx, y, ry, c1[n]) * dist(x, rx * 3 % gx, y, ry * 5 % gy, c1[n]) / (1 + dist(x, rx * 4 % gx, y, ry * 7 % gy, c1[n]));
            case 12: return 1 + (int) Math.sqrt(ax * ay);
            case 13: return 1 + dist(x, rx, y, ry, 0) + dist(x, gx - rx, y, gy - ry, 0);
            default:
                switch (c4[n]) {
                    case 2: return 1 + min(x - rx, y - ry, (rx + ry - x - y) * 2 / 3);
                    case 3: return 1 + min(gx - x - rx, y - ry, (rx + ry - gx + x - y) * 2 / 3);
                    case 4: return 1 + min(x - rx, gy - y - ry, (rx + ry - x - gy + y) * 2 / 3);
                    default: return 1 + min(gx - x - rx, gy - y - ry, (rx + ry - gx + x - gy + y) * 2 / 3);
                }
        }
    }

    private int pattern(int x, int y, int n) {
        int ox = x, u = (int) (gy * 2 / Math.PI), v, cs = csw[n], a = c1[n], b = c2[n], c = c3[n], d = c4[n], half = a * cs / 2;
        switch (wsx[n]) {
            case 0: x += y / (1 + d); break;
            case 1: x += (gy - y) / (1 + d); break;
            case 2: x += wave(y, gx / (1 + a), gy, 0); break;
            case 3: x += wave(gy - y, gy / (1 + a), gy, 0); break;
            case 4: x += wave(y, half, u, 0); break;
            case 5: x -= wave(y, half, u, 0); break;
        }
        switch (wsy[0]) {
            case 0: y += ox / (1 + a); break;
            case 1: y += (gx - ox) / (1 + a); break;
            case 2: y += wave(ox, gx / (1 + a), gx, 0); break;
            case 3: y += wave(gx - ox, gx / (1 + a), gx, 0); break;
            case 4: y += wave(ox, half, u, 0); break;
            case 5: y -= wave(ox, half, u, 0); break;
        }
        int w = wave[n], x1 = rx1[n], y1 = ry1[n], x2 = rx2[n], y2 = ry2[n], x3 = rx3[n], y3 = ry3[n];
        switch (pattern[n]) {
            case 0: v = y; break;
            case 1: v = x; break;
            case 2: v = x + y * a / b; break;
            case 3: v = x - y * a / b; break;
            case 4: v = (y / cs * 3 + x / cs) * cs; break;
            case 5: v = ((x + y) / 2 / cs + (x + gy - y) / 2 / cs * 3) * cs; break;
            case 6: v = gx + Math.min(Math.abs(x - x3), Math.abs(y - y3)) * 2; break;
            case 7: v = Math.min(Math.min(Math.abs(x - x2), Math.abs(y - y2)), Math.min(Math.abs(x - x1), Math.abs(y - y1))) * 2; break;
            case 8: v = gx + Math.min(Math.abs(x - x3) * a / b + Math.abs(y - y2) * c / d, Math.abs(x - x3) * a / b - Math.abs(y - y3) * c / d) * 2; break;
            case 9: v = Math.min(Math.abs(x - x2) - Math.abs(y - y2), Math.abs(x - x1) - Math.abs(y - y1)) * 2; break;
            case 10: v = gy + y + wave(x, waveh[n], wavel[n], w); break;
            case 11: v = gx + x + wave(y, waveh[n], wavel[n], w); break;
            case 12: v = gx + x + y * a / b + wave(x, waveh[n], wavel[n], w); break;
            case 13: v = gx + x - y * a / b + wave(y, waveh[n], wavel[n], w); break;
            case 14: v = y + cs * d / c + wave(x + y / c * edir, cs / 2 * a / b, cs / 2 * b / a, w); break;
            case 15: v = x + cs * a / b + wave(y + x / c * edir, cs / 2 * a / b, cs / 2 * c / d, w); break;
            case 16: v = gy - y - x * a / c + cs * a * b + wave(x, cs / 3 * a * b, cs / 3 * c * b, w); break;
            case 17: v = x - y * a / c + cs * a * b + wave(y, cs / 3 * a * b, cs / 3 * c * b, w); break;
            case 18: v = y + y + cs * c + wave(x, cs / 3 * c, cs / 3 * b, w) + wave(x, cs / 3 * d, cs / 3 * a * 3 / 2, w); break;
            case 19: v = x + x + cs * a + wave(y, cs / 3 * a, cs / 3 * c, w) + wave(y, cs / 3 * b, cs / 3 * d * 3 / 2, w); break;
            case 20: case 21: case 22: v = shape(x, y, x3, y3, n); break;
            case 23: case 24: case 25: v = Math.min(shape(x, y, x1, y1, n), shape(x, y, x2, y2, n)); break;
            case 26: case 27: v = Math.min(shape(x, y, x2, y2, n), shape(x, y, gx - x2, gy - y2, n)); break;
            case 28: case 29: v = (shape(x, y, x1, y1, n) / cs + shape(x, y, x2, y2, n) / cs) * cs; break;
            case 30: case 31: v = (shape(x, y, x1, y1, n) + shape(x, y, x2, y2, n)) / 2; break;
            case 32: case 33: v = (shape(x, y, x1, y1, n) + shape(gx - x, gy - y, x1, y1, n)) / 2; break;
            case 34: case 35: v = min(shape(x, y, x3, y3, n), shape(x, y, x1, y1, n), shape(x, y, x2, y2, n)); break;
            case 36: case 37: v = (shape(x, y, x1, y1, n) + shape(x, y, x2, y2, n) + shape(x, y, x3, y3, n)) / 3; break;
            case 38: v = Math.min(Math.min(shape(x, y, x2, y2, n), shape(x, y, gx - x2, gy - y2, n)), Math.min(shape(x, y, gx - x2, y2, n), shape(x, y, x2, gy - y2, n))); break;
            default: v = Math.min(Math.min(shape(x, y, gx - x2 / 2, cs, n), shape(x, y, cs, y2 / 2, n)), Math.min(shape(x, y, x2 / 2, gy - cs, n), shape(x, y, gx - cs, gy - y2 / 2, n)));
        }
        if (sec[n] == 0) v = (int) Math.sqrt((int) Math.sqrt((double) Math.abs(v) * gx) * (double) gx);
        else if (sec[n] == 1) v = (int) ((double) v * v / gx);
        return Math.abs(v);
    }

    private int color(int x, int y) {
        int c = 0;
        for (int n = 0; n < layers; n++) {
            int v = pattern(x, y, n), s = v / csw[n];
            c = n == 0 ? s : mix[n] < 5 ? (c * csw[0] + v) / csw[n] : mix[n] < 12 ? c + s * pal.length / 2 : mix[n] < 16 ? c + s : mix[n] < 18 ? c - s
                    : mix[n] == 18 ? (c * x + v * (gx - x) / csw[n]) / gx : (c * y + v * (gy - y) / csw[n]) / gy;
        }
        return Math.floorMod(c, pal.length);
    }

    /** In welcher Reihenfolge eine Linie gemalt bzw. gelöscht wird. */
    private int order(int x, int y, int map, int de) {
        int a = Math.abs(x - rx3[de]), b = Math.abs(y - ry3[de]);
        switch (map) {
            case 0: return x;
            case 1: return y;
            case 2: return Math.min(x, gx - x) + 1;
            case 3: return Math.min(y, gy - y) + 1;
            case 4: return Math.max(a, b) + 1;
            case 5: return Math.min(Math.max(Math.abs(x - rx3[de] / 2), b), Math.max(Math.abs(x - gx + rx2[de] / 2), Math.abs(y - ry2[de]))) + 1;
            case 6: return Math.max(a, b * c1[de]) + 1;
            case 7: return Math.max(a * c1[de], b) + 1;
            case 8: return Math.min(a, b) + 1;
            case 9: return x * 3 / 4 + y + 1;
            case 10: return x * 3 / 4 + gy - y + 1;
            case 11: return (a + b) / 2 + 1;
            case 12: return Math.min(Math.abs(x - rx3[de] / 2) + b, Math.abs(x - gx + rx2[de] / 2) + Math.abs(y - ry2[de])) / 2 + 1;
            case 13: case 14: case 15: return dist(x, rx3[de], y, ry3[de], map - 13) + 1;
            case 16: return Math.min(dist(x, rx3[de] / 2, y, ry3[de], 0), dist(x, gx - rx2[de] / 2, y, ry2[de], 0)) + 1;
            case 17: return x + wave(gy + y, csw[0] * c1[0], csw[0] * c2[0], wave[de]);
            case 18: return y + wave(gx + x, csw[0] * c1[0], csw[0] * c2[0], wave[de]);
            case 19: return x + wave(gy + y + x / 5 * edir, csw[de] * c1[de], csw[de] * c2[de], wave[de]) + 1;
            case 20: return y + wave(gx + x + y / 5 * edir, csw[de] * c1[de], csw[de] * c2[de], wave[de]) + 1;
            case 21: case 22: return (lh[li] ? (c1[0] % 2 == 0 ? gx - x : y) + 10000 : -(c2[0] % 2 == 0 ? gx - x : y) - 10000) * (map == 21 ? 1 : -1);
            case 23: return ll[li] * 1000 + rn(5000);
            case 24: case 25: case 26: case 27: return lo[li] * 100;
            default: return (map < 34 ? rco[lc[li]] : lc[li]) * 1000 + rn(1000);
        }
    }

    // ------------------------------------------------------------------ Linien legen

    private int look(int x, int y, int p) {
        if (hz[p] || vt[p] && line[p] != 0 && hz[p]) return -1;
        int[] od = new int[4];
        int n = 0;
        if (y > 0 && line[p - gx] == 0) od[n++] = UP;
        if (y < gy - 1 && line[p + gx] == 0) od[n++] = DOWN;
        if (x > 0 && line[p - 1] == 0) od[n++] = LEFT;
        if (x < gx - 1 && line[p + 1] == 0) od[n++] = RIGHT;
        if (n == 0) return -1;
        int d = od[rn(n)], s = d == UP ? -gx : d == DOWN ? gx : d == LEFT ? -1 : 1, room = d == UP ? y : d == DOWN ? gy - 1 - y : d == LEFT ? x : gx - 1 - x;
        open = 0; block = 0;
        while (open <= maxLen && block == 0) { open++; block = open > room ? -1 : line[p + s * open]; }
        open--;
        return d;
    }

    private void add() {
        int p = z[zi++], x = p % gx, y = p / gx, d = look(x, y, p), from, len;
        boolean fresh = false;
        if (line[p] == 0) {
            if (d < 0) { // ringsum belegt: an einen Nachbarn anhängen
                do d = rn(4); while (d == UP && y == 0 || d == DOWN && y + 1 == gy || d == LEFT && x == 0 || d == RIGHT && x + 1 == gx);
                from = line[d == UP ? p - gx : d == DOWN ? p + gx : d == LEFT ? p - 1 : p + 1];
                len = 1;
            } else if (block > 0 && open < maxLen && rn(ratio) != 0) { from = block; len = open + 1; }
            else { from = 0; fresh = true; objs++; len = force ? 1 + rn(open) : open; }
        } else {
            if (d < 0) return;
            from = line[p];
            len = force ? 1 + rn(open) : open;
        }
        li++;
        ll[li] = len;
        lx[li] = d == LEFT ? x - len : x;
        ly[li] = d == UP ? y - len : y;
        lh[li] = d == LEFT || d == RIGHT;
        lo[li] = fresh ? objs : lo[from];
        lc[li] = fresh ? color(x, y) : lc[from];
        order[li] = key((order(x, y, dmap, 1) + rn(dvar) + rn(dvar)) * ddir, li);
        for (int i = 0, q = ly[li] * gx + lx[li]; i <= len; i++, q += lh[li] ? 1 : gx) {
            if (line[q] == 0) { line[q] = li; filled++; }
            if (lh[li]) hz[q] = true; else vt[q] = true;
        }
    }

    private static long key(int o, int i) { return (long) o << 32 | i; }

    // ------------------------------------------------------------------ Zeichnen

    private void rect(int x, int y, int rw, int rh, int c, float corner) {
        if (rw <= 0 || rh <= 0) return;
        paint.setColor(c);
        if (corner > 0) on.drawRoundRect(x, y, x + rw, y + rh, corner, corner, paint); else on.drawRect(x, y, x + rw, y + rh, paint);
    }

    private void line(int i) {
        int x = lx[i] * lw, y = ly[i] * lw, a = lh[i] ? (ll[i] + 1) * lw - 1 : lw - 1, b = lh[i] ? lw - 1 : (ll[i] + 1) * lw - 1, c = pal[lc[i]], n = lw / 2;
        switch (style) {
            case BLOCK:
                for (int s = n - 1; s >= 0; s--) rect(x + s, y + s, a - n + 1, b - n + 1, s == 0 ? Xs.lerp(c, -1, 0.25f) : Xs.lerp(c, Color.BLACK, 0.25f + 0.4f * s / n), 0);
                break;
            case NEON:
                for (int s = 0; s <= n; s++) rect(x + s, y + s, a - 2 * s, b - 2 * s, Xs.lerp(c, -1, 0.85f * s / (n + 1)), (lw - 1) / 2f - s);
                break;
            case TILED:
                rect(x, y, a, b, Xs.lerp(c, -1, 0.5f), 0);
                rect(x + 1, y + 1, a - 1, b - 1, Xs.lerp(c, Color.BLACK, 0.35f), 0);
                rect(x + 1, y + 1, a - 2, b - 2, c, 0);
                break;
            default:
                rect(x, y, a, b, c, round ? (lw - 1) / 2f : 0);
                if (outline) rect(x + 1, y + 1, a - 2, b - 2, Color.BLACK, 0);
        }
    }

    @Override void step(float dt) {
        paint.setStyle(Paint.Style.FILL);
        paint.setAntiAlias(false);
        switch (phase) {
            case 0: { // im Hintergrund planen, das alte Bild steht noch
                hold -= dt;
                long end = System.nanoTime() + 9_000_000;
                while (filled < gn && zi < gn && System.nanoTime() < end) add();
                if (filled < gn && zi < gn || hold > 0) return;
                Arrays.sort(order, 1, li + 1);
                eorder = new long[eli + 1];
                for (int i = 1; i <= eli; i++) eorder[i] = key((order(ex[i], ey[i], emap, 0) + rn(evar) + rn(evar)) * edir, i);
                Arrays.sort(eorder, 1, eli + 1);
                phase = 1; at = 1;
                return;
            }
            case 1: {
                for (int n = eli / 90 + 1; n > 0 && at <= eli; n--, at++) {
                    int i = (int) eorder[at];
                    rect(ex[i] * elw, ey[i] * elw, eh[i] ? (el[i] + 1) * elw : elw, eh[i] ? elw : (el[i] + 1) * elw, Color.BLACK, 0);
                }
                if (at > eli) { on.drawColor(Color.BLACK); phase = 2; at = 1; }
                return;
            }
            default:
                for (int n = li / 110 + 1; n > 0 && at <= li; n--, at++) line((int) order[at]);
                if (at <= li) return;
                ex = lx; ey = ly; el = ll; eh = lh; eli = li; elw = lw;
                hold = 5;
                plan();
        }
    }
}
