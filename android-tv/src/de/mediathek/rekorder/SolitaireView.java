package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.view.KeyEvent;

import de.mediathek.rekorder.game.Klondike;

import java.util.List;

/** Solitär (Klondike). Reihe oben: Talon, Ablage, vier Ziele; darunter sieben Spalten. */
final class SolitaireView extends GameView {
    private static final float W = 90, H = 124, STEP = 101, X = 20, TOP = 14, ROW = 150;
    private static final String[] RANK = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "B", "D", "K"}, SUIT = {"♠", "♥", "♣", "♦"};
    private Klondike k;
    /** Zeiger: Stapel und Karte; gewählt: from/fromIdx (-1 = nichts). */
    private int pile = Klondike.STOCK, idx, from = -1, fromIdx;

    SolitaireView(GameActivity a) { super(a, 0, false); }

    @Override void fresh() { k = Klondike.create(rnd); from = -1; pile = Klondike.STOCK; }
    @Override String state() { return k.save(); }
    @Override void restore(String s) { k = Klondike.load(s); from = -1; fix(); if (k.won()) note = "Gewonnen!"; }
    @Override boolean over() { return k.won(); }

    private int slot(int p) { return p == Klondike.STOCK ? 0 : p == Klondike.WASTE ? 1 : p >= Klondike.FOUND ? p - Klondike.FOUND + 3 : p; }
    private int topPile(int slot) { return slot == 0 ? Klondike.STOCK : slot <= 2 ? Klondike.WASTE : Klondike.FOUND + slot - 3; }
    private int lastIdx(int p) { return Math.max(0, k.piles.get(p).size() - 1); }
    private void fix() { idx = pile < 7 ? clamp(idx, Math.min(k.down[pile], lastIdx(pile)), lastIdx(pile)) : lastIdx(pile); }

    @Override void extras(List<String> t, List<Runnable> r) {
        t.add("Alle passenden Karten ablegen");
        r.add(() -> {
            String s = k.save();
            int n = k.collect();
            if (n > 0) { remember(s); done(); } else note = "Es passt gerade keine Karte.";
        });
    }

    private void done() {
        from = -1;
        fix();
        if (k.won()) { count("won"); record("best", k.moves, false); note = "Gewonnen in " + k.moves + " Zügen!"; }
        save();
    }

    @Override boolean back() {
        if (from < 0) return false;
        from = -1;
        note = "";
        invalidate();
        return true;
    }

    @Override boolean key(int c) {
        if (c == KeyEvent.KEYCODE_CHANNEL_UP || c == KeyEvent.KEYCODE_CHANNEL_DOWN) { draw(); return true; }
        if (arrow(c)) { go(dx(c), dy(c)); return true; }
        if (c != KeyEvent.KEYCODE_DPAD_CENTER) return false;
        note = "";
        if (pile == Klondike.STOCK) { draw(); return true; }
        if (from < 0) {
            if (k.piles.get(pile).isEmpty()) return true;
            from = pile;
            fromIdx = idx;
            note = "Ziel wählen – oder noch einmal OK: passt von selbst.";
            return true;
        }
        int to = pile == from ? k.target(from, fromIdx) : pile;
        if (to < 0 || !k.can(from, fromIdx, to)) {
            note = pile == from ? "Diese Karte passt nirgends." : "Das passt nicht.";
            from = -1;
            fix();
            return true;
        }
        remember();
        k.move(from, fromIdx, to);
        idx = 99;
        done();
        return true;
    }

    private void draw() {
        remember();
        k.draw();
        from = -1;
        note = "";
        fix();
        save();
    }

    private void go(int dx, int dy) {
        int s = slot(pile);
        boolean low = pile < 7;
        if (dy != 0) {
            if (low) {
                int n = idx + dy;
                if (from < 0 && n >= k.down[pile] && n <= lastIdx(pile)) idx = n;
                else if (dy < 0) { pile = topPile(s); fix(); }
            } else if (dy > 0) { pile = s; idx = 99; fix(); }
            return;
        }
        s = clamp(s + dx, 0, 6);
        if (low) { pile = s; if (from >= 0) idx = 99; }
        else pile = topPile(s == 2 ? s + dx : s);
        fix();
    }

    private void card(Canvas c, float x, float y, int card, boolean open) {
        box(c, x, y, W, H, 7, open ? 0xFFFDFCF8 : 0xFF2B5EA8);
        frame(c, x + .5f, y + .5f, W - 1, H - 1, 7, 1, 0xFF444A50);
        if (!open) { frame(c, x + 6, y + 6, W - 12, H - 12, 4, 2, 0xFF9DC0EE); return; }
        int col = Klondike.red(card) ? 0xFFC81E1E : 0xFF16191C;
        String suit = SUIT[card / 13] + "\uFE0E"; // als Text, nicht als Emoji
        left(c, RANK[card % 13], x + 6, y + 14, 21, col, true);
        mid(c, suit, x + W - 15, y + 14, 20, col, false);
        mid(c, suit, x + W / 2, y + H / 2 + 14, 50, col, false);
    }

    private void empty(Canvas c, float x, float y, String t) {
        frame(c, x + 1, y + 1, W - 2, H - 2, 7, 2, 0x55FFFFFF);
        mid(c, t, x + W / 2, y + H / 2, 36, 0x55FFFFFF, false);
    }

    @Override void paint(Canvas c) {
        box(c, 8, 4, 730, 532, 10, 0xFF17583A);
        float cx = 0, cy = 0, ch = H;
        for (int q = Klondike.WASTE; q <= Klondike.STOCK; q++) {
            List<Integer> l = k.piles.get(q);
            float x = X + slot(q) * STEP;
            if (l.isEmpty()) empty(c, x, TOP, q >= Klondike.FOUND && q < Klondike.STOCK ? "A" : q == Klondike.STOCK && !k.piles.get(Klondike.WASTE).isEmpty() ? "↻" : "");
            else card(c, x, TOP, l.get(l.size() - 1), q != Klondike.STOCK);
            if (q == from) frame(c, x - 1, TOP - 1, W + 2, H + 2, 8, 5, GOOD);
            if (q == pile) { cx = x; cy = TOP; }
        }
        for (int q = 0; q < 7; q++) {
            List<Integer> l = k.piles.get(q);
            float x = X + q * STEP, y = ROW;
            int up = l.size() - k.down[q];
            float step = up > 1 ? Math.min(29, (530 - ROW - H - k.down[q] * 11) / (up - 1)) : 0;
            if (l.isEmpty()) empty(c, x, y, "K");
            float sy = 0;
            for (int i = 0; i < l.size(); i++) {
                card(c, x, y, l.get(i), i >= k.down[q]);
                if (q == from && i == fromIdx) sy = y;
                if (q == pile && i == idx) { cy = y; ch = i == l.size() - 1 ? H : H + (l.size() - 1 - i) * step; }
                y += i < k.down[q] ? 11 : step;
            }
            if (q == from) frame(c, x - 1, sy - 1, W + 2, H + 2 + (l.size() - 1 - fromIdx) * step, 8, 5, GOOD);
            if (q == pile) { cx = x; if (l.isEmpty()) cy = ROW; }
        }
        frame(c, cx - 1, cy - 1, W + 2, ch + 2, 8, 5, Ui.ACCENT);
        side(c, 756, "Züge: " + k.moves + "\nTalon: " + k.piles.get(Klondike.STOCK).size() + " Karten\n\nGewonnen: " + tally("won")
                + (tally("best") > 0 ? "\nBestes: " + tally("best") + " Züge" : ""), "OK: Karte nehmen\n2× OK: legt selbst ab\nKanal ▲▼: Karte ziehen");
    }

    @Override String rules() {
        return "Ziel: alle Karten nach Farben geordnet vom As bis zum König oben rechts ablegen.\n\nIn den Spalten wird abwärts und abwechselnd rot/schwarz angelegt; "
                + "ganze Reihen lassen sich zusammen verschieben. In eine leere Spalte darf nur ein König. OK auf den Talon (oben links) oder Kanal ▲▼ zieht eine Karte.\n\n"
                + "OK nimmt eine Karte, OK auf das Ziel legt sie ab. Zweimal OK auf dieselbe Karte legt sie von selbst passend ab. Menü: „Zug zurücknehmen“.";
    }
}
