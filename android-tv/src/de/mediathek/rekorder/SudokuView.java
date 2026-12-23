package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.view.KeyEvent;

import de.mediathek.rekorder.game.Sudoku;

import java.util.List;

/** Sudoku: links das Gitter, rechts die Zahlentafel (Zifferntasten der Fernbedienung gehen auch). */
final class SudokuView extends GameView {
    private static final String[] PAD = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "Löschen", "Notiz", "Tipp"};
    private Sudoku s;
    private int cur = 40, pad = 4;
    private boolean inPad, notes;

    SudokuView(GameActivity a) { super(a, 4, true); }

    @Override void fresh() { s = Sudoku.create(level, rnd); inPad = false; }
    @Override String state() { return s.save(); }
    @Override void restore(String t) { s = Sudoku.load(t); if (over()) note = "Gelöst!"; }
    @Override boolean over() { return s.left() == 0; }

    @Override void setLevel(int l) {
        super.setLevel(l);
        note = "Die Stufe gilt ab dem nächsten neuen Spiel.";
    }

    @Override void extras(List<String> t, List<Runnable> r) {
        t.add("Fehler suchen");
        r.add(() -> {
            int n = 0;
            for (int i = 80; i >= 0; i--) if (s.val[i] != 0 && s.val[i] != s.solution[i]) { n++; cur = i; }
            note = n == 0 ? "Bisher ist alles richtig." : n == 1 ? "1 Zahl ist falsch (markiert)." : n + " Zahlen sind falsch, die erste ist markiert.";
        });
    }

    private void digit(int n) {
        if (s.given[cur] != 0) { note = "Diese Zahl ist vorgegeben."; return; }
        remember();
        if (notes && n > 0) { if (s.val[cur] == 0) s.note[cur] ^= 1 << n; }
        else { s.set(cur, n == s.val[cur] ? 0 : n); if (n == 0) s.note[cur] = 0; }
        note = "";
        if (over()) { note = "Gelöst! Glückwunsch."; count("won"); }
        save();
    }

    @Override boolean back() {
        if (!inPad) return false;
        inPad = false;
        invalidate();
        return true;
    }

    @Override boolean key(int k) {
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { digit(k - KeyEvent.KEYCODE_0); return true; }
        if (arrow(k)) {
            if (inPad) {
                if (pad % 3 == 0 && dx(k) < 0) inPad = false;
                else pad = clamp(pad / 3 + dy(k), 0, 3) * 3 + clamp(pad % 3 + dx(k), 0, 2);
            } else cur = clamp(cur / 9 + dy(k), 0, 8) * 9 + clamp(cur % 9 + dx(k), 0, 8);
            return true;
        }
        if (k != KeyEvent.KEYCODE_DPAD_CENTER) return false;
        if (!inPad) {
            if (s.given[cur] != 0) note = "Diese Zahl ist vorgegeben."; else { inPad = true; note = ""; }
        } else if (pad < 9) { digit(pad + 1); if (!notes) inPad = false; }
        else if (pad == 9) { digit(0); inPad = false; }
        else if (pad == 10) notes = !notes;
        else { boolean n = notes; notes = false; if (s.val[cur] != s.solution[cur]) digit(s.solution[cur]); notes = n; inPad = false; }
        return true;
    }

    @Override void paint(Canvas c) {
        float f = 500 / 9f;
        int[] seen = new int[10];
        for (int v : s.val) seen[v]++;
        box(c, 20, 16, 508, 508, 4, 0xFF20262C);
        for (int i = 0; i < 81; i++) {
            float x = 24 + i % 9 * f, y = 20 + i / 9 * f;
            boolean same = s.val[cur] != 0 && s.val[i] == s.val[cur];
            box(c, x + (i % 3 == 0 ? 1.5f : .5f), y + (i / 9 % 3 == 0 ? 1.5f : .5f), f - (i % 3 == 0 ? 2 : 1), f - (i / 9 % 3 == 0 ? 2 : 1), 0,
                    i == cur ? 0xFFFFE08A : same ? 0xFFBBD7F5 : Sudoku.peers(i, cur) ? 0xFFE3E8EC : 0xFFFFFFFF);
            if (s.val[i] != 0) mid(c, "" + s.val[i], x + f / 2, y + f / 2, 32, s.clash(i) ? 0xFFD32020 : s.given[i] != 0 ? 0xFF15191D : 0xFF1B62C4, s.given[i] != 0);
            else for (int n = 1; n <= 9; n++) if ((s.note[i] & 1 << n) != 0) mid(c, "" + n, x + f * ((n - 1) % 3 + .7f) / 3.4f + 2, y + f * ((n - 1) / 3 + .7f) / 3.4f + 2, 14, 0xFF56616B, false);
        }
        for (int i = 0; i <= 3; i++) {
            box(c, 24 + i * f * 3 - 1.5f, 18, 3, 504, 0, 0xFF20262C);
            box(c, 22, 20 + i * f * 3 - 1.5f, 504, 3, 0, 0xFF20262C);
        }
        frame(c, 24 + cur % 9 * f + 2, 20 + cur / 9 * f + 2, f - 4, f - 4, 3, 4, inPad ? 0xFF8A939B : 0xFFE08600);
        int open = 0;
        for (int v : s.val) if (v == 0) open++;
        side(c, 560, "Noch " + open + " Felder · gelöst: " + tally("won"), "OK: Zahl wählen, oder Zifferntaste drücken\nZiffer 0: löschen");
        for (int i = 0; i < 12; i++) {
            float x = 560 + i % 3 * 126, y = 218 + i / 3 * 62;
            boolean on = inPad && pad == i;
            box(c, x, y, 118, 54, 7, on ? Ui.ACCENT : i == 10 && notes ? 0xFF2F7D55 : Ui.BTN);
            mid(c, i == 10 ? "Notiz " + (notes ? "an" : "aus") : PAD[i], x + 59, y + 27, i < 9 ? 26 : 15,
                    on ? Ui.ON_ACCENT : i < 9 && seen[i + 1] >= 9 ? Ui.MUTED & 0x60FFFFFF : Ui.TEXT, true);
        }
    }

    @Override String rules() {
        return "Jede Zeile, jede Spalte und jeder 3×3-Block enthält die Zahlen 1 bis 9 genau einmal. Es gibt immer genau eine Lösung.\n\n"
                + "Feld wählen, OK, dann rechts die Zahl wählen. „Notiz“: kleine Merkzahlen. „Tipp“ trägt die richtige Zahl ein. "
                + "Rot: Die Zahl kommt doppelt vor. Im Menü: „Fehler suchen“.";
    }
}
