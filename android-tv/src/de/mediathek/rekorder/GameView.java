package de.mediathek.rekorder;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;

/** Grundlage aller Spiele: zeichnet auf einer Fläche von 960×540 Einheiten, speichert Spielstand, Stufe und Siege. */
abstract class GameView extends View {
    static final int BAD = 0xFFFF6B5E, GOOD = 0xFF5BD68A;
    final GameActivity a;
    final String id, name;
    final boolean levels;
    final Random rnd = new Random();
    final SharedPreferences sp;
    int level;
    /** Wird bei neuem Spiel/Rücknahme erhöht: verspätete Computerzüge verfallen. */
    volatile int token;
    /** Hinweiszeile in der Seitenspalte. */
    String note = "";
    private final ArrayDeque<String> undo = new ArrayDeque<>();
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    GameView(GameActivity a, int index, boolean levels) {
        super(a);
        this.a = a;
        id = GameActivity.IDS[index];
        name = GameActivity.NAMES[index];
        this.levels = levels;
        sp = a.getSharedPreferences("games", android.content.Context.MODE_PRIVATE);
        level = Math.max(0, Math.min(2, sp.getInt(id + ".level", 1)));
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        setBackground(Ui.background());
    }

    abstract void fresh();
    abstract String state();
    abstract void restore(String s);
    abstract void paint(Canvas c);
    abstract boolean key(int k);
    abstract boolean over();
    abstract String rules();
    boolean back() { return false; }
    /** Echtzeitspiele: Taste gedrückt (repeat > 0 = gehalten) bzw. losgelassen; true = verarbeitet. */
    boolean press(int k, int repeat) { return false; }
    boolean release(int k) { return false; }
    /** App oder Spiel wird verlassen. */
    void leave() { }
    /** Darf OK nach dem Ende schon ein neues Spiel beginnen? Verhindert Versehen beim Dauerfeuer. */
    boolean ready() { return true; }
    /** Nach Laden, neuem Spiel oder Rücknahme: z. B. Computer ziehen lassen. */
    void begun() { }
    void extras(List<String> t, List<Runnable> r) { }

    final void start() {
        String s = sp.getString(id + ".state", "");
        boolean ok = false;
        if (!s.isEmpty()) try { restore(s); ok = true; } catch (RuntimeException ignored) { } // beschädigt: neues Spiel
        if (ok) begun(); else newGame();
    }

    final void newGame() {
        token++;
        undo.clear();
        note = "";
        fresh();
        save();
        begun();
        invalidate();
    }

    void setLevel(int l) {
        level = l;
        sp.edit().putInt(id + ".level", l).apply();
        invalidate();
    }

    final void save() { sp.edit().putString(id + ".state", state()).apply(); }

    /** Vor einem eigenen Zug aufrufen. */
    final void remember() { remember(state()); }
    final void remember(String s) {
        undo.push(s);
        if (undo.size() > 300) undo.removeLast();
    }
    final boolean canUndo() { return !undo.isEmpty(); }
    final void undo() {
        if (undo.isEmpty()) return;
        token++;
        note = "";
        restore(undo.pop());
        save();
        begun();
        invalidate();
    }

    private static final String[] STATS = {"won", "lost", "draw", "best"};
    final boolean hasStats() {
        for (String k : STATS) if (sp.contains(id + "." + k)) return true;
        return false;
    }
    final void clearStats() {
        SharedPreferences.Editor e = sp.edit();
        for (String k : STATS) e.remove(id + "." + k);
        e.apply();
        invalidate();
    }

    final int tally(String k) { return sp.getInt(id + "." + k, 0); }
    final void count(String k) { sp.edit().putInt(id + "." + k, tally(k) + 1).apply(); }
    final boolean record(String k, int v, boolean higher) {
        int o = sp.getInt(id + "." + k, -1);
        if (o >= 0 && (higher ? v <= o : v >= o)) return false;
        sp.edit().putInt(id + "." + k, v).apply();
        return true;
    }

    /** Nach ms ausführen, wenn inzwischen kein anderes Spiel läuft. */
    final void later(long ms, Runnable r) {
        int t = token;
        postDelayed(() -> { if (t == token) { r.run(); invalidate(); } }, ms);
    }

    interface Think<T> { T run(); }
    interface Done<T> { void run(T t); }

    /** Im Hintergrund rechnen; Ergebnis frühestens nach min ms, damit man den Zug sieht. */
    final <T> void think(long min, Think<T> w, Done<T> d) {
        int t = token;
        long begin = System.currentTimeMillis();
        new Thread(() -> {
            T x = w.run();
            postDelayed(() -> { if (t == token) { d.run(x); invalidate(); } }, Math.max(0, min - (System.currentTimeMillis() - begin)));
        }, "spiel").start();
    }

    @Override protected final void onDraw(Canvas c) {
        float s = Math.min(getWidth() / 960f, getHeight() / 540f);
        c.translate((getWidth() - 960 * s) / 2, (getHeight() - 540 * s) / 2);
        c.scale(s, s);
        paint(c);
    }

    // ------------------------------------------------------------------ Zeichenhilfen

    final void box(Canvas c, float x, float y, float w, float h, float r, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawRoundRect(x, y, x + w, y + h, r, r, p);
    }

    final void frame(Canvas c, float x, float y, float w, float h, float r, float width, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawRoundRect(x, y, x + w, y + h, r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    final void disc(Canvas c, float x, float y, float r, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    final void ring(Canvas c, float x, float y, float r, float width, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Text mittig um x/y. */
    final void mid(Canvas c, String t, float x, float y, float size, int color, boolean bold) {
        font(size, color, bold);
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText(t, x, y - (tp.ascent() + tp.descent()) / 2, tp);
    }

    /** Text links an x, senkrecht mittig um y. */
    final void left(Canvas c, String t, float x, float y, float size, int color, boolean bold) {
        font(size, color, bold);
        tp.setTextAlign(Paint.Align.LEFT);
        c.drawText(t, x, y - (tp.ascent() + tp.descent()) / 2, tp);
    }

    private void font(float size, int color, boolean bold) {
        tp.setTextSize(size);
        tp.setColor(color);
        tp.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    /** Absatz mit Umbruch; Rückgabe: y darunter. */
    final float para(Canvas c, String t, float x, float y, float w, float size, int color, boolean bold) {
        if (t.isEmpty()) return y;
        font(size, color, bold);
        tp.setTextAlign(Paint.Align.LEFT);
        StaticLayout l = StaticLayout.Builder.obtain(t, 0, t.length(), tp, (int) w).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
        c.save();
        c.translate(x, y);
        l.draw(c);
        c.restore();
        return y + l.getHeight();
    }

    final void button(Canvas c, String t, float x, float y, float w, float h, boolean focus) {
        box(c, x, y, w, h, 7, focus ? Ui.ACCENT : Ui.BTN);
        mid(c, t, x + w / 2, y + h / 2, 14, focus ? Ui.ON_ACCENT : Ui.TEXT, true);
    }

    /** Überschrift, Stand und Hinweis rechts; unten die Tasten. */
    final float side(Canvas c, float x, String info, String keys) {
        float w = 940 - x;
        left(c, name, x, 34, 24, Ui.TEXT, true);
        float y = 56;
        if (levels) { left(c, "Stufe: " + GameActivity.LEVELS[level], x, y + 4, 13, Ui.MUTED, false); y += 22; }
        y = para(c, info, x, y + 4, w, 15, Ui.TEXT, false) + 10;
        if (over()) y = para(c, note + "\nOK: neues Spiel", x, y, w, 19, Ui.ACCENT, true);
        else y = para(c, note, x, y, w, 15, Ui.ACCENT, false);
        int lines = keys.split("\n").length;
        para(c, keys + "\nZurück: Menü", x, 522 - (lines + 1) * 16, w, 12, Ui.MUTED, false);
        return y + 10;
    }

    static boolean arrow(int k) { return k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT; }
    static int dx(int k) { return k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0; }
    static int dy(int k) { return k == KeyEvent.KEYCODE_DPAD_UP ? -1 : k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0; }
    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
