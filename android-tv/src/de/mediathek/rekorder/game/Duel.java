package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Brettspiel für zwei: Spieler 1 = Mensch, 2 = Computer. Zustände sind unveränderlich; play() liefert den nächsten. */
public abstract class Duel {
    public int turn = 1;
    private List<int[]> cache;

    /** Alle erlaubten Züge (leer = Spieler am Zug hat verloren bzw. Spielende). */
    public final List<int[]> moves() {
        if (cache == null) cache = gen();
        return cache;
    }

    protected abstract List<int[]> gen();
    public abstract Duel play(int[] move);
    /** 0 = läuft, 1/2 = Sieger, 3 = unentschieden. */
    public abstract int winner();
    /** Bewertung aus Sicht von Spieler 1. */
    protected abstract int eval();
    /** Mitten in einem Schlagabtausch (weiterrechnen)? */
    protected boolean noisy() { return false; }
    /** Felder, die man für diesen Zug nacheinander anklickt. */
    public int[] clicks(int[] move) { return move; }
    /** Stein auf einem Feld: 0 leer, 1/2 Spieler, 3/4 Dame von 1/2. */
    public abstract int at(int cell);
    public abstract String save();

    private static final class Stop extends RuntimeException {
        Stop() { super(null, null, false, false); }
    }

    private static int search(Duel d, int depth, int alpha, int beta, long end) {
        if (System.nanoTime() > end) throw new Stop();
        int w = d.winner();
        if (w != 0) return w == 3 ? 0 : w == d.turn ? 100000 + depth : -100000 - depth;
        if (depth <= 0 && (depth < -10 || !d.noisy())) return d.turn == 1 ? d.eval() : -d.eval();
        for (int[] m : d.moves()) {
            Duel n = d.play(m);
            int v = n.turn == d.turn ? search(n, depth - 1, alpha, beta, end) : -search(n, depth - 1, -beta, -alpha, end);
            if (v > alpha) alpha = v;
            if (alpha >= beta) break;
        }
        return alpha;
    }

    /** Computerzug. level 0 leicht, 1 mittel, 2 schwer (mit Zeitgrenze). */
    public static int[] best(Duel d, int level, Random rnd) {
        List<int[]> ms = new ArrayList<>(d.moves());
        java.util.Collections.shuffle(ms, rnd);
        if (ms.size() == 1 || level == 0 && rnd.nextInt(4) == 0) return ms.get(0);
        int max = level == 0 ? 1 : level == 1 ? 3 : 20;
        long end = System.nanoTime() + (level == 2 ? 1_500_000_000L : 4_000_000_000L);
        int[] best = ms.get(0);
        try {
            for (int depth = 1; depth <= max; depth++) {
                int alpha = -1_000_000;
                int[] top = null;
                for (int[] m : ms) {
                    Duel n = d.play(m);
                    int v = n.turn == d.turn ? search(n, depth - 1, alpha, 1_000_000, end) : -search(n, depth - 1, -1_000_000, -alpha, end);
                    if (v > alpha) { alpha = v; top = m; }
                }
                if (top == null) break;
                best = top;
                ms.remove(top);
                ms.add(0, top); // bester Zug zuerst: schneidet in der nächsten Tiefe mehr ab
                if (Math.abs(alpha) >= 100000) break;
            }
        } catch (Stop ignored) { }
        return best;
    }

    static String cells(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append((char) ('0' + x));
        return s.toString();
    }

    static byte[] cells(String s, int n) {
        if (s.length() != n) throw new IllegalArgumentException("Spielstand");
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) b[i] = (byte) (s.charAt(i) - '0');
        return b;
    }
}
