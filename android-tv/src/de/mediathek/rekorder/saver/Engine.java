package de.mediathek.rekorder.saver;

import java.util.Arrays;
import java.util.Random;

/**
 * „Bunte Vierecke“ nach plot.py: viele Läufer zeichnen gleichzeitig eckige Spiralen in freie Flächen,
 * bis kein freier Platz mehr gefunden wird. Reines Java ohne Android.
 *
 * Je Zelle werden nur Viereck-Nummer und Schrittnummer gespeichert; die Farbe wird daraus berechnet.
 * So lässt sich das ganze Bild bei jeder Regler-Änderung sofort umfärben.
 */
final class Engine {
    private static final int FRAME = -1;

    int w, h;                 // Raster (Bildschirm / Pixelgröße)
    boolean full;             // Bild fertig
    private int[] own;        // 0 = frei, FRAME = Rahmen, sonst Viereck-Nummer
    private int[] num;        // Schritt innerhalb des Vierecks
    private Params p;
    private final Random rnd;

    // Läufer (plot.py: class rec)
    private int recs, cur, voll, alive;
    private int[] x, y, ri, n, id;
    private int margin, tries;

    // Vierecke: Zufallswert und daraus berechnete Grundfarbe
    private int squares, firstGen;
    private int[] seed = new int[4096];
    private float[] pr = new float[4096], pg = new float[4096], pb = new float[4096];
    private float floor, inc;

    Engine(long s) { rnd = new Random(s); }

    /** wie zz() in plot.py: ganze Zahl von a bis b-1 */
    private int zz(int a, int b) { return b <= a ? a : a + rnd.nextInt(b - a); }

    void reset(Params params, int screenW, int screenH) {
        int cell = params.v[Params.PIXEL];
        int nw = (screenW + cell - 1) / cell, nh = (screenH + cell - 1) / cell;
        if (own == null || nw != w || nh != h) {
            w = nw; h = nh;
            own = new int[w * h];
            num = new int[w * h];
        } else {
            Arrays.fill(own, 0);
            Arrays.fill(num, 0);
        }
        int border = params.v[Params.RAHMEN];
        for (int b = 0; b < border; b++) {
            for (int i = 0; i < w; i++) { own[b * w + i] = FRAME; own[(h - 1 - b) * w + i] = FRAME; }
            for (int i = 0; i < h; i++) { own[i * w + b] = FRAME; own[i * w + w - 1 - b] = FRAME; }
        }
        margin = Math.max(border, params.v[Params.RAND] / cell);
        recs = params.v[Params.ANZAHL];
        if (recs == 0) {
            int t = Params.TEILER[params.v[Params.MENGE]];
            recs = Params.count(screenW * screenH, t == 0 ? zz(2, 5) : t / 100f);
        }
        x = new int[recs]; y = new int[recs]; ri = new int[recs]; n = new int[recs]; id = new int[recs];
        squares = 1;                       // Nummer 0 bleibt frei
        firstGen = recs;
        cur = 0; voll = 0; alive = recs; full = false;
        setColors(params);
        for (int i = 0; i < recs; i++) {
            x[i] = zz(margin, w - margin);
            y[i] = zz(margin, h - margin);
            ri[i] = 2;
            id[i] = newSquare();
        }
    }

    /** Farb-Regler übernehmen; danach {@link #paint} für das ganze Bild aufrufen */
    void setColors(Params params) {
        p = params;
        floor = p.v[Params.DUNKEL];
        inc = Params.SCHRITTE[p.v[Params.SCHRITT]] / 100f;
        tries = Params.SUCHEN[p.v[Params.SUCHE]];
        for (int i = 1; i < squares; i++) base(i);
    }

    private int newSquare() {
        if (squares == seed.length) {
            int l = squares * 2;
            seed = Arrays.copyOf(seed, l);
            pr = Arrays.copyOf(pr, l); pg = Arrays.copyOf(pg, l); pb = Arrays.copyOf(pb, l);
        }
        seed[squares] = rnd.nextInt();
        base(squares);
        return squares++;
    }

    private boolean free(int cx, int cy) {
        return cx >= 0 && cy >= 0 && cx < w && cy < h && own[cy * w + cx] == 0;
    }

    /** ifnext(...) == 0: der nächste Punkt in der Richtung ist frei. 1 oben, 2 rechts, 3 unten, 4 links */
    private boolean open(int cx, int cy, int dir) {
        return free(cx + (dir == 2 ? 1 : dir == 4 ? -1 : 0), cy + (dir == 3 ? 1 : dir == 1 ? -1 : 0));
    }

    /** Ein Schritt des nächsten Läufers. Ergebnis: gezeichnete Zelle oder -1 */
    int step() {
        if (full) return -1;
        while (ri[cur] == -1) cur = (cur + 1) % recs;
        int i = cur;
        cur = (cur + 1) % recs;

        if (ri[i] == 0) {                  // neuen Startpunkt suchen
            boolean found = false;
            for (int s = 0; s <= tries; s++) {
                int nx = zz(margin, w - margin), ny = zz(margin, h - margin);
                if (own[ny * w + nx] == 0) {
                    x[i] = nx; y[i] = ny; n[i] = 0;
                    id[i] = newSquare();
                    ri[i] = zz(1, 4);
                    found = true;
                    break;
                }
            }
            if (!found) {
                ri[i] = -1;
                voll++; alive--;
                if (voll > recs - recs * 0.1f || alive == 0) full = true;
                return -1;
            }
        }

        int cx = x[i], cy = y[i], d = ri[i];
        // immer nach innen abbiegen, wenn dort frei ist -> Spirale
        if (d == 2 && open(cx, cy, 3)) d = 3;
        if (d == 3 && open(cx, cy, 4)) d = 4;
        if (d == 4 && open(cx, cy, 1)) d = 1;
        if (d == 1 && open(cx, cy, 2)) d = 2;

        int c = cy * w + cx;
        own[c] = id[i];
        num[c] = n[i]++;

        int blocked = 0;
        if (d == 1) { if (open(cx, cy, 1)) cy--; else { d = 4; blocked++; } }
        if (d == 4) { if (open(cx, cy, 4)) cx--; else { d = 3; blocked++; } }
        if (d == 3) { if (open(cx, cy, 3)) cy++; else { d = 2; blocked++; } }
        if (d == 2) { if (open(cx, cy, 2)) cx++; else { d = 1; blocked++; } }
        x[i] = cx; y[i] = cy;
        ri[i] = blocked == 4 ? 0 : d;
        return c;
    }

    // ---------------------------------------------------------------- Farben

    private static int mix(int s) {
        s ^= s >>> 16; s *= 0x7feb352d; s ^= s >>> 15; s *= 0x846ca68b; return s ^ (s >>> 16);
    }

    private static float u(int s, int k) { return (mix(s + k * 0x9e3779b9) >>> 8) / (float) (1 << 24); }

    private static float in(float u, float a, float b) { return a + u * (b - a); }

    /** Grundfarbe (hellste Stufe) eines Vierecks aus Zufallswert und Reglern */
    private void base(int q) {
        int s = seed[q];
        float a = u(s, 1), b = u(s, 2), c = u(s, 3);
        float[] o = new float[3];
        switch (p.v[Params.SCHEMA]) {
            case 0:
                if (q <= firstGen && (q & 1) == 1) rgb(o, in(a, 150, 240), in(b, 10, 150), in(c, 10, 50));
                else if (q <= firstGen) rgb(o, in(a, 10, 50), in(b, 10, 170), in(c, 10, 250));
                else rgb(o, in(a, 20, 200), in(b, 20, 200), in(c, 20, 200));
                break;
            case 1:
                rgb(o, in(a, p.v[Params.R0], p.v[Params.R1]), in(b, p.v[Params.G0], p.v[Params.G1]),
                        in(c, p.v[Params.B0], p.v[Params.B1]));
                break;
            case 2: hsv(o, a * 360, in(b, .7f, 1), in(c, 170, 240)); break;
            case 3: hsv(o, in(a, -15, 52), in(b, .75f, 1), in(c, 130, 250)); break;
            case 4: hsv(o, in(a, 165, 245), in(b, .55f, 1), in(c, 110, 240)); break;
            case 5: hsv(o, in(a, 34, 50), in(b, .55f, .95f), in(c, 120, 250)); break;
            case 6: hsv(o, in(a, 65, 150), in(b, .5f, .95f), in(c, 80, 210)); break;
            case 7: hsv(o, in(a, 250, 325), in(b, .5f, 1), in(c, 120, 245)); break;
            case 8: hsv(o, a * 360, in(b, .2f, .45f), in(c, 200, 250)); break;
            case 9: hsv(o, (int) (a * 6) * 60 + in(b, -8, 8), 1, 255); break;
            default: hsv(o, 0, 0, in(a, 90, 245));
        }
        // Helligkeit, Sättigung, Farbton
        float max = Math.max(o[0], Math.max(o[1], o[2])), min = Math.min(o[0], Math.min(o[1], o[2]));
        float sat = max <= 0 ? 0 : (max - min) / max;
        hsv(o, hue(o[0], o[1], o[2]) + p.v[Params.TON], Math.min(1, sat * p.v[Params.SATT] / 100f),
                Math.min(255, max * p.v[Params.HELL] / 100f));
        pr[q] = o[0]; pg[q] = o[1]; pb[q] = o[2];
    }

    private static void rgb(float[] o, float r, float g, float b) { o[0] = r; o[1] = g; o[2] = b; }

    private static float hue(float r, float g, float b) {
        float max = Math.max(r, Math.max(g, b)), d = max - Math.min(r, Math.min(g, b));
        if (d <= 0) return 0;
        if (max == r) return 60 * (g - b) / d;
        if (max == g) return 60 * (b - r) / d + 120;
        return 60 * (r - g) / d + 240;
    }

    private static float chan(float k, float s, float v) {
        k = k % 6; if (k < 0) k += 6;
        return v - v * s * Math.max(0, Math.min(1, Math.min(k, 4 - k)));
    }

    private static void hsv(float[] o, float h, float s, float v) {
        h /= 60;
        o[0] = chan(5 + h, s, v); o[1] = chan(3 + h, s, v); o[2] = chan(1 + h, s, v);
    }

    /**
     * Farbe einer Zelle als 0xAABBGGRR (Byte-Folge R,G,B,A für OpenGL). Wie in plot.py laufen alle drei Kanäle
     * gemeinsam bis zur dunkelsten Stufe hinunter und wieder hinauf, jeder hält an seiner eigenen Grenze.
     */
    int color(int cell, float[] t) {
        int q = own[cell];
        if (q == 0) return 0xFF000000;
        if (q == FRAME) return 0xFF000000 | p.v[Params.RAHMENHELL] * 0x010101;
        float r = pr[q], g = pg[q], b = pb[q];
        float max = Math.max(r, Math.max(g, b)), range = max - floor;
        if (range > 0) {
            float half = range / inc, m = num[cell];
            int k = (int) (m / (2 * half));
            float ph = m - k * 2 * half;
            boolean up = ph >= half;
            int turn = p.v[Params.RING] * (up ? k + 1 : k);
            if (turn != 0) {               // Farbwechsel genau an der dunkelsten Stelle, daher ohne Sprung
                float min = Math.min(r, Math.min(g, b));
                hsv(t, hue(r, g, b) + turn % 360, (max - min) / max, max);
                r = t[0]; g = t[1]; b = t[2];
            }
            if (up) {
                float l = floor + inc * (ph - half);
                r = Math.min(r, l); g = Math.min(g, l); b = Math.min(b, l);
            } else {
                float l = inc * ph;
                r = Math.max(Math.min(r, floor), r - l);
                g = Math.max(Math.min(g, floor), g - l);
                b = Math.max(Math.min(b, floor), b - l);
            }
        }
        return 0xFF000000 | (int) (b + .5f) << 16 | (int) (g + .5f) << 8 | (int) (r + .5f);
    }

    /** Ganzes Bild berechnen (auf alle Kerne verteilt) */
    void paint(int[] out) {
        final int ww = w;
        java.util.stream.IntStream.range(0, h).parallel().forEach(yy -> {
            float[] t = new float[3];
            for (int c = yy * ww, e = c + ww; c < e; c++) out[c] = color(c, t);
        });
    }

    int squareCount() { return squares - 1; }
}
