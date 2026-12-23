package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.List;

/** Reversi 8×8. Zug = {Feld} oder {-1} (passen). */
public final class Reversi extends Duel {
    private static final int[] W = {100, -20, 12, 6, 6, 12, -20, 100, -20, -45, -3, -3, -3, -3, -45, -20, 12, -3, 4, 2, 2, 4, -3, 12, 6, -3, 2, 1, 1, 2, -3, 6};
    private final byte[] b;

    public Reversi() {
        b = new byte[64];
        b[27] = b[36] = 2;
        b[28] = b[35] = 1;
    }

    private Reversi(byte[] b, int turn) { this.b = b; this.turn = turn; }

    public static Reversi load(String s) { return new Reversi(cells(s.substring(1), 64), s.charAt(0) - '0'); }
    @Override public String save() { return turn + cells(b); }
    @Override public int at(int c) { return b[c]; }

    /** Umgedrehte Steine in Richtung dr/dc (0 = keine). */
    private static int run(byte[] b, int cell, int who, int dr, int dc) {
        int r = cell / 8 + dr, c = cell % 8 + dc, n = 0;
        while (r >= 0 && r < 8 && c >= 0 && c < 8 && b[r * 8 + c] == 3 - who) { r += dr; c += dc; n++; }
        return n > 0 && r >= 0 && r < 8 && c >= 0 && c < 8 && b[r * 8 + c] == who ? n : 0;
    }

    private static List<int[]> places(byte[] b, int who) {
        List<int[]> r = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            if (b[i] != 0) continue;
            for (int d = 0; d < 9; d++) if (d != 4 && run(b, i, who, d / 3 - 1, d % 3 - 1) > 0) { r.add(new int[]{i}); break; }
        }
        return r;
    }

    private static int w(int i) { return W[(i / 8 < 4 ? i / 8 : 7 - i / 8) * 8 + i % 8]; }

    @Override protected List<int[]> gen() {
        List<int[]> r = places(b, turn);
        if (r.isEmpty() && !places(b, 3 - turn).isEmpty()) r.add(new int[]{-1});
        r.sort((x, y) -> x[0] < 0 || y[0] < 0 ? 0 : w(y[0]) - w(x[0]));
        return r;
    }

    @Override public Duel play(int[] m) {
        byte[] n = b.clone();
        if (m[0] >= 0) {
            for (int d = 0; d < 9; d++) {
                if (d == 4) continue;
                int dr = d / 3 - 1, dc = d % 3 - 1;
                for (int k = run(b, m[0], turn, dr, dc); k > 0; k--) n[m[0] + k * (dr * 8 + dc)] = (byte) turn;
            }
            n[m[0]] = (byte) turn;
        }
        return new Reversi(n, 3 - turn);
    }

    public int count(int who) {
        int n = 0;
        for (byte x : b) if (x == who) n++;
        return n;
    }

    @Override public int winner() {
        if (!moves().isEmpty()) return 0;
        int x = count(1), y = count(2);
        return x == y ? 3 : x > y ? 1 : 2;
    }

    @Override protected int eval() {
        int s = 0, empty = 0;
        for (int i = 0; i < 64; i++) {
            if (b[i] == 0) empty++;
            else s += b[i] == 1 ? w(i) : -w(i);
        }
        int mob = moves().get(0)[0] < 0 ? 0 : moves().size();
        s += 4 * (turn == 1 ? mob - places(b, 2).size() : places(b, 1).size() - mob);
        return empty < 10 ? s + 8 * (count(1) - count(2)) : s;
    }
}
