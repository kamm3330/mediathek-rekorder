package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.List;

/** Mühle. Punkt = Ring * 8 + Lage (0 oben links, im Uhrzeigersinn). Zug = {von oder -1, nach, geschlagen oder -1}. */
public final class Muehle extends Duel {
    private static final int[][] NEXT = new int[24][], MILLS = new int[16][];
    static {
        int k = 0;
        for (int r = 0; r < 3; r++) for (int p = 0; p < 8; p += 2) MILLS[k++] = new int[]{r * 8 + p, r * 8 + p + 1, r * 8 + (p + 2) % 8};
        for (int p = 1; p < 8; p += 2) MILLS[k++] = new int[]{p, 8 + p, 16 + p};
        for (int i = 0; i < 24; i++) {
            List<Integer> l = new ArrayList<>();
            l.add(i / 8 * 8 + (i + 1) % 8);
            l.add(i / 8 * 8 + (i + 7) % 8);
            if (i % 2 == 1 && i >= 8) l.add(i - 8);
            if (i % 2 == 1 && i < 16) l.add(i + 8);
            NEXT[i] = new int[l.size()];
            for (int j = 0; j < l.size(); j++) NEXT[i][j] = l.get(j);
        }
    }

    private final byte[] b;
    /** Noch zu setzende Steine. */
    public final int hand1, hand2;
    private final int quiet;

    public Muehle() { this(new byte[24], 1, 9, 9, 0); }
    private Muehle(byte[] b, int turn, int h1, int h2, int quiet) { this.b = b; this.turn = turn; hand1 = h1; hand2 = h2; this.quiet = quiet; }

    public static Muehle load(String s) {
        return new Muehle(cells(s.substring(3, 27), 24), s.charAt(0) - '0', s.charAt(1) - '0', s.charAt(2) - '0', Integer.parseInt(s.substring(27)));
    }
    @Override public String save() { return "" + turn + hand1 + hand2 + cells(b) + quiet; }
    @Override public int at(int c) { return b[c]; }

    /** Lage auf einem 7×7-Gitter: Spalte*10 + Zeile. */
    public static int xy(int i) {
        int r = i / 8, o = 6 - r;
        int[] x = {r, 3, o, o, o, 3, r, r}, y = {r, r, r, 3, o, o, o, 3};
        return x[i % 8] * 10 + y[i % 8];
    }

    private static boolean mill(byte[] b, int i) {
        if (b[i] == 0) return false;
        for (int[] m : MILLS) if ((m[0] == i || m[1] == i || m[2] == i) && b[m[0]] == b[m[1]] && b[m[1]] == b[m[2]]) return true;
        return false;
    }

    public int count(int who) {
        int n = 0;
        for (byte x : b) if (x == who) n++;
        return n;
    }

    private int hand(int who) { return who == 1 ? hand1 : hand2; }

    private void add(byte[] x, int from, int to, List<int[]> hits, List<int[]> out) {
        x[to] = (byte) turn;
        if (from >= 0) x[from] = 0;
        if (mill(x, to)) {
            boolean free = false;
            for (int i = 0; i < 24; i++) if (x[i] == 3 - turn && !mill(x, i)) { free = true; hits.add(new int[]{from, to, i}); }
            if (!free) { // alle in Mühlen: dann darf jeder Stein weg
                boolean any = false;
                for (int i = 0; i < 24; i++) if (x[i] == 3 - turn) { any = true; hits.add(new int[]{from, to, i}); }
                if (!any) out.add(new int[]{from, to, -1});
            }
        } else out.add(new int[]{from, to, -1});
        x[to] = 0;
        if (from >= 0) x[from] = (byte) turn;
    }

    @Override protected List<int[]> gen() {
        List<int[]> hits = new ArrayList<>(), out = new ArrayList<>();
        byte[] x = b.clone();
        if (hand(turn) > 0) {
            for (int i = 0; i < 24; i++) if (b[i] == 0) add(x, -1, i, hits, out);
        } else {
            boolean fly = count(turn) == 3;
            for (int i = 0; i < 24; i++) {
                if (b[i] != turn) continue;
                if (fly) { for (int j = 0; j < 24; j++) if (b[j] == 0) add(x, i, j, hits, out); }
                else for (int j : NEXT[i]) if (b[j] == 0) add(x, i, j, hits, out);
            }
        }
        hits.addAll(out);
        return hits;
    }

    @Override public Duel play(int[] m) {
        byte[] n = b.clone();
        n[m[1]] = (byte) turn;
        if (m[0] >= 0) n[m[0]] = 0;
        if (m[2] >= 0) n[m[2]] = 0;
        boolean set = m[0] < 0;
        return new Muehle(n, 3 - turn, hand1 - (set && turn == 1 ? 1 : 0), hand2 - (set && turn == 2 ? 1 : 0), set || m[2] >= 0 ? 0 : quiet + 1);
    }

    @Override public int[] clicks(int[] m) {
        if (m[0] < 0) return m[2] < 0 ? new int[]{m[1]} : new int[]{m[1], m[2]};
        return m[2] < 0 ? new int[]{m[0], m[1]} : m;
    }

    @Override public int winner() {
        if (count(turn) + hand(turn) < 3) return 3 - turn;
        if (moves().isEmpty()) return 3 - turn;
        return quiet >= 60 ? 3 : 0;
    }

    @Override protected int eval() {
        int s = 120 * (count(1) + hand1 - count(2) - hand2);
        for (int[] m : MILLS) {
            int x = 0, y = 0;
            for (int i : m) { if (b[i] == 1) x++; else if (b[i] == 2) y++; }
            if (y == 0) s += x == 3 ? 18 : x == 2 ? 12 : x;
            if (x == 0) s -= y == 3 ? 18 : y == 2 ? 12 : y;
        }
        for (int i = 0; i < 24; i++) {
            if (b[i] == 0) continue;
            int f = 0;
            for (int j : NEXT[i]) if (b[j] == 0) f++;
            s += b[i] == 1 ? 3 * f : -3 * f;
        }
        return s;
    }
}
