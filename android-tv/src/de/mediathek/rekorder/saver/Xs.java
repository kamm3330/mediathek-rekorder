package de.mediathek.rekorder.saver;

import android.graphics.Color;

import java.util.Random;

/** Gemeinsames für die Schoner nach XScreenSaver: Farbtabellen, schneller Sinus, Mischen. */
final class Xs {
    private Xs() {}

    private static final float[] SIN = new float[4097];
    static { for (int i = 0; i < SIN.length; i++) SIN[i] = (float) Math.sin(i * 2 * Math.PI / 4096); }

    static float sin(float a) { return SIN[(int) Math.floor(a * 651.8986f) & 4095]; }

    static float cos(float a) { return sin(a + 1.5707964f); }

    /** Deckende Farbe c mit Anteil a (0–256) über die Farbe old legen. */
    static int mix(int old, int c, int a) {
        int rb = old & 0xFF00FF, g = old & 0xFF00;
        rb += ((c & 0xFF00FF) - rb) * a >> 8;
        g += ((c & 0xFF00) - g) * a >> 8;
        return 0xFF000000 | rb & 0xFF00FF | g & 0xFF00;
    }

    static int lerp(int a, int b, float f) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * f), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * f),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    /** Weicher, geschlossener Farbverlauf über 2 bis 5 zufällige Farben (make_smooth_colormap). */
    static int[] smooth(Random r, int n) {
        int k = 2 + r.nextInt(4);
        float[][] p = new float[k][3];
        float s = 0, v = 0;
        while (s / k < 0.3f || v / k < 0.45f) {
            s = v = 0;
            for (float[] q : p) { q[0] = r.nextFloat() * 360; q[1] = r.nextFloat(); q[2] = 0.2f + 0.8f * r.nextFloat(); s += q[1]; v += q[2]; }
        }
        return loop(p, n);
    }

    static int[] loop(float[][] p, int n) {
        int[] c = new int[n];
        for (int i = 0; i < n; i++) {
            float f = (float) i * p.length / n;
            float[] a = p[(int) f % p.length], b = p[((int) f + 1) % p.length];
            f -= (int) f;
            float dh = ((b[0] - a[0]) % 360 + 540) % 360 - 180;
            c[i] = Saver.hsv(a[0] + dh * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f);
        }
        return c;
    }

    /** Einmal rund um den Farbkreis (make_uniform_colormap). */
    static int[] uniform(Random r, int n) {
        float s = 0.66f + r.nextFloat() * 0.34f, v = 0.66f + r.nextFloat() * 0.34f, h = r.nextFloat() * 360;
        int[] c = new int[n];
        for (int i = 0; i < n; i++) c[i] = Saver.hsv(h + 360f * i / n, s, v);
        return c;
    }

    static int[] random(Random r, int n) {
        int[] c = new int[n];
        for (int i = 0; i < n; i++) c[i] = Saver.hsv(r.nextFloat() * 360, 0.3f + 0.7f * r.nextFloat(), 0.4f + 0.6f * r.nextFloat());
        return c;
    }
}
