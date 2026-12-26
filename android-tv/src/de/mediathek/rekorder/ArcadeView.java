package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.KeyEvent;

import de.mediathek.rekorder.game.Arcade;

/** Echtzeitspiele: läuft im Bildtakt, gehaltene Tasten, Pause sobald ein Menü aufgeht oder die App verlassen wird. */
abstract class ArcadeView<T extends Arcade> extends GameView {
    static final double TICK = 1 / 60.0;
    T g;
    final boolean[] held = new boolean[5];
    final Path path = new Path();
    private boolean paused = true, okLong;
    private long last, ended;
    private double rest;

    ArcadeView(GameActivity a, int index) { super(a, index, true); }

    abstract T create();
    abstract T load(String s);
    abstract void draw(Canvas c, float x);
    /** OK gedrückt halten löst DROP aus, kurzes OK wirkt erst beim Loslassen. */
    boolean longOk() { return false; }
    /** Mitte des Spielfelds für die Pause-Anzeige. */
    float center() { return 376; }

    @Override final void fresh() { g = create(); g.skill = level; }
    @Override final String state() { return g.save(); }
    @Override final void restore(String s) { g = load(s); g.skill = level; }
    @Override final boolean over() { return g.over; }
    @Override final boolean ready() { return SystemClock.uptimeMillis() - ended > 900; }
    @Override void begun() { pause(); if (g.over) note = "Spiel beendet."; }
    @Override void setLevel(int l) { super.setLevel(l); g.skill = l; }
    @Override final boolean key(int k) { return false; }

    private void pause() {
        paused = true;
        java.util.Arrays.fill(held, false);
        invalidate();
    }

    @Override final void leave() {
        pause();
        if (g != null) save();
    }

    @Override public void onWindowFocusChanged(boolean on) {
        super.onWindowFocusChanged(on);
        if (!on && g != null) pause();
    }

    private static int index(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return Arcade.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Arcade.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Arcade.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Arcade.RIGHT;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_BUTTON_A: return Arcade.OK;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_CHANNEL_UP: return Arcade.TURN;
            case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_BUTTON_Y: case KeyEvent.KEYCODE_CHANNEL_DOWN: return Arcade.DROP;
            default: return -1;
        }
    }

    @Override final boolean press(int k, int repeat) {
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_P) {
            if (repeat == 0) { if (paused) resume(); else pause(); }
            return true;
        }
        int i = index(k);
        if (i < 0) return false;
        if (paused) {
            if (repeat > 0) return true;
            resume();
            if (i >= Arcade.OK) { okLong = true; return true; } // die Taste zum Weiterspielen löst nichts aus
        }
        if (i == Arcade.OK && longOk()) {
            if (repeat == 0) okLong = false;
            else if (!okLong) { okLong = true; g.press(Arcade.DROP); }
            return true;
        }
        if (i < held.length) held[i] = true;
        if (repeat == 0) g.press(i);
        return true;
    }

    @Override final boolean release(int k) {
        int i = index(k);
        if (i < 0) return false;
        if (i < held.length) held[i] = false;
        if (i == Arcade.OK && longOk() && !okLong && !paused && !g.over) { okLong = true; g.press(Arcade.OK); }
        return true;
    }

    private void resume() {
        paused = false;
        note = "";
        last = 0;
        invalidate();
    }

    @Override final void paint(Canvas c) {
        long now = SystemClock.uptimeMillis();
        if (!paused && !g.over) {
            if (last > 0) rest += Math.min(.1, (now - last) / 1000.0); // nach einem Hänger nicht vorspulen
            last = now;
            for (; rest >= TICK && !g.over; rest -= TICK) g.step(TICK, held);
            if (g.over) {
                ended = now;
                java.util.Arrays.fill(held, false);
                note = record("best", g.score, true) && g.score > 0 ? "Neuer Rekord!" : "Spiel beendet.";
                save();
            }
            postInvalidateOnAnimation();
        }
        draw(c, 756);
        if (g.over || paused) {
            float m = center();
            box(c, m - 200, 226, 400, 88, 12, 0xE0101820);
            mid(c, g.over ? "Game Over" : g.time > 0 ? "Pause" : "Bereit?", m, 256, 28, Ui.TEXT, true);
            mid(c, g.over ? g.score + " Punkte" : "beliebige Pfeiltaste oder OK", m, 290, 15, Ui.MUTED, false);
        }
    }

    final String points() { return "Punkte: " + g.score + "\nRekord: " + Math.max(g.score, tally("best")); }

    final void line(Canvas c, double x, double y, double x2, double y2, float width, int color) {
        p.setColor(color);
        p.setStrokeWidth(width);
        c.drawLine((float) x, (float) y, (float) x2, (float) y2, p);
    }

    /** Vieleck aus x/y-Paaren; width 0 = gefüllt. */
    final void poly(Canvas c, float width, int color, float... v) {
        path.rewind();
        for (int i = 0; i < v.length; i += 2) if (i == 0) path.moveTo(v[0], v[1]); else path.lineTo(v[i], v[i + 1]);
        path.close();
        p.setColor(color);
        p.setStyle(width > 0 ? android.graphics.Paint.Style.STROKE : android.graphics.Paint.Style.FILL);
        p.setStrokeWidth(width);
        c.drawPath(path, p);
        p.setStyle(android.graphics.Paint.Style.FILL);
    }

    static int shade(int color, double f) {
        int r = (int) Math.min(255, (color >> 16 & 255) * f), gr = (int) Math.min(255, (color >> 8 & 255) * f), b = (int) Math.min(255, (color & 255) * f);
        return color & 0xFF000000 | r << 16 | gr << 8 | b;
    }
}
