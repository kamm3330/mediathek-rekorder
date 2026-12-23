package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.view.KeyEvent;

import de.mediathek.rekorder.game.Dame;
import de.mediathek.rekorder.game.Duel;
import de.mediathek.rekorder.game.Muehle;
import de.mediathek.rekorder.game.Reversi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dame, Mühle und Reversi gegen den Computer (Spieler 1 unten/hell bzw. schwarz bei Reversi). */
final class BoardView extends GameView {
    private static final int X = 24, Y = 20, B = 500;
    private final boolean dame, mill;
    private Duel d;
    private int cur;
    private final List<Integer> sel = new ArrayList<>();
    private int[] last = {};

    BoardView(GameActivity a, int i) {
        super(a, i, true);
        dame = i == 1;
        mill = i == 2;
    }

    @Override void fresh() {
        d = dame ? new Dame() : mill ? new Muehle() : new Reversi();
        cur = dame ? 42 : mill ? 1 : 19;
        sel.clear();
        last = new int[0];
    }

    @Override String state() { return d.save(); }

    @Override void restore(String s) {
        d = dame ? Dame.load(s) : mill ? Muehle.load(s) : Reversi.load(s);
        if (cur == 0) cur = dame ? 42 : mill ? 1 : 19;
        sel.clear();
        last = new int[0];
    }

    @Override boolean over() { return d.winner() != 0; }

    @Override void begun() {
        if (over()) { finish(false); return; }
        if (d.turn == 2) computer();
        else if (d.moves().get(0)[0] < 0 && !mill) {
            note = "Du kannst nicht setzen und musst passen.";
            later(1800, () -> { d = d.play(d.moves().get(0)); save(); begun(); });
        }
    }

    private void finish(boolean score) {
        int w = d.winner();
        note = w == 3 ? "Unentschieden!" : w == 1 ? "Du hast gewonnen!" : "Der Computer hat gewonnen.";
        if (score) count(w == 3 ? "draw" : w == 1 ? "won" : "lost");
    }

    private void computer() {
        note = "Computer denkt …";
        Duel now = d;
        int l = level;
        think(700, () -> Duel.best(now, l, rnd), m -> {
            boolean pass = m[0] < 0 && !mill;
            boolean hit = mill && m[2] >= 0;
            d = d.play(m);
            last = pass ? new int[0] : d instanceof Muehle ? (m[0] < 0 ? new int[]{m[1]} : new int[]{m[0], m[1]}) : m;
            note = pass ? "Der Computer muss passen." : hit ? "Mühle! Der Computer hat dir einen Stein genommen." : "Du bist am Zug."
                    + (dame && d.winner() == 0 && ((Dame) d).mustJump() ? " Du musst schlagen." : "");
            save();
            if (over()) finish(true); else if (d.turn == 2 || d.moves().get(0)[0] < 0 && !mill) begun();
        });
    }

    /** Züge, die mit den gewählten Feldern beginnen. */
    private List<int[]> match(int extra) {
        List<int[]> r = new ArrayList<>();
        for (int[] m : d.moves()) {
            int[] c = d.clicks(m);
            int n = sel.size() + (extra >= 0 ? 1 : 0);
            if (c.length < n) continue;
            boolean ok = extra < 0 || c[n - 1] == extra;
            for (int i = 0; i < sel.size() && ok; i++) ok = c[i] == sel.get(i);
            if (ok) r.add(m);
        }
        return r;
    }

    @Override boolean key(int k) {
        if (arrow(k)) { go(dx(k), dy(k)); return true; }
        if (k != KeyEvent.KEYCODE_DPAD_CENTER || d.turn != 1) return false;
        if (!sel.isEmpty() && sel.get(0) == cur && sel.size() == 1 && d.at(cur) != 0) { sel.clear(); return true; }
        List<int[]> m = match(cur);
        if (m.isEmpty()) {
            boolean busy = mill && taking();
            if (!busy) sel.clear();
            m = busy ? m : match(cur);
            if (m.isEmpty()) {
                note = busy ? "Diesen Stein darfst du nicht nehmen (Steine in einer Mühle sind geschützt)."
                        : dame && ((Dame) d).mustJump() ? "Du musst schlagen!" : "Das geht nicht.";
                return true;
            }
        }
        sel.add(cur);
        int[] c = d.clicks(m.get(0));
        if (m.size() == 1 && c.length == sel.size()) {
            remember();
            d = d.play(m.get(0));
            last = new int[0];
            sel.clear();
            note = "";
            save();
            if (over()) finish(true); else begun();
        } else note = mill && taking() ? "Mühle! Wähle einen Stein des Computers." : dame && sel.size() > 1 ? "Weiter schlagen!" : "Wähle das Ziel.";
        return true;
    }

    /** Mühle geschlossen, jetzt einen Stein wählen? */
    private boolean taking() {
        if (sel.isEmpty()) return false;
        List<int[]> m = match(-1);
        return !m.isEmpty() && m.get(0)[2] >= 0 && d.clicks(m.get(0)).length == sel.size() + 1
                && m.get(0)[1] == sel.get(sel.size() - 1);
    }

    @Override boolean back() {
        if (sel.isEmpty()) return false;
        sel.clear();
        note = "Du bist am Zug.";
        invalidate();
        return true;
    }

    private void go(int dx, int dy) {
        if (!mill) {
            int r = cur / 8, c = cur % 8;
            if (dame && dy != 0) { if (r + dy >= 0 && r + dy < 8) { r += dy; c ^= 1; } }
            else { int s = dame ? 2 : 1; if (c + dx * s >= 0 && c + dx * s < 8) c += dx * s; r = clamp(r + dy, 0, 7); }
            cur = r * 8 + c;
            return;
        }
        int at = Muehle.xy(cur), best = -1, cost = 99;
        for (int i = 0; i < 24; i++) {
            int q = Muehle.xy(i), x = q / 10 - at / 10, y = q % 10 - at % 10;
            int along = x * dx + y * dy, side = Math.abs(dx != 0 ? y : x);
            if (along > 0 && along + 3 * side < cost) { cost = along + 3 * side; best = i; }
        }
        if (best >= 0) cur = best;
    }

    /** Stein auf dem Feld, angefangener Zug schon ausgeführt. */
    private int at(int i) {
        if (!sel.isEmpty()) {
            int from = sel.get(0), to = sel.get(sel.size() - 1);
            if (i == to) return d.at(from) == 0 ? 1 : d.at(from);
            if (i == from) return 0;
        }
        return d.at(i);
    }

    private void stone(Canvas c, float x, float y, float r, int who) {
        boolean one = who % 2 == 1;
        boolean light = one != !(dame || mill);
        disc(c, x, y + 2, r, 0x66000000);
        disc(c, x, y, r, light ? 0xFFF1E6CF : 0xFF23201E);
        ring(c, x, y, r * 0.68f, 1.5f, light ? 0xFFC9B68F : 0xFF5A524B);
        if (!light) ring(c, x, y, r, 1, 0xFF6B625A);
        if (who > 2) mid(c, "D", x, y, r, light ? 0xFF8A5A12 : 0xFFFFC94A, true);
    }

    @Override void paint(Canvas c) {
        float f = B / 8f;
        boolean mine = d.turn == 1 && !over();
        boolean[] target = new boolean[64];
        if (mine && (!sel.isEmpty() || !dame && !mill)) {
            for (int[] m : match(-1)) { int[] k = d.clicks(m); if (k.length > sel.size() && k[sel.size()] >= 0) target[k[sel.size()]] = true; }
        }
        boolean[] own = new boolean[64];
        if (mine && sel.isEmpty() && (dame || mill)) for (int[] m : d.moves()) if (m[0] >= 0) own[m[0]] = true;
        if (mill) box(c, X - 8, Y - 8, B + 16, B + 16, 8, 0xFFC79A5B);
        else box(c, X - 6, Y - 6, B + 12, B + 12, 6, 0xFF4A3320);
        if (mill) {
            p.setStrokeWidth(3);
            float g = B / 7f;
            for (int r = 0; r < 3; r++) frame(c, X + g * (r + .5f), Y + g * (r + .5f), g * (6 - 2 * r), g * (6 - 2 * r), 0, 3, 0xFF4A3018);
            p.setColor(0xFF4A3018);
            p.setStrokeWidth(3);
            float m = X + B / 2f, n = Y + B / 2f, o = g * .5f, i = g * 2.5f;
            c.drawLine(m, Y + o, m, Y + i, p);
            c.drawLine(m, Y + B - i, m, Y + B - o, p);
            c.drawLine(X + o, n, X + i, n, p);
            c.drawLine(X + B - i, n, X + B - o, n, p);
        }
        for (int i = 0; i < (mill ? 24 : 64); i++) {
            float x, y, r;
            if (mill) {
                float g = B / 7f;
                x = X + g * (Muehle.xy(i) / 10 + .5f);
                y = Y + g * (Muehle.xy(i) % 10 + .5f);
                r = 24;
                disc(c, x, y, 7, 0xFF4A3018);
            } else {
                x = X + f * (i % 8 + .5f);
                y = Y + f * (i / 8 + .5f);
                r = f * .4f;
                boolean dark = (i / 8 + i % 8) % 2 == 1;
                int col = dame ? dark ? 0xFF8A5A35 : 0xFFE8D2AE : 0xFF1F7A4A;
                box(c, x - f / 2 + (dame ? 0 : .7f), y - f / 2 + (dame ? 0 : .7f), f - (dame ? 0 : 1.4f), f - (dame ? 0 : 1.4f), 0, col);
            }
            for (int l : last) if (l == i) { if (mill) ring(c, x, y, 29, 4, 0xFF2E6FD0); else box(c, x - f / 2, y - f / 2, f, f, 0, 0x554A9BFF); }
            int who = at(i);
            if (who != 0) stone(c, x, y, r, who);
            if (own[i]) ring(c, x, y, r + 1, 2.5f, 0xFF2FA866);
            if (target[i]) { if (who != 0) ring(c, x, y, r + 2, 3, BAD); else disc(c, x, y, dame || mill ? 10 : 6, dame || mill ? 0xFF2FA866 : 0x99FFFFFF); }
            if (!sel.isEmpty() && sel.get(sel.size() - 1) == i) ring(c, x, y, r + 2, 4, 0xFF2FA866);
            if (i == cur && mine) {
                if (mill) frame(c, x - 31, y - 31, 62, 62, 8, 5, 0xFFD02020);
                else frame(c, x - f / 2 + 2, y - f / 2 + 2, f - 4, f - 4, 4, 5, Ui.ACCENT);
            }
        }
        String info;
        if (mill) {
            Muehle m = (Muehle) d;
            info = "Du (hell): " + m.count(1) + " Steine" + (m.hand1 > 0 ? ", noch " + m.hand1 + " zu setzen" : "")
                    + "\nComputer (dunkel): " + m.count(2) + " Steine" + (m.hand2 > 0 ? ", noch " + m.hand2 + " zu setzen" : "");
        } else {
            int x = 0, y = 0;
            for (int i = 0; i < 64; i++) { if (d.at(i) % 2 == 1) x++; else if (d.at(i) != 0) y++; }
            info = (dame ? "Du (hell): " : "Du (schwarz): ") + x + " Steine\n" + (dame ? "Computer (dunkel): " : "Computer (weiß): ") + y + " Steine";
        }
        info += "\n\nGewonnen " + tally("won") + " · Verloren " + tally("lost") + (tally("draw") > 0 ? " · Remis " + tally("draw") : "");
        side(c, 560, info, dame || mill ? "Pfeiltasten: Feld wählen\nOK: Stein nehmen, dann Ziel" : "Pfeiltasten: Feld wählen\nOK: Stein setzen");
    }

    @Override String rules() {
        if (dame) return "Steine ziehen schräg vorwärts auf freie dunkle Felder. Gegnerische Steine werden übersprungen; Schlagen ist Pflicht, auch mehrfach. "
                + "Wer die letzte Reihe erreicht, bekommt eine Dame (D): Sie zieht und schlägt beliebig weit in alle Richtungen und landet direkt hinter dem "
                + "geschlagenen Stein. Verloren hat, wer nicht mehr ziehen kann.\n\nGrün umrandet: Steine, die ziehen können. Grüner Punkt: mögliches Ziel.";
        if (mill) return "Zuerst setzen beide abwechselnd neun Steine, danach wird entlang der Linien gezogen. Drei eigene Steine in einer Linie sind eine Mühle: "
                + "Dann nimmst du dem Gegner einen Stein weg (nicht aus einer Mühle, außer es gibt keinen anderen). Mit nur noch drei Steinen darf man springen. "
                + "Verloren hat, wer nur noch zwei Steine hat oder nicht ziehen kann.";
        return "Setze einen Stein so, dass gegnerische Steine zwischen deinem neuen und einem deiner anderen Steine liegen (gerade oder schräg). Diese werden "
                + "umgedreht. Wer nicht setzen kann, passt. Am Ende gewinnt, wer mehr Steine hat. Ecken sind besonders wertvoll.\n\nHelle Punkte: mögliche Felder.";
    }
}
