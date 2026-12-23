package de.mediathek.rekorder.game;

import java.io.InputStream;

/** Wörterbuch: sortierte Wörter als Buchstaben-Nummern 0..28 (assets/woerter.bin, erzeugt von tools/mkwords.py). */
public final class Words {
    public static final String AB = "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÜ";
    private byte[] data = new byte[1 << 20];
    private int[] off = new int[1 << 16];
    public int size;

    public Words(InputStream in) throws java.io.IOException {
        java.io.BufferedInputStream s = new java.io.BufferedInputStream(in, 1 << 16);
        byte[] w = new byte[32];
        int end = 0, h;
        while ((h = s.read()) >= 0) {
            int same = h & 15, len = same + (h >> 4);
            for (int i = same; i < len; i++) w[i] = (byte) s.read();
            if (end + len > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            if (size + 2 > off.length) off = java.util.Arrays.copyOf(off, off.length * 2);
            System.arraycopy(w, 0, data, end, len);
            off[size++] = end;
            end += len;
            off[size] = end;
        }
    }

    private int at(int w, int pos) { return off[w] + pos < off[w + 1] ? data[off[w] + pos] : -1; }

    /** Erstes Wort in [lo,hi), dessen Buchstabe an pos >= c ist. */
    private int bound(int lo, int hi, int pos, int c) {
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (at(m, pos) < c) lo = m + 1; else hi = m;
        }
        return lo;
    }

    /** Wörter eines Bereichs (gemeinsamer Anfang der Länge pos) mit c als nächstem Buchstaben: lo<<32 | hi. */
    long next(long range, int pos, int c) {
        int lo = bound((int) (range >>> 32), (int) range, pos, c);
        return (long) lo << 32 | bound(lo, (int) range, pos, c + 1);
    }

    long all() { return size; }
    static boolean empty(long range) { return (int) (range >>> 32) >= (int) range; }
    /** Ist der gemeinsame Anfang selbst ein Wort? */
    boolean word(long range, int len) { int lo = (int) (range >>> 32); return lo < (int) range && off[lo + 1] - off[lo] == len; }

    public boolean has(int[] w, int len) {
        long r = all();
        for (int i = 0; i < len && !empty(r); i++) r = next(r, i, w[i]);
        return word(r, len);
    }
}
