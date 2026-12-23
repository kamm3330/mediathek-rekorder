package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.view.KeyEvent;

import de.mediathek.rekorder.game.Scrabble;
import de.mediathek.rekorder.game.Words;

import java.util.ArrayList;
import java.util.List;

/** Scrabble gegen den Computer: OK auf ein Feld, dann rechts die Buchstaben nacheinander wählen. */
final class ScrabbleView extends GameView {
    private static final float F = 500 / 15f, X = 20, Y = 20, RX = 548, RY = 250, RS = 54, BY = 330;
    private static final int[] CAP = {12, 25, 9999};
    private static Words words;
    private Scrabble s;
    private int cur = 112, zone, slot, btn;
    private boolean down, swap, busy;
    private int mask;
    /** Gelegte Steine: {Feld, Buchstabe, Platz auf der Bank}. */
    private final List<int[]> laid = new ArrayList<>();
    private List<int[]> last = new ArrayList<>();
    private Scrabble.Move check;

    ScrabbleView(GameActivity a) { super(a, 3, true); }

    @Override void fresh() { s = Scrabble.create(rnd); clear(); cur = 112; zone = 0; last.clear(); }
    @Override String state() { return s.save(); }
    @Override void restore(String t) { s = Scrabble.load(t); clear(); if (s.over) result(); }
    @Override boolean over() { return s.over; }

    private void clear() { laid.clear(); swap = busy = false; mask = 0; check = null; }

    @Override void begun() {
        if (words == null) {
            note = "Wörterbuch wird geladen …";
            busy = true;
            think(0, () -> {
                try (java.io.InputStream in = a.getAssets().open("woerter.bin")) { return new Words(in); }
                catch (java.io.IOException e) { return null; }
            }, w -> {
                busy = false;
                words = w;
                note = w == null ? "Das Wörterbuch fehlt." : "";
                if (w != null) begun();
            });
            return;
        }
        if (s.over) return;
        if (s.turn == 1) computer(); else if (note.isEmpty()) note = "Du bist dran.";
    }

    private void result() {
        note = (s.score[0] > s.score[1] ? "Du hast gewonnen!" : s.score[0] < s.score[1] ? "Der Computer hat gewonnen." : "Unentschieden!");
    }

    private void moved() {
        clear();
        save();
        if (!s.over) return;
        result();
        if (s.score[0] != s.score[1]) count(s.score[0] > s.score[1] ? "won" : "lost");
        record("best", s.score[0], true);
    }

    private void computer() {
        note = "Computer überlegt …";
        int cap = CAP[level];
        think(900, () -> s.best(words, cap), m -> {
            last = new ArrayList<>();
            if (m != null) {
                last = m.tiles;
                note = "Computer: " + m.word + ", " + m.points + " Punkte.";
                s.play(m);
            } else {
                note = "Der Computer tauscht Steine.";
                if (!s.swap((1 << s.racks.get(1).size()) - 1, rnd)) { note = "Der Computer passt."; s.pass(); }
            }
            moved();
        });
    }

    private int[] laidAt(int cell) {
        for (int[] l : laid) if (l[0] == cell) return l;
        return null;
    }

    private boolean used(int i) {
        for (int[] l : laid) if (l[2] == i) return true;
        return false;
    }

    private void recheck() { check = laid.isEmpty() || words == null ? null : s.check(new ArrayList<>(laid), words); }

    /** Nächstes freies Feld in Schreibrichtung. */
    private void advance() {
        int c = cur;
        while (s.board[c] >= 0 || laidAt(c) != null) {
            if (down ? c + 15 > 224 : c % 15 == 14) return;
            c += down ? 15 : 1;
        }
        cur = c;
    }

    private void lay(int i, int tile) {
        laid.add(new int[]{cur, tile, i});
        advance();
        recheck();
        invalidate();
    }

    private void pick() {
        List<Integer> r = s.racks.get(0);
        if (slot >= r.size()) return;
        if (swap) { mask ^= 1 << slot; return; }
        if (used(slot)) { laid.removeIf(l -> l[2] == slot); recheck(); return; }
        if (s.board[cur] >= 0 || laidAt(cur) != null) { note = "Wähle zuerst ein freies Feld."; zone = 0; return; }
        int i = slot;
        if (r.get(i) != Scrabble.JOKER) { lay(i, r.get(i)); return; }
        String[] ab = Words.AB.split("");
        Ui.choose(a, "Joker: welcher Buchstabe?", ab, 0, l -> { if (!used(i) && laidAt(cur) == null) lay(i, l + 32); });
    }

    private String[] buttons() {
        return new String[]{"Wort legen", "Richtung: " + (down ? "▼ nach unten" : "► nach rechts"), "Steine zurück",
                swap ? mask == 0 ? "Tausch abbrechen" : "Jetzt tauschen" : "Tauschen …", "Tipp", "Passen"};
    }

    private void press() {
        switch (btn) {
            case 0:
                recheck();
                if (check == null) note = "Noch kein Stein gelegt.";
                else if (!check.error.isEmpty()) note = check.error;
                else {
                    Scrabble.Move m = check;
                    note = "";
                    last = new ArrayList<>();
                    s.play(m);
                    moved();
                    zone = 0;
                    begun();
                }
                break;
            case 1: down = !down; break;
            case 2: clear(); note = ""; break;
            case 3:
                if (!swap) {
                    if (s.bag.size() < 7) { note = "Im Beutel sind zu wenige Steine zum Tauschen."; return; }
                    clear();
                    swap = true;
                    zone = 1;
                    note = "Steine zum Tauschen mit OK markieren, dann „Jetzt tauschen“.";
                } else if (mask == 0) { swap = false; note = ""; }
                else { s.swap(mask, rnd); moved(); zone = 0; begun(); }
                break;
            case 4:
                clear();
                busy = true;
                note = "Suche …";
                think(0, () -> s.best(words, 9999), m -> {
                    busy = false;
                    if (m == null) { note = "Kein Wort möglich – tausche Steine oder passe."; return; }
                    List<Integer> r = s.racks.get(0);
                    for (int[] t : m.tiles) for (int i = 0; i < r.size(); i++) {
                        if (!used(i) && r.get(i) == (t[1] >= 32 ? Scrabble.JOKER : t[1])) { laid.add(new int[]{t[0], t[1], i}); break; }
                    }
                    note = "";
                    btn = 0;
                    recheck();
                });
                break;
            default:
                Ui.confirm(a, "Passen?", "Du setzt diese Runde aus.", "Passen", () -> { note = ""; s.pass(); moved(); begun(); invalidate(); });
        }
    }

    @Override boolean back() {
        if (zone == 0) return false;
        zone = 0;
        invalidate();
        return true;
    }

    @Override boolean key(int k) {
        if (arrow(k)) {
            int dx = dx(k), dy = dy(k);
            if (zone == 0) {
                if (dx > 0 && cur % 15 == 14) zone = 1;
                else cur = clamp(cur / 15 + dy, 0, 14) * 15 + clamp(cur % 15 + dx, 0, 14);
            } else if (zone == 1) {
                if (dx < 0 && slot == 0) zone = 0; else slot = clamp(slot + dx, 0, 6);
                if (dy > 0) { zone = 2; btn = swap ? 3 : slot > 3 ? 1 : 0; }
            } else {
                if (dx < 0 && btn % 2 == 0) zone = 0;
                else if (dy < 0 && btn < 2) zone = 1;
                else btn = clamp(btn / 2 + dy, 0, 2) * 2 + clamp(btn % 2 + dx, 0, 1);
            }
            return true;
        }
        if (k != KeyEvent.KEYCODE_DPAD_CENTER || busy || s.turn != 0 || words == null) return false;
        if (zone == 0) {
            int[] l = laidAt(cur);
            if (l != null) { laid.remove(l); recheck(); }
            else if (s.board[cur] >= 0) note = "Hier liegt schon ein Stein.";
            else { zone = 1; note = ""; }
        } else if (zone == 1) pick();
        else press();
        return true;
    }

    private void tile(Canvas c, float x, float y, float f, int t, int color) {
        box(c, x + 1, y + 1, f - 2, f - 2, f / 8, color);
        boolean joker = t >= 32 || t == Scrabble.JOKER;
        mid(c, Scrabble.text(t), x + f * .45f, y + f * .48f, f * .62f, joker ? 0xFFB0302A : 0xFF1D1A14, true);
        if (!joker) mid(c, "" + Scrabble.POINTS[t], x + f * .81f, y + f * .8f, f * .28f, 0xFF4B4436, false);
    }

    @Override void paint(Canvas c) {
        box(c, X - 4, Y - 4, 508, 508, 4, 0xFF0D3B33);
        for (int i = 0; i < 225; i++) {
            float x = X + i % 15 * F, y = Y + i / 15 * F;
            int[] l = laidAt(i);
            if (l != null) tile(c, x, y, F, l[1], 0xFFFFD45E);
            else if (s.board[i] >= 0) {
                boolean fresh = false;
                for (int[] t : last) fresh |= t[0] == i;
                tile(c, x, y, F, s.board[i], fresh ? 0xFFBFE3FF : 0xFFF0E2BE);
            } else {
                char b = Scrabble.bonus(i);
                box(c, x + .7f, y + .7f, F - 1.4f, F - 1.4f, 2, b == 'T' ? 0xFFC6413A : b == 'D' ? 0xFFDF8F95 : b == 't' ? 0xFF2F74B5 : b == 'd' ? 0xFF8CBBD9 : 0xFF1F6B5C);
                if (i == 112) mid(c, "★", x + F / 2, y + F / 2, 20, 0xFF4A2226, false);
                else if (b != '.') mid(c, b == 'T' ? "3W" : b == 'D' ? "2W" : b == 't' ? "3B" : "2B", x + F / 2, y + F / 2, 12, b == 'D' || b == 'd' ? 0xFF2A2F33 : 0xFFFFFFFF, false);
            }
            if (i == cur && !over()) {
                frame(c, x + 1, y + 1, F - 2, F - 2, 4, 4, zone == 0 ? Ui.ACCENT : 0xFFFFFFFF);
            }
        }
        String info = "Du: " + s.score[0] + "     Computer: " + s.score[1] + "\nNoch " + s.bag.size() + " Steine im Beutel · gewonnen " + tally("won") + ", verloren " + tally("lost");
        side(c, RX, info, "OK auf ein Feld: dort beginnen, dann Buchstaben wählen\nOK auf einen gelegten Stein: zurücknehmen");
        if (check != null) para(c, check.error.isEmpty() ? check.word + ": " + check.points + " Punkte – „Wort legen“" : check.error, RX, 196, 390, 15,
                check.error.isEmpty() ? GOOD : BAD, true);
        List<Integer> r = s.racks.get(0);
        for (int i = 0; i < 7; i++) {
            float x = RX + i * (RS + 2);
            box(c, x, RY, RS, RS, 6, Ui.PANEL);
            if (i < r.size() && !used(i)) tile(c, x, RY, RS, r.get(i), swap && (mask & 1 << i) != 0 ? 0xFFFF9D8A : 0xFFF0E2BE);
            if (zone == 1 && slot == i && !over()) frame(c, x - 1, RY - 1, RS + 2, RS + 2, 7, 5, Ui.ACCENT);
        }
        String[] b = buttons();
        for (int i = 0; i < 6; i++) button(c, b[i], RX + i % 2 * 198, BY + i / 2 * 46, 190, 38, zone == 2 && btn == i && !over());
    }

    @Override String rules() {
        return "Lege Wörter waagerecht oder senkrecht; jedes Wort muss an schon liegende Steine anschließen, das erste geht über den Stern in der Mitte. "
                + "2B/3B: Buchstabe zählt doppelt/dreifach, 2W/3W: ganzes Wort. Alle sieben Steine auf einmal: 50 Punkte extra. Der leere Stein ist ein Joker.\n\n"
                + "OK auf das erste freie Feld, dann rechts die Buchstaben nacheinander mit OK wählen; liegende Steine werden übersprungen. „Richtung“ wechselt zwischen "
                + "waagerecht und senkrecht. Danach „Wort legen“. „Tipp“ legt das beste Wort probeweise hin.\n\nGeprüft wird mit einer freien Wortliste (590.000 Wörter, ß = SS).";
    }
}
