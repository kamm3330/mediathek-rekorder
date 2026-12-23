package de.mediathek.rekorder.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Solitär (Klondike, eine Karte ziehen). Karte = Farbe * 13 + Wert (0 = As); Farben ♠ ♥ ♣ ♦. */
public final class Klondike {
    public static final int WASTE = 7, FOUND = 8, STOCK = 12;
    /** 0–6 Spalten, 7 Ablage, 8–11 Ziele, 12 Talon. */
    public final List<List<Integer>> piles = new ArrayList<>();
    /** Verdeckte Karten je Spalte. */
    public final int[] down = new int[7];
    public int moves;

    private Klondike() { for (int i = 0; i < 13; i++) piles.add(new ArrayList<>()); }

    public static Klondike create(Random r) {
        Klondike k = new Klondike();
        List<Integer> d = new ArrayList<>();
        for (int i = 0; i < 52; i++) d.add(i);
        Collections.shuffle(d, r);
        for (int c = 0; c < 7; c++) {
            for (int i = 0; i <= c; i++) k.piles.get(c).add(d.remove(d.size() - 1));
            k.down[c] = c;
        }
        k.piles.get(STOCK).addAll(d);
        return k;
    }

    public static boolean red(int card) { return card / 13 % 2 == 1; }

    public void draw() {
        List<Integer> s = piles.get(STOCK), w = piles.get(WASTE);
        if (s.isEmpty()) {
            if (w.isEmpty()) return;
            Collections.reverse(w);
            s.addAll(w);
            w.clear();
        } else w.add(s.remove(s.size() - 1));
        moves++;
    }

    public boolean can(int from, int idx, int to) {
        List<Integer> f = piles.get(from), t = piles.get(to);
        if (from == to || from == STOCK || to == STOCK || to == WASTE || idx < 0 || idx >= f.size()) return false;
        if (from < 7 ? idx < down[from] : idx != f.size() - 1) return false;
        int c = f.get(idx);
        if (to >= FOUND) return idx == f.size() - 1 && (t.isEmpty() ? c % 13 == 0 : t.get(t.size() - 1) == c - 1 && c % 13 > 0);
        if (t.isEmpty()) return c % 13 == 12;
        int o = t.get(t.size() - 1);
        return red(o) != red(c) && o % 13 == c % 13 + 1;
    }

    public boolean move(int from, int idx, int to) {
        if (!can(from, idx, to)) return false;
        List<Integer> f = piles.get(from), part = f.subList(idx, f.size());
        piles.get(to).addAll(part);
        part.clear();
        if (from < 7 && down[from] > 0 && down[from] == f.size()) down[from]--;
        moves++;
        return true;
    }

    /** Bestes Ziel für eine Karte oder -1. */
    public int target(int from, int idx) {
        for (int t = FOUND; t < STOCK; t++) if (from < FOUND && can(from, idx, t)) return t;
        int empty = -1;
        for (int t = 0; t < 7; t++) {
            if (!can(from, idx, t)) continue;
            if (!piles.get(t).isEmpty()) return t;
            if (from >= 7 || idx > 0) empty = t; // König nicht von leer nach leer schieben
        }
        return empty;
    }

    /** Alles Mögliche auf die Ziele legen; Zahl der Karten. */
    public int collect() {
        int n = 0;
        boolean again = true;
        while (again) {
            again = false;
            for (int p = 0; p <= WASTE; p++) for (int t = FOUND; t < STOCK; t++) if (move(p, piles.get(p).size() - 1, t)) { n++; again = true; }
        }
        return n;
    }

    public boolean won() {
        int n = 0;
        for (int t = FOUND; t < STOCK; t++) n += piles.get(t).size();
        return n == 52;
    }

    public String save() {
        StringBuilder s = new StringBuilder().append(moves);
        for (int i = 0; i < 13; i++) {
            s.append(';').append(i < 7 ? down[i] : 0);
            for (int c : piles.get(i)) s.append(',').append(c);
        }
        return s.toString();
    }

    public static Klondike load(String t) {
        Klondike k = new Klondike();
        String[] p = t.split(";");
        k.moves = Integer.parseInt(p[0]);
        int n = 0;
        for (int i = 0; i < 13; i++) {
            String[] c = p[i + 1].split(",");
            if (i < 7) k.down[i] = Integer.parseInt(c[0]);
            for (int j = 1; j < c.length; j++, n++) k.piles.get(i).add(Integer.parseInt(c[j]));
        }
        if (n != 52) throw new IllegalArgumentException("Spielstand");
        return k;
    }
}
