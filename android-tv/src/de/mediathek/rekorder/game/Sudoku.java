package de.mediathek.rekorder.game;

import java.util.Random;

/** Sudoku mit genau einer Lösung. */
public final class Sudoku {
    public final int[] given = new int[81], val = new int[81], note = new int[81], solution = new int[81];

    private Sudoku() {}

    public static Sudoku create(int level, Random r) {
        Sudoku s = new Sudoku();
        fill(s.solution, r);
        System.arraycopy(s.solution, 0, s.given, 0, 81);
        int left = 81, want = level == 0 ? 42 : level == 1 ? 33 : 26;
        Integer[] order = new Integer[81];
        for (int i = 0; i < 81; i++) order[i] = i;
        java.util.Collections.shuffle(java.util.Arrays.asList(order), r);
        for (int i : order) {
            if (left <= want) break;
            int was = s.given[i];
            s.given[i] = 0;
            if (count(s.given.clone(), 2) == 1) left--;
            else s.given[i] = was;
        }
        System.arraycopy(s.given, 0, s.val, 0, 81);
        return s;
    }

    private static int free(int[] g, int i) {
        int used = 0, r = i / 9, c = i % 9;
        for (int k = 0; k < 9; k++) used |= 1 << g[r * 9 + k] | 1 << g[k * 9 + c] | 1 << g[(r / 3 * 3 + k / 3) * 9 + c / 3 * 3 + k % 3];
        return ~used & 0x3FE;
    }

    /** Feld mit den wenigsten Möglichkeiten, -1 = voll. */
    private static int tightest(int[] g) {
        int best = -1, n = 10;
        for (int i = 0; i < 81; i++) {
            if (g[i] != 0) continue;
            int k = Integer.bitCount(free(g, i));
            if (k < n) { n = k; best = i; }
            if (k <= 1) break;
        }
        return best;
    }

    /** Zahl der Lösungen, höchstens max. */
    public static int count(int[] g, int max) {
        int i = tightest(g);
        if (i < 0) return 1;
        int f = free(g, i), n = 0;
        for (int d = 1; d <= 9 && n < max; d++) if ((f & 1 << d) != 0) { g[i] = d; n += count(g, max - n); }
        g[i] = 0;
        return n;
    }

    private static boolean fill(int[] g, Random r) {
        int i = tightest(g);
        if (i < 0) return true;
        int f = free(g, i), s = r.nextInt(9);
        for (int k = 0; k < 9; k++) {
            int d = (k + s) % 9 + 1;
            if ((f & 1 << d) == 0) continue;
            g[i] = d;
            if (fill(g, r)) return true;
        }
        g[i] = 0;
        return false;
    }

    /** Steht die Zahl in Zeile, Spalte oder Block doppelt? */
    public boolean clash(int i) {
        if (val[i] == 0) return false;
        for (int j = 0; j < 81; j++) if (j != i && val[j] == val[i] && peers(i, j)) return true;
        return false;
    }

    public static boolean peers(int i, int j) {
        return i / 9 == j / 9 || i % 9 == j % 9 || i / 27 == j / 27 && i % 9 / 3 == j % 9 / 3;
    }

    /** Zahl setzen (0 = löschen); Notizen im Umkreis werden angepasst. */
    public void set(int i, int d) {
        if (given[i] != 0) return;
        val[i] = d;
        if (d == 0) return;
        note[i] = 0;
        for (int j = 0; j < 81; j++) if (peers(i, j)) note[j] &= ~(1 << d);
    }

    public int left() {
        int n = 0;
        for (int i = 0; i < 81; i++) if (val[i] != solution[i]) n++;
        return n;
    }

    public String save() {
        StringBuilder s = new StringBuilder();
        for (int[] a : new int[][]{given, val, solution, note}) for (int x : a) s.append((char) (a == note ? 0x100 + x : '0' + x));
        return s.toString();
    }

    public static Sudoku load(String t) {
        Sudoku s = new Sudoku();
        int k = 0;
        for (int[] a : new int[][]{s.given, s.val, s.solution, s.note}) for (int i = 0; i < 81; i++) a[i] = t.charAt(k++) - (a == s.note ? 0x100 : '0');
        return s;
    }
}
