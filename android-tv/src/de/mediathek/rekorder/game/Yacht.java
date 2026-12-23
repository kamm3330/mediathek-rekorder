package de.mediathek.rekorder.game;

import java.util.Arrays;
import java.util.Random;

/** Yacht (Würfelspiel) gegen den Computer: 13 Runden, je bis zu drei Würfe. */
public final class Yacht {
    public static final String[] NAMES = {"Einser", "Zweier", "Dreier", "Vierer", "Fünfer", "Sechser", "Dreierpasch", "Viererpasch", "Full House",
            "Kleine Straße", "Große Straße", "Yacht", "Chance"};
    /** Etwa erreichbare Punkte je Feld: Maßstab, ob sich ein Wurf dafür lohnt. */
    private static final double[] PAR = {2.1, 5.3, 8.6, 12.2, 15.7, 19.2, 21.7, 13.1, 22.6, 29.5, 32.7, 16.9, 22};

    public final int[] dice = new int[5];
    /** [Spieler][Feld], -1 = frei. */
    public final int[][] sheet = new int[2][13];
    public int turn = 0, rolls = 0;

    public Yacht() { for (int[] s : sheet) Arrays.fill(s, -1); }

    /** keep: Bit i = Würfel i behalten. */
    public void roll(int keep, Random r) {
        for (int i = 0; i < 5; i++) if (rolls == 0 || (keep & 1 << i) == 0) dice[i] = r.nextInt(6) + 1;
        rolls++;
    }

    public static int points(int cat, int[] d) {
        int[] n = new int[7];
        int sum = 0, max = 0, run = 0, best = 0;
        for (int x : d) { n[x]++; sum += x; }
        boolean two = false, three = false;
        for (int i = 1; i <= 6; i++) {
            max = Math.max(max, n[i]);
            two |= n[i] == 2;
            three |= n[i] == 3;
            run = n[i] > 0 ? run + 1 : 0;
            best = Math.max(best, run);
        }
        switch (cat) {
            case 6: return max >= 3 ? sum : 0;
            case 7: return max >= 4 ? sum : 0;
            case 8: return two && three || max == 5 ? 25 : 0;
            case 9: return best >= 4 ? 30 : 0;
            case 10: return best >= 5 ? 40 : 0;
            case 11: return max == 5 ? 50 : 0;
            case 12: return sum;
            default: return n[cat + 1] * (cat + 1);
        }
    }

    /** Wurf eintragen, der Nächste ist dran. */
    public void put(int cat) {
        sheet[turn][cat] = points(cat, dice);
        turn = 1 - turn;
        rolls = 0;
    }

    public int upper(int who) { return sum(who, 0, 6); }
    public int bonus(int who) { return upper(who) >= 63 ? 35 : 0; }
    public int total(int who) { return sum(who, 0, 13) + bonus(who); }

    private int sum(int who, int a, int b) {
        int s = 0;
        for (int i = a; i < b; i++) s += Math.max(0, sheet[who][i]);
        return s;
    }

    public boolean over() {
        for (int[] s : sheet) for (int x : s) if (x < 0) return false;
        return true;
    }

    private double worth(int[] d, int cat) {
        int p = points(cat, d);
        return p - PAR[cat] + (cat < 6 ? (p - 3 * (cat + 1)) * 0.4 : 0); // oberer Teil: Bonus im Blick
    }

    private double value(int[] d) {
        double v = -1e9;
        for (int c = 0; c < 13; c++) if (sheet[turn][c] < 0) v = Math.max(v, worth(d, c));
        return v;
    }

    private double expect(int[] d, int keep, int i) {
        if (i == 5) return value(d);
        if ((keep & 1 << i) != 0) return expect(d, keep, i + 1);
        double s = 0;
        int was = d[i];
        for (int x = 1; x <= 6; x++) { d[i] = x; s += expect(d, keep, i + 1); }
        d[i] = was;
        return s / 6;
    }

    /** Computer: welche Würfel behalten (31 = alle). */
    public int hold() {
        int best = 31;
        double v = value(dice);
        for (int k = 0; k < 31; k++) {
            double e = expect(dice.clone(), k, 0);
            if (e > v + 1e-9) { v = e; best = k; }
        }
        return best;
    }

    /** Computer: bestes freies Feld. */
    public int choose() {
        int best = -1;
        double v = -1e9;
        for (int c = 0; c < 13; c++) if (sheet[turn][c] < 0 && worth(dice, c) > v) { v = worth(dice, c); best = c; }
        return best;
    }

    public String save() {
        StringBuilder s = new StringBuilder().append(turn).append(',').append(rolls);
        for (int x : dice) s.append(',').append(x);
        for (int[] a : sheet) for (int x : a) s.append(',').append(x);
        return s.toString();
    }

    public static Yacht load(String t) {
        Yacht y = new Yacht();
        String[] p = t.split(",");
        int k = 0;
        y.turn = Integer.parseInt(p[k++]);
        y.rolls = Integer.parseInt(p[k++]);
        for (int i = 0; i < 5; i++) y.dice[i] = Integer.parseInt(p[k++]);
        for (int[] a : y.sheet) for (int i = 0; i < 13; i++) a[i] = Integer.parseInt(p[k++]);
        return y;
    }
}
