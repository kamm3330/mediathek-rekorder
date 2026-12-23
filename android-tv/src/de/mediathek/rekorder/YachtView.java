package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.view.KeyEvent;

import de.mediathek.rekorder.game.Yacht;

/** Yacht: links der Block, rechts die Würfel. */
final class YachtView extends GameView {
    private static final int[][] PIPS = {{4}, {2, 6}, {2, 4, 6}, {0, 2, 6, 8}, {0, 2, 4, 6, 8}, {0, 2, 3, 5, 6, 8}};
    private Yacht y;
    private int keep, row, die;
    /** 0 Würfel, 1 Knopf, 2 Block. */
    private int zone = 1;

    YachtView(GameActivity a) { super(a, 6, false); }

    @Override void fresh() { y = new Yacht(); keep = 0; zone = 1; }
    @Override String state() { return y.save(); }
    @Override void restore(String s) { y = Yacht.load(s); keep = 0; zone = 1; if (over()) result(); }
    @Override boolean over() { return y.over(); }

    @Override void begun() {
        if (over()) return;
        if (y.turn == 1) { note = "Der Computer würfelt …"; later(900, this::computer); }
        else if (y.rolls == 0) note = note.startsWith("Computer:") ? note : "Du bist dran: würfeln.";
    }

    private void result() {
        int a = y.total(0), b = y.total(1);
        note = (a > b ? "Du hast gewonnen!" : a < b ? "Der Computer hat gewonnen." : "Unentschieden!") + " " + a + " : " + b;
    }

    private void end() {
        result();
        int a = y.total(0), b = y.total(1);
        if (a != b) count(a > b ? "won" : "lost");
        record("best", a, true);
    }

    private void computer() {
        if (y.rolls == 0) { keep = 0; y.roll(0, rnd); }
        else {
            int h = y.rolls < 3 ? y.hold() : 31;
            if (h != 31 && keep != h) { keep = h; later(900, this::computer); return; } // erst zeigen, was bleibt
            if (h != 31) { y.roll(h, rnd); keep = 0; }
            else {
                int c = y.choose();
                note = "Computer: " + Yacht.NAMES[c] + ", " + Yacht.points(c, y.dice) + " Punkte. Du bist dran.";
                y.put(c);
                keep = 0;
                zone = 1;
                save();
                if (over()) end();
                return;
            }
        }
        save();
        later(1100, this::computer);
    }

    private void roll() {
        if (y.rolls == 3) { note = "Dreimal gewürfelt – wähle links ein Feld."; zone = 2; return; }
        if (y.rolls > 0 && keep == 31) { note = "Alle Würfel sind gehalten."; return; }
        y.roll(keep, rnd);
        note = y.rolls == 3 ? "Wähle links ein Feld." : "OK auf einen Würfel hält ihn fest.";
        if (y.rolls == 3) { zone = 2; row = y.choose(); keep = 0; }
        save();
    }

    @Override boolean key(int k) {
        if (y.turn == 1) return arrow(k);
        if (arrow(k)) {
            int dx = dx(k), dy = dy(k);
            if (zone == 2) { if (dx > 0) zone = y.rolls == 3 ? 1 : 0; else row = clamp(row + dy, 0, 12); }
            else if (dx < 0 && (zone == 1 || die == 0)) zone = 2;
            else if (zone == 0) { die = clamp(die + dx, 0, 4); if (dy > 0) zone = 1; }
            else if (dy < 0 && y.rolls > 0) zone = 0;
            return true;
        }
        if (k != KeyEvent.KEYCODE_DPAD_CENTER) return false;
        if (zone == 1) roll();
        else if (zone == 0) { if (y.rolls > 0 && y.rolls < 3) keep ^= 1 << die; }
        else if (y.rolls == 0) { note = "Erst würfeln."; zone = 1; }
        else if (y.sheet[0][row] >= 0) note = "Dieses Feld ist schon ausgefüllt.";
        else {
            y.put(row);
            keep = 0;
            zone = 1;
            note = "";
            save();
            if (over()) end(); else begun();
        }
        return true;
    }

    @Override void paint(Canvas c) {
        boolean mine = y.turn == 0 && !over();
        box(c, 20, 14, 450, 512, 8, Ui.PANEL);
        mid(c, "Du", 310, 30, 15, Ui.TEXT, true);
        mid(c, "Computer", 412, 30, 15, Ui.TEXT, true);
        float t = 44;
        for (int i = 0; i < 13; i++) {
            if (i == 6) t = sum(c, t, "Bonus (ab 63 Punkten: 35)", y.upper(0) + (y.bonus(0) > 0 ? " +35" : ""), y.upper(1) + (y.bonus(1) > 0 ? " +35" : ""));
            boolean on = mine && zone == 2 && row == i;
            if (on) box(c, 26, t + 1, 438, 28, 5, Ui.ACCENT);
            left(c, Yacht.NAMES[i], 36, t + 15, 16, on ? Ui.ON_ACCENT : Ui.TEXT, false);
            for (int w = 0; w < 2; w++) {
                int v = y.sheet[w][i];
                boolean may = v < 0 && y.turn == w && y.rolls > 0;
                if (v >= 0 || may) mid(c, "" + (may ? Yacht.points(i, y.dice) : v), 310 + w * 102, t + 15, 16, on ? Ui.ON_ACCENT : may ? GOOD : Ui.TEXT, !may);
            }
            t += 30;
        }
        sum(c, t, "Gesamt", "" + y.total(0), "" + y.total(1));
        side(c, 500, "Gewonnen " + tally("won") + " · Verloren " + tally("lost") + (tally("best") > 0 ? " · Rekord " + tally("best") : ""),
                "OK auf einen Würfel: halten / loslassen\n◄: zum Block, OK: Wurf eintragen");
        for (int i = 0; i < 5; i++) {
            float x = 500 + i * 88, q = 220;
            boolean held = (keep & 1 << i) != 0;
            box(c, x, q + (held ? 14 : 0), 76, 76, 12, y.rolls == 0 ? 0x40FFFFFF : held ? 0xFFFFE3A0 : 0xFFFAFAF5);
            if (y.rolls > 0) for (int n : PIPS[y.dice[i] - 1]) disc(c, x + 18 + n % 3 * 20, q + (held ? 14 : 0) + 18 + n / 3 * 20, 7.5f, 0xFF1B1F23);
            if (held) mid(c, "gehalten", x + 38, q + 102, 13, Ui.MUTED, false);
            if (mine && zone == 0 && die == i) frame(c, x - 4, q - 4 + (held ? 14 : 0), 84, 84, 15, 5, Ui.ACCENT);
        }
        if (!over()) button(c, y.rolls == 0 ? "Würfeln" : y.rolls < 3 ? "Noch einmal würfeln (" + y.rolls + " von 3)" : "Feld links wählen", 500, 346, 428, 46, mine && zone == 1);
    }

    private float sum(Canvas c, float t, String n, String a, String b) {
        box(c, 26, t + 2, 438, 26, 5, Ui.BTN);
        left(c, n, 36, t + 15, 14, Ui.MUTED, false);
        mid(c, a, 310, t + 15, 15, Ui.TEXT, true);
        mid(c, b, 412, t + 15, 15, Ui.TEXT, true);
        return t + 31;
    }

    @Override String rules() {
        return "Pro Runde darfst du bis zu dreimal würfeln und dazwischen Würfel festhalten. Danach trägst du den Wurf in ein freies Feld ein (auch mit 0 Punkten). "
                + "Nach 13 Runden gewinnt die höhere Summe.\n\nEinser bis Sechser: Summe dieser Augen, ab 63 Punkten 35 Bonus. Dreier- und Viererpasch, Chance: alle Augen. "
                + "Full House 25, Kleine Straße (4 in Folge) 30, Große Straße (5 in Folge) 40, Yacht (5 gleiche) 50.\n\nGrün: Punkte, die der aktuelle Wurf bringt.";
    }
}
