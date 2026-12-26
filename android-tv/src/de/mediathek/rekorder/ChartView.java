package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.KeyEvent;
import android.view.View;

import de.mediathek.rekorder.core.Quotes;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Kurs-Chart: Fläche unter der Linie (grün bei Gewinn im Zeitraum, rot bei Verlust), Preisachse rechts, Datumsachse unten,
 * Hoch/Tief markiert, letzter Kurs als Marke. Mit Fokus: Cursor mit ◄ ► (gedrückt halten = schneller), zeigt Datum, Kurs
 * und Veränderung seit Beginn des Zeitraums.
 */
final class ChartView extends View {
    static final int UP = 0xFF2ECC71, DOWN = 0xFFE74C3C;
    private Quotes.Series s;
    private int decimals = 2;
    /** Kurse mit Uhrzeit (1 Tag bis 1 Monat); day = nur ein Tag. */
    private boolean intraday, day;
    private int cursor = -1;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
            grid = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG), box = new Paint(Paint.ANTI_ALIAS_FLAG),
            boxText = new Paint(Paint.ANTI_ALIAS_FLAG), base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), area = new Path();
    private String message = "";
    /** Cursor bewegt: Anzeige oben aktualisieren (Index, -1 = kein Cursor). */
    java.util.function.IntConsumer onCursor;

    ChartView(Context c) {
        super(c);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(c, 2.2f));
        line.setStrokeJoin(Paint.Join.ROUND);
        grid.setStrokeWidth(1);
        base.setStrokeWidth(Ui.dp(c, 1));
        base.setStyle(Paint.Style.STROKE);
        base.setPathEffect(new DashPathEffect(new float[]{Ui.dp(c, 4), Ui.dp(c, 4)}, 0));
        colors(!Ui.light());
        label.setTextSize(Ui.dp(c, 11.5f));
        boxText.setColor(0xFF000000);
        boxText.setTextSize(Ui.dp(c, 12));
        boxText.setFakeBoldText(true);
    }

    /** Schrift und Linien für dunklen bzw. hellen Grund (eigenes Farbschema). */
    void colors(boolean dark) {
        ink = dark ? 0xFFFFFF : 0;
        grid.setColor(0x22000000 | ink);
        base.setColor(0x66000000 | ink);
        label.setColor(dark ? 0xFFB8C4CE : 0xFF333333);
        invalidate();
    }

    private int ink;

    void set(Quotes.Series data, int dec, int range) {
        s = data;
        decimals = dec;
        day = range == 0;
        intraday = range <= 2;
        cursor = -1;
        message = "";
        if (onCursor != null) onCursor.accept(-1);
        invalidate();
    }

    void message(String m) {
        s = null;
        message = m;
        invalidate();
    }

    Quotes.Series series() { return s; }

    int cursor() { return cursor; }

    static String num(double v, int dec) {
        return String.format(Locale.GERMAN, "%,." + dec + "f", v);
    }

    @Override protected void onFocusChanged(boolean f, int dir, android.graphics.Rect prev) {
        super.onFocusChanged(f, dir, prev);
        if (!f && cursor >= 0) { cursor = -1; if (onCursor != null) onCursor.accept(-1); }
        invalidate();
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (s == null || s.v.length < 2) return super.onKeyDown(k, e);
        int n = s.v.length;
        int step = Math.max(1, n / 80) * (e.getRepeatCount() > 8 ? 4 : e.getRepeatCount() > 2 ? 2 : 1);
        if (k == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (cursor < 0) cursor = n - 1;
            else if (cursor == 0) return false; // am Anfang: Fokus nach links (Liste)
            else cursor = Math.max(0, cursor - step);
        } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (cursor < 0) cursor = n - 1;
            else cursor = Math.min(n - 1, cursor + step);
        } else if (k == KeyEvent.KEYCODE_MOVE_HOME || k == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            cursor = 0;
        } else if (k == KeyEvent.KEYCODE_MOVE_END || k == KeyEvent.KEYCODE_CHANNEL_UP) {
            cursor = n - 1;
        } else {
            return super.onKeyDown(k, e);
        }
        if (onCursor != null) onCursor.accept(cursor);
        invalidate();
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (s == null || s.v.length < 2) {
            label.setTextAlign(Paint.Align.CENTER);
            c.drawText(message, w / 2f, h / 2f, label);
            label.setTextAlign(Paint.Align.LEFT);
            return;
        }
        int n = s.v.length;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        int iMin = 0, iMax = 0;
        for (int i = 0; i < n; i++) {
            if (s.v[i] < min) { min = s.v[i]; iMin = i; }
            if (s.v[i] > max) { max = s.v[i]; iMax = i; }
        }
        double low = min, high = max; // Achse mit Vortageskurs, damit dessen Linie sichtbar ist
        min = Math.min(min, s.base());
        max = Math.max(max, s.base());
        // „Schöne“ Achsenteilung
        double span = Math.max(max - min, Math.abs(max) * 1e-4);
        double tick = nice(span / 5);
        double lo = Math.floor((min - span * 0.06) / tick) * tick, hi = Math.ceil((max + span * 0.06) / tick) * tick;
        int tickDec = Math.max(0, Math.min(decimals, (int) Math.ceil(-Math.log10(tick)) + 0));
        float padL = Ui.dp(getContext(), 8), padT = Ui.dp(getContext(), 14), padB = Ui.dp(getContext(), 24);
        float padR = Math.max(label.measureText(num(hi, tickDec)) + Ui.dp(getContext(), 18),
                boxText.measureText(num(max, decimals)) + Ui.dp(getContext(), 16));
        float x0 = padL, x1 = w - padR, y0 = padT, y1 = h - padB;
        float cw = x1 - x0, ch = y1 - y0;

        // Raster + Preise
        label.setTextAlign(Paint.Align.LEFT);
        for (double v = lo; v <= hi + tick / 2; v += tick) {
            float y = (float) (y1 - (v - lo) / (hi - lo) * ch);
            c.drawLine(x0, y, x1, y, grid);
            c.drawText(num(v, tickDec), x1 + Ui.dp(getContext(), 8), y + label.getTextSize() / 3, label);
        }
        // Datumsachse
        int labels = Math.max(2, (int) (cw / Ui.dp(getContext(), 110)));
        SimpleDateFormat f = new SimpleDateFormat(day ? "HH:mm" : intraday ? "dd.MM." : s.t[n - 1] - s.t[0] > 200L * 86400 ? "MMM yy" : "dd.MM.", Locale.GERMAN);
        label.setTextAlign(Paint.Align.CENTER);
        for (int k = 0; k <= labels; k++) {
            int i = Math.round((n - 1) * k / (float) labels);
            float x = x0 + cw * i / (n - 1);
            c.drawLine(x, y0, x, y1, grid);
            float tx = Math.max(x0 + Ui.dp(getContext(), 22), Math.min(x1 - Ui.dp(getContext(), 22), x));
            c.drawText(f.format(new Date(s.t[i] * 1000)), tx, h - Ui.dp(getContext(), 6), label);
        }
        label.setTextAlign(Paint.Align.LEFT);

        // Linie und Fläche
        boolean up = s.v[n - 1] >= s.base();
        int col = up ? UP : DOWN;
        path.reset();
        area.reset();
        for (int i = 0; i < n; i++) {
            float x = x0 + cw * i / (n - 1);
            float y = (float) (y1 - (s.v[i] - lo) / (hi - lo) * ch);
            if (i == 0) { path.moveTo(x, y); area.moveTo(x, y1); area.lineTo(x, y); } else { path.lineTo(x, y); area.lineTo(x, y); }
        }
        area.lineTo(x1, y1);
        area.close();
        fill.setShader(new LinearGradient(0, y0, 0, y1, (col & 0xFFFFFF) | 0x66000000, col & 0xFFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(area, fill);
        // Startkurs bzw. Schlusskurs des Vortags gestrichelt
        float yStart = (float) (y1 - (s.base() - lo) / (hi - lo) * ch);
        c.drawLine(x0, yStart, x1, yStart, base);
        line.setColor(col);
        c.drawPath(path, line);

        // Hoch / Tief
        mark(c, iMax, high, lo, hi, x0, cw, y1, ch, n, true);
        mark(c, iMin, low, lo, hi, x0, cw, y1, ch, n, false);

        // Letzter Kurs als Marke an der Achse
        float yl = (float) (y1 - (s.v[n - 1] - lo) / (hi - lo) * ch);
        tag(c, num(s.v[n - 1], decimals), x1 + Ui.dp(getContext(), 2), yl, col);

        // Cursor
        if (cursor >= 0 && cursor < n) {
            float x = x0 + cw * cursor / (n - 1);
            float y = (float) (y1 - (s.v[cursor] - lo) / (hi - lo) * ch);
            Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
            cp.setColor(0xCC000000 | ink);
            cp.setStrokeWidth(Ui.dp(getContext(), 1));
            c.drawLine(x, y0, x, y1, cp);
            c.drawLine(x0, y, x1, y, cp);
            cp.setColor(Ui.ACCENT);
            c.drawCircle(x, y, Ui.dp(getContext(), 5), cp);
            double pct = (s.v[cursor] / s.base() - 1) * 100;
            String d = new SimpleDateFormat(intraday ? "EE dd.MM.yyyy HH:mm" : "EE dd.MM.yyyy", Locale.GERMAN).format(new Date(s.t[cursor] * 1000));
            String txt = d + "   " + num(s.v[cursor], decimals) + "   " + String.format(Locale.GERMAN, "%+.2f %%", pct);
            float tw = boxText.measureText(txt) + Ui.dp(getContext(), 16), th = Ui.dp(getContext(), 24);
            float bx = Math.max(x0, Math.min(x1 - tw, x - tw / 2)), by = y0 - Ui.dp(getContext(), 12);
            box.setColor(Ui.ACCENT);
            c.drawRoundRect(new RectF(bx, by, bx + tw, by + th), th / 2, th / 2, box);
            c.drawText(txt, bx + Ui.dp(getContext(), 8), by + th * 0.7f, boxText);
        } else if (isFocused()) {
            label.setTextAlign(Paint.Align.LEFT);
            c.drawText("◄ ►: Cursor   Kanal ▲▼: Anfang/Ende   OK: Vollbild", x0 + Ui.dp(getContext(), 6), y0 + Ui.dp(getContext(), 4), label);
        }
    }

    private void mark(Canvas c, int i, double v, double lo, double hi, float x0, float cw, float y1, float ch, int n, boolean top) {
        float x = x0 + cw * i / (n - 1);
        float y = (float) (y1 - (v - lo) / (hi - lo) * ch);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000 | ink);
        c.drawCircle(x, y, Ui.dp(getContext(), 3), p);
        String t = (top ? "Hoch " : "Tief ") + num(v, decimals);
        float tw = label.measureText(t);
        float tx = Math.max(x0, Math.min(x0 + cw - tw, x - tw / 2));
        float ty = top ? y - Ui.dp(getContext(), 6) : y + label.getTextSize() + Ui.dp(getContext(), 4);
        c.drawText(t, tx, ty, label);
    }

    private void tag(Canvas c, String t, float x, float y, int col) {
        float tw = boxText.measureText(t) + Ui.dp(getContext(), 10), th = Ui.dp(getContext(), 20);
        box.setColor(col);
        c.drawRoundRect(new RectF(x, y - th / 2, x + tw, y + th / 2), Ui.dp(getContext(), 4), Ui.dp(getContext(), 4), box);
        c.drawText(t, x + Ui.dp(getContext(), 5), y + th * 0.3f, boxText);
    }

    private static double nice(double raw) {
        double e = Math.pow(10, Math.floor(Math.log10(raw)));
        double m = raw / e;
        return (m < 1.5 ? 1 : m < 3 ? 2 : m < 7 ? 5 : 10) * e;
    }
}
