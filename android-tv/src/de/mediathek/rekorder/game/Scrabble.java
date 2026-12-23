package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Scrabble gegen den Computer, deutsche Buchstaben. Buchstabe 0..28, Joker 29; gelegter Joker = Buchstabe + 32. */
public final class Scrabble {
    public static final int JOKER = 29;
    private static final int[] COUNT = {5, 2, 2, 4, 15, 2, 3, 4, 6, 1, 2, 3, 4, 9, 3, 1, 1, 6, 7, 6, 6, 1, 1, 1, 1, 1, 1, 1, 1, 2};
    public static final int[] POINTS = {1, 3, 4, 1, 1, 4, 2, 2, 1, 6, 4, 2, 3, 1, 2, 4, 10, 1, 1, 1, 1, 6, 3, 8, 10, 3, 6, 8, 6, 0};
    /** T = dreifacher, D = doppelter Wortwert, t/d = Buchstabenwert. */
    private static final String[] BONUS = {"T..d...T...d..T", ".D...t...t...D.", "..D...d.d...D..", "d..D...d...D..d", "....D.....D....",
            ".t...t...t...t.", "..d...d.d...d..", "T..d...D...d..T"};

    public final byte[] board = new byte[225]; // -1 = leer
    public final List<Integer> bag = new ArrayList<>();
    public final List<List<Integer>> racks = new ArrayList<>();
    public final int[] score = new int[2];
    public int turn, passes;
    public boolean over;

    /** Ein Zug: Feld, Buchstabe (+32 bei Joker). */
    public static final class Move {
        public final List<int[]> tiles = new ArrayList<>();
        public int points;
        public String word = "", error = "";
    }

    private Scrabble() {
        java.util.Arrays.fill(board, (byte) -1);
        racks.add(new ArrayList<>());
        racks.add(new ArrayList<>());
    }

    public static Scrabble create(Random r) {
        Scrabble s = new Scrabble();
        for (int l = 0; l < 30; l++) for (int i = 0; i < COUNT[l]; i++) s.bag.add(l);
        Collections.shuffle(s.bag, r);
        s.refill(0);
        s.refill(1);
        return s;
    }

    private void refill(int who) { while (racks.get(who).size() < 7 && !bag.isEmpty()) racks.get(who).add(bag.remove(bag.size() - 1)); }

    public static char bonus(int cell) { int r = cell / 15; return BONUS[r < 8 ? r : 14 - r].charAt(cell % 15); }

    private static int value(int tile) { return tile >= 32 ? 0 : POINTS[tile]; }

    public static String text(int tile) { return tile == JOKER ? "" : String.valueOf(Words.AB.charAt(tile & 31)); }

    /** Wort durch cell in Richtung step; neue Steine in n. Rückgabe {Punkte, Länge} und Buchstaben in out. */
    private int[] line(int cell, int step, byte[] n, int[] out) {
        int c = cell;
        while (prev(c, step) >= 0 && n[prev(c, step)] >= 0) c = prev(c, step);
        int sum = 0, mul = 1, len = 0;
        while (c >= 0 && n[c] >= 0) {
            int v = value(n[c]);
            if (board[c] < 0) {
                char b = bonus(c);
                if (b == 't') v *= 3; else if (b == 'd') v *= 2; else if (b == 'T') mul *= 3; else if (b == 'D') mul *= 2;
            }
            sum += v;
            out[len++] = n[c] & 31;
            c = nextCell(c, step);
        }
        return new int[]{sum * mul, len};
    }

    private static int prev(int c, int step) { return step == 1 ? c % 15 == 0 ? -1 : c - 1 : c - 15; }
    private static int nextCell(int c, int step) { return step == 1 ? c % 15 == 14 ? -1 : c + 1 : c + 15 < 225 ? c + 15 : -1; }

    private boolean empty() { return board[112] < 0; }

    /** Prüft und bewertet gelegte Steine; error leer = gültig. */
    public Move check(List<int[]> tiles, Words w) {
        Move m = new Move();
        m.tiles.addAll(tiles);
        if (tiles.isEmpty()) { m.error = "Noch kein Stein gelegt."; return m; }
        byte[] n = board.clone();
        int min = 999, max = -1;
        for (int[] t : tiles) { n[t[0]] = (byte) t[1]; min = Math.min(min, t[0]); max = Math.max(max, t[0]); }
        boolean row = min / 15 == max / 15, col = min % 15 == max % 15;
        if (!row && !col) { m.error = "Alle Steine müssen in einer Reihe liegen."; return m; }
        int[] buf = new int[16];
        int step = row ? 1 : 15;
        if (tiles.size() == 1 && line(min, 1, n, buf)[1] < 2) step = 15;
        for (int c = min; c <= max; c += step) if (n[c] < 0) { m.error = "Zwischen den Steinen ist eine Lücke."; return m; }
        boolean touch = false;
        for (int[] t : tiles) {
            if (empty() && t[0] == 112) touch = true;
            for (int s : new int[]{1, 15}) for (int x : new int[]{prev(t[0], s), nextCell(t[0], s)}) if (x >= 0 && board[x] >= 0) touch = true;
        }
        if (!touch) { m.error = empty() ? "Das erste Wort muss über das mittlere Feld gehen." : "Das Wort muss an ein anderes anschließen."; return m; }
        int[] r = line(min, step, n, buf);
        if (r[1] < 2) { m.error = "Ein Wort braucht mindestens zwei Buchstaben."; return m; }
        m.word = word(buf, r[1]);
        if (w != null && !w.has(buf, r[1])) { m.error = "„" + m.word + "“ steht nicht im Wörterbuch."; return m; }
        m.points = r[0] + (tiles.size() == 7 ? 50 : 0);
        for (int[] t : tiles) {
            int[] x = line(t[0], 16 - step, n, buf);
            if (x[1] < 2) continue;
            if (w != null && !w.has(buf, x[1])) { m.error = "„" + word(buf, x[1]) + "“ steht nicht im Wörterbuch."; return m; }
            m.points += x[0];
        }
        return m;
    }

    private static String word(int[] l, int n) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < n; i++) s.append(Words.AB.charAt(l[i]));
        return s.toString();
    }

    public void play(Move m) {
        for (int[] t : m.tiles) {
            board[t[0]] = (byte) t[1];
            racks.get(turn).remove((Integer) (t[1] >= 32 ? JOKER : t[1]));
        }
        score[turn] += m.points;
        passes = 0;
        refill(turn);
        if (racks.get(turn).isEmpty()) finish(); else turn = 1 - turn;
    }

    public void pass() {
        if (++passes >= 4) finish(); else turn = 1 - turn;
    }

    /** Alle angegebenen Steine (Positionen auf der Bank, als Bits) tauschen. */
    public boolean swap(int mask, Random r) {
        List<Integer> rack = racks.get(turn), back = new ArrayList<>();
        if (bag.size() < 7 || mask == 0) return false;
        for (int i = rack.size() - 1; i >= 0; i--) if ((mask & 1 << i) != 0) back.add(rack.remove(i));
        refill(turn);
        bag.addAll(back);
        Collections.shuffle(bag, r);
        pass();
        return true;
    }

    /** Spielende: Reststeine abziehen, wer fertig ist, bekommt die des anderen. */
    private void finish() {
        over = true;
        for (int p = 0; p < 2; p++) {
            int s = 0;
            for (int t : racks.get(p)) s += POINTS[t];
            score[p] -= s;
            if (racks.get(1 - p).isEmpty()) score[1 - p] += s;
        }
    }

    // ------------------------------------------------------------------ Computer

    /** Bester Zug mit höchstens cap Punkten (leichtere Stufen); null = keiner. */
    public Move best(Words w, int cap) { return new Finder(w, cap).run(); }

    private final class Finder {
        final Words w;
        final int cap;
        final int[] rack = new int[30], cross = new int[225], word = new int[16], at = new int[16], buf = new int[16];
        int step, left;
        Move best;

        Finder(Words w, int cap) {
            this.w = w;
            this.cap = cap;
            for (int t : racks.get(turn)) rack[t]++;
            left = racks.get(turn).size();
        }

        Move run() {
            for (int s : new int[]{1, 15}) {
                step = s;
                crosses();
                for (int l = 0; l < 15; l++) row(s == 1 ? l * 15 : l);
            }
            return best;
        }

        /** Erlaubte Buchstaben je leerem Feld wegen der quer liegenden Nachbarn. */
        void crosses() {
            int q = 16 - step;
            for (int c = 0; c < 225; c++) {
                cross[c] = -1;
                int a = prev(c, q), b = nextCell(c, q);
                if (board[c] >= 0 || (a < 0 || board[a] < 0) && (b < 0 || board[b] < 0)) continue;
                int n = 0, start = c;
                while (prev(start, q) >= 0 && board[prev(start, q)] >= 0) start = prev(start, q);
                int hole = -1;
                for (int x = start; x >= 0 && (x == c || board[x] >= 0); x = nextCell(x, q)) { if (x == c) hole = n; buf[n++] = x == c ? 0 : board[x] & 31; }
                cross[c] = 0;
                for (int l = 0; l < 29; l++) { buf[hole] = l; if (w.has(buf, n)) cross[c] |= 1 << l; }
            }
        }

        boolean anchor(int c) {
            if (board[c] >= 0) return false;
            if (empty()) return c == 112;
            for (int s : new int[]{1, 15}) { int a = prev(c, s), b = nextCell(c, s); if (a >= 0 && board[a] >= 0 || b >= 0 && board[b] >= 0) return true; }
            return false;
        }

        void row(int first) {
            int free = 0;
            for (int i = 0; i < 15; i++) {
                int c = first + i * step;
                if (board[c] >= 0) { free = 0; continue; }
                if (!anchor(c)) { free++; continue; }
                if (i > 0 && board[c - step] >= 0) {
                    int s = i - 1;
                    while (s > 0 && board[first + (s - 1) * step] >= 0) s--;
                    long r = w.all();
                    int n = 0;
                    for (int k = s; k < i; k++) { word[n] = board[first + k * step]; at[n] = -1; r = w.next(r, n, word[n] & 31); n++; }
                    if (!Words.empty(r)) right(r, n, first, i, i);
                } else part(w.all(), 0, free, first, i);
                free = 0;
            }
        }

        /** Buchstaben links vom Anker ausprobieren. */
        void part(long r, int n, int limit, int first, int anchor) {
            for (int k = 0; k < n; k++) at[k] = first + (anchor - n + k) * step;
            right(r, n, first, anchor, anchor);
            if (limit == 0 || left <= 1) return;
            for (int l = 0; l < 29; l++) {
                boolean j = rack[l] == 0;
                if (j && rack[JOKER] == 0) continue;
                long x = w.next(r, n, l);
                if (Words.empty(x)) continue;
                take(l, j);
                word[n] = j ? l + 32 : l;
                part(x, n + 1, limit - 1, first, anchor);
                give(l, j);
            }
        }

        void right(long r, int n, int first, int i, int anchor) {
            int c = first + i * step;
            if (i == 15 || board[c] < 0) {
                if (i > anchor && n > 1 && w.word(r, n)) record(n);
                if (i == 15 || left == 0) return;
                for (int l = 0; l < 29; l++) {
                    boolean j = rack[l] == 0;
                    if (j && rack[JOKER] == 0 || (cross[c] & 1 << l) == 0) continue;
                    long x = w.next(r, n, l);
                    if (Words.empty(x)) continue;
                    take(l, j);
                    word[n] = j ? l + 32 : l;
                    at[n] = c;
                    right(x, n + 1, first, i + 1, anchor);
                    give(l, j);
                }
            } else {
                long x = w.next(r, n, board[c] & 31);
                if (Words.empty(x)) return;
                word[n] = board[c];
                at[n] = -1;
                right(x, n + 1, first, i + 1, anchor);
            }
        }

        void take(int l, boolean j) { rack[j ? JOKER : l]--; left--; }
        void give(int l, boolean j) { rack[j ? JOKER : l]++; left++; }

        void record(int n) {
            List<int[]> t = new ArrayList<>();
            for (int k = 0; k < n; k++) if (at[k] >= 0) t.add(new int[]{at[k], word[k]});
            Move m = check(t, null); // gültig ist er schon, hier nur die Punkte
            if (m.error.isEmpty() && m.points <= cap && (best == null || m.points > best.points)) best = m;
        }
    }

    // ------------------------------------------------------------------ Spielstand

    public String save() {
        StringBuilder s = new StringBuilder();
        s.append(turn).append(',').append(passes).append(',').append(over ? 1 : 0).append(',').append(score[0]).append(',').append(score[1]).append(';');
        for (byte b : board) s.append((char) ('0' + b + 1));
        for (List<Integer> l : java.util.Arrays.asList(racks.get(0), racks.get(1), bag)) { s.append(' '); for (int t : l) s.append((char) ('0' + t)); }
        return s.toString();
    }

    public static Scrabble load(String t) {
        Scrabble s = new Scrabble();
        int p = t.indexOf(';');
        String[] h = t.substring(0, p).split(",");
        s.turn = Integer.parseInt(h[0]);
        s.passes = Integer.parseInt(h[1]);
        s.over = h[2].equals("1");
        s.score[0] = Integer.parseInt(h[3]);
        s.score[1] = Integer.parseInt(h[4]);
        for (int i = 0; i < 225; i++) s.board[i] = (byte) (t.charAt(p + 1 + i) - '0' - 1);
        String[] r = t.substring(p + 227).split(" ", -1);
        for (int k = 0; k < 3; k++) for (char c : r[k].toCharArray()) (k < 2 ? s.racks.get(k) : s.bag).add(c - '0');
        return s;
    }
}
