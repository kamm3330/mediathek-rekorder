package de.mediathek.rekorder.game;

import java.util.Random;

/** 2048. Werte als Zweierpotenz (1 = 2, 2 = 4 …). */
public final class Slide {
    public final int[] b = new int[16];
    public int score, fresh = -1;

    public static Slide create(Random r) {
        Slide s = new Slide();
        s.spawn(r);
        s.spawn(r);
        return s;
    }

    private void spawn(Random r) {
        int n = 0;
        for (int x : b) if (x == 0) n++;
        if (n == 0) return;
        int k = r.nextInt(n);
        for (int i = 0; i < 16; i++) if (b[i] == 0 && k-- == 0) { b[fresh = i] = r.nextInt(10) == 0 ? 2 : 1; return; }
    }

    /** dir 0 links, 1 rechts, 2 hoch, 3 runter. false = nichts bewegt. */
    public boolean move(int dir, Random r) {
        boolean moved = false;
        for (int l = 0; l < 4; l++) {
            int[] line = new int[4];
            int n = 0;
            boolean joined = false;
            for (int k = 0; k < 4; k++) {
                int x = b[cell(dir, l, k)];
                if (x == 0) continue;
                if (n > 0 && !joined && line[n - 1] == x) { line[n - 1]++; score += 1 << x + 1; joined = true; }
                else { line[n++] = x; joined = false; }
            }
            for (int k = 0; k < 4; k++) {
                int c = cell(dir, l, k);
                moved |= b[c] != line[k];
                b[c] = line[k];
            }
        }
        if (moved) spawn(r);
        return moved;
    }

    private static int cell(int dir, int line, int k) {
        return dir == 0 ? line * 4 + k : dir == 1 ? line * 4 + 3 - k : dir == 2 ? k * 4 + line : (3 - k) * 4 + line;
    }

    public boolean stuck() {
        for (int i = 0; i < 16; i++) {
            if (b[i] == 0 || i % 4 < 3 && b[i] == b[i + 1] || i < 12 && b[i] == b[i + 4]) return false;
        }
        return true;
    }

    public int top() {
        int m = 0;
        for (int x : b) m = Math.max(m, x);
        return m;
    }

    public String save() {
        StringBuilder s = new StringBuilder().append(score);
        for (int x : b) s.append(',').append(x);
        return s.toString();
    }

    public static Slide load(String t) {
        Slide s = new Slide();
        String[] p = t.split(",");
        s.score = Integer.parseInt(p[0]);
        for (int i = 0; i < 16; i++) s.b[i] = Integer.parseInt(p[i + 1]);
        return s;
    }
}
