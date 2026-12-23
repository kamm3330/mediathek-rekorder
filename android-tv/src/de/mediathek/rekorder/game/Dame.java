package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Dame 8×8, deutsche Regeln: Steine ziehen und schlagen vorwärts, Damen beliebig weit in alle Richtungen (Landung direkt
 * hinter dem geschlagenen Stein), Schlagzwang, Mehrfachsprünge. Zug = Weg der Felder.
 */
public final class Dame extends Duel {
    private final byte[] b;
    private final int quiet;
    private boolean jumps;

    public Dame() {
        b = new byte[64];
        for (int i = 0; i < 64; i++) if ((i / 8 + i % 8) % 2 == 1) b[i] = (byte) (i < 24 ? 2 : i >= 40 ? 1 : 0);
        quiet = 0;
    }

    private Dame(byte[] b, int turn, int quiet) { this.b = b; this.turn = turn; this.quiet = quiet; }

    public static Dame load(String s) { return new Dame(cells(s.substring(1, 65), 64), s.charAt(0) - '0', Integer.parseInt(s.substring(65))); }
    @Override public String save() { return turn + cells(b) + quiet; }
    @Override public int at(int c) { return b[c]; }

    private static int owner(int x) { return x == 0 ? 0 : (x - 1) % 2 + 1; }
    private static boolean on(int r, int c) { return r >= 0 && r < 8 && c >= 0 && c < 8; }

    private void jump(byte[] x, int from, int piece, List<Integer> path, List<int[]> out) {
        boolean any = false, king = piece > 2;
        for (int d = 0; d < 4; d++) {
            int dr = d < 2 ? -1 : 1, dc = d % 2 * 2 - 1;
            if (!king && dr != (turn == 1 ? -1 : 1)) continue;
            int r = from / 8 + dr, c = from % 8 + dc;
            while (king && on(r, c) && x[r * 8 + c] == 0) { r += dr; c += dc; }
            if (!on(r, c) || owner(x[r * 8 + c]) != 3 - turn || !on(r + dr, c + dc) || x[(r + dr) * 8 + c + dc] != 0) continue;
            int hit = r * 8 + c, to = (r + dr) * 8 + c + dc;
            byte was = x[hit];
            x[hit] = 0;
            path.add(to);
            any = true;
            if (!king && (r + dr == 0 || r + dr == 7)) out.add(array(path)); // wird Dame: Zug zu Ende
            else jump(x, to, piece, path, out);
            path.remove(path.size() - 1);
            x[hit] = was;
        }
        if (!any && path.size() > 1) out.add(array(path));
    }

    private static int[] array(List<Integer> l) {
        int[] r = new int[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = l.get(i);
        return r;
    }

    @Override protected List<int[]> gen() {
        List<int[]> out = new ArrayList<>();
        byte[] x = b.clone();
        for (int i = 0; i < 64; i++) {
            if (owner(b[i]) != turn) continue;
            x[i] = 0;
            List<Integer> path = new ArrayList<>();
            path.add(i);
            jump(x, i, b[i], path, out);
            x[i] = b[i];
        }
        jumps = !out.isEmpty();
        if (jumps) return out;
        for (int i = 0; i < 64; i++) {
            if (owner(b[i]) != turn) continue;
            for (int d = 0; d < 4; d++) {
                int dr = d < 2 ? -1 : 1, dc = d % 2 * 2 - 1;
                if (b[i] <= 2 && dr != (turn == 1 ? -1 : 1)) continue;
                for (int r = i / 8 + dr, c = i % 8 + dc; on(r, c) && b[r * 8 + c] == 0; r += dr, c += dc) {
                    out.add(new int[]{i, r * 8 + c});
                    if (b[i] <= 2) break;
                }
            }
        }
        return out;
    }

    /** Muss geschlagen werden? */
    public boolean mustJump() { moves(); return jumps; }
    @Override protected boolean noisy() { return mustJump(); }

    @Override public Duel play(int[] m) {
        byte[] n = b.clone();
        byte p = n[m[0]];
        n[m[0]] = 0;
        boolean hit = false;
        for (int i = 1; i < m.length; i++) {
            int dr = Integer.signum(m[i] / 8 - m[i - 1] / 8), dc = Integer.signum(m[i] % 8 - m[i - 1] % 8);
            for (int c = m[i - 1] + dr * 8 + dc; c != m[i]; c += dr * 8 + dc) {
                hit |= n[c] != 0;
                n[c] = 0;
            }
        }
        int to = m[m.length - 1];
        n[to] = p <= 2 && to / 8 == (p == 1 ? 0 : 7) ? (byte) (p + 2) : p;
        return new Dame(n, 3 - turn, hit || p <= 2 ? 0 : quiet + 1);
    }

    @Override public int winner() { return moves().isEmpty() ? 3 - turn : quiet >= 40 ? 3 : 0; }

    @Override protected int eval() {
        int s = 0;
        for (int i = 0; i < 64; i++) {
            int r = i / 8, c = i % 8, mid = c > 1 && c < 6 ? 2 : 0;
            if (b[i] == 1) s += 100 + (7 - r) * 4 + mid + (r == 7 ? 8 : 0);
            else if (b[i] == 2) s -= 100 + r * 4 + mid + (r == 0 ? 8 : 0);
            else if (b[i] == 3) s += 290 + mid;
            else if (b[i] == 4) s -= 290 + mid;
        }
        return s;
    }
}
