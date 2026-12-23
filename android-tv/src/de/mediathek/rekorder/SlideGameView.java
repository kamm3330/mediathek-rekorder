package de.mediathek.rekorder;

import android.graphics.Canvas;

import de.mediathek.rekorder.game.Slide;

/** 2048. */
final class SlideGameView extends GameView {
    private static final int[] COLORS = {0xFFEEE4DA, 0xFFEDE0C8, 0xFFF2B179, 0xFFF59563, 0xFFF67C5F, 0xFFF65E3B, 0xFFEDCF72, 0xFFEDCC61, 0xFFEDC850, 0xFFEDC53F, 0xFFEDC22E};
    private Slide s;
    private long popped;

    SlideGameView(GameActivity a) { super(a, 7, false); }

    @Override void fresh() { s = Slide.create(rnd); }
    @Override String state() { return s.save(); }
    @Override void restore(String t) { s = Slide.load(t); if (s.stuck()) end(); }
    @Override boolean over() { return s.stuck(); }

    private void end() { note = "Kein Zug mehr möglich."; }

    @Override boolean key(int k) {
        if (!arrow(k)) return false;
        String was = s.save();
        int top = s.top();
        if (!s.move(dx(k) < 0 ? 0 : dx(k) > 0 ? 1 : dy(k) < 0 ? 2 : 3, rnd)) return true;
        remember(was);
        popped = System.currentTimeMillis();
        note = s.top() > top && s.top() >= 11 ? "Geschafft: " + (1 << s.top()) + "! Du kannst weiterspielen." : "";
        record("best", s.score, true);
        if (s.stuck()) end();
        save();
        return true;
    }

    @Override void paint(Canvas c) {
        box(c, 24, 20, 500, 500, 10, 0xFF6F6459);
        float f = 122, age = Math.min(1, (System.currentTimeMillis() - popped) / 140f);
        for (int i = 0; i < 16; i++) {
            float x = 24 + 8 + i % 4 * f, y = 20 + 8 + i / 4 * f, w = 118;
            int v = s.b[i];
            box(c, x, y, w, w, 7, 0xFF8B7F74);
            if (v == 0) continue;
            float g = i == s.fresh ? (1 - age) * w / 2 * .6f : 0;
            box(c, x + g, y + g, w - 2 * g, w - 2 * g, 7, v <= COLORS.length ? COLORS[v - 1] : 0xFF3C3A32);
            String t = String.valueOf(1 << v);
            mid(c, t, x + w / 2, y + w / 2, t.length() < 3 ? 48 : t.length() < 4 ? 42 : t.length() < 5 ? 34 : 27, v < 3 ? 0xFF6B6157 : 0xFFFFFFFF, true);
        }
        if (age < 1) postInvalidateOnAnimation();
        side(c, 560, "Punkte: " + s.score + "\nRekord: " + Math.max(s.score, tally("best")), "Pfeiltasten: alle Steine schieben");
    }

    @Override String rules() {
        return "Schiebe mit den Pfeiltasten alle Steine in eine Richtung. Zwei gleiche Zahlen verschmelzen zu ihrer Summe, nach jedem Zug kommt ein neuer Stein dazu. "
                + "Ziel ist der Stein 2048, danach geht es weiter um Punkte.";
    }
}
