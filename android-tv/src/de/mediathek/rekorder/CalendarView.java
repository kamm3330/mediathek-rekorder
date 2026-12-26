package de.mediathek.rekorder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import de.mediathek.rekorder.core.Ical;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Selbst gezeichneter Kalender im Stil der Charts: Woche (Spalten mit Terminen), Monat (Raster mit Kalenderwochen) und
 * Jahr (zwölf kleine Monate). Der gewählte Tag bzw. Monat wird mit dem Steuerkreuz bewegt.
 */
final class CalendarView extends View {
    static final int WEEK = 0, MONTH = 1, YEAR = 2;
    private static final int HOLIDAY = 0xFFFF7B72, SUNDAY = 0xFFE79A94;
    static final DateTimeFormatter MONTH_NAME = DateTimeFormatter.ofPattern("MMMM", Locale.GERMAN);
    private static final String[] DAYS = {"Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"};

    private int mode = MONTH;
    private LocalDate day = LocalDate.now();
    private Map<LocalDate, List<Ical.Occ>> events = new HashMap<>();
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    /** Gewählter Tag geändert (evtl. in einem anderen Zeitraum). */
    Runnable onMove;

    CalendarView(Context c) {
        super(c);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        line.setStyle(Paint.Style.STROKE);
    }

    /** Beim Zeichnen fürs Drucken: ohne Rahmen um den gewählten Tag. */
    boolean printing;

    int mode() { return mode; }

    LocalDate day() { return day; }

    void set(int m, LocalDate d) {
        mode = m;
        day = d;
        invalidate();
    }

    void events(Map<LocalDate, List<Ical.Occ>> e) {
        events = e;
        invalidate();
    }

    List<Ical.Occ> of(LocalDate d) {
        List<Ical.Occ> l = events.get(d);
        return l == null ? Collections.emptyList() : l;
    }

    /** Erster und letzter Tag, der gezeichnet wird. */
    static LocalDate[] range(int mode, LocalDate d) {
        if (mode == YEAR) return new LocalDate[]{d.with(TemporalAdjusters.firstDayOfYear()), d.with(TemporalAdjusters.lastDayOfYear())};
        LocalDate a = (mode == MONTH ? d.withDayOfMonth(1) : d).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        if (mode == WEEK) return new LocalDate[]{a, a.plusDays(6)};
        return new LocalDate[]{a, d.with(TemporalAdjusters.lastDayOfMonth()).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))};
    }

    // ------------------------------------------------------------------ Tasten

    private boolean move(LocalDate d) {
        day = d;
        invalidate();
        if (onMove != null) onMove.run();
        return true;
    }

    /** Am linken und oberen Rand false: Fokus geht in die Leiste bzw. zu den Knöpfen. */
    @Override public boolean onKeyDown(int k, KeyEvent e) {
        boolean monday = day.getDayOfWeek() == DayOfWeek.MONDAY;
        int mo = day.getMonthValue() - 1;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (mode == YEAR) return mo % 4 > 0 && move(day.minusMonths(1));
                return !monday && move(day.minusDays(1));
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return move(mode == YEAR ? day.plusMonths(1) : day.plusDays(1));
            case KeyEvent.KEYCODE_DPAD_UP:
                if (mode == YEAR) return mo >= 4 && move(day.minusMonths(4));
                return mode == MONTH && day.minusDays(7).isAfter(range(MONTH, day)[0].minusDays(1)) && move(day.minusDays(7));
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return move(mode == YEAR ? day.plusMonths(4) : day.plusDays(7));
            default: return super.onKeyDown(k, e);
        }
    }

    @Override protected void onFocusChanged(boolean f, int dir, android.graphics.Rect prev) {
        super.onFocusChanged(f, dir, prev);
        invalidate();
    }

    // ------------------------------------------------------------------ Zeichnen

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private float sp(float v) { return v * getResources().getDisplayMetrics().scaledDensity; }

    private void draw(Canvas c, String s, float x, float y, float size, int color, boolean bold, Paint.Align align) {
        text.setTextSize(sp(size));
        text.setColor(color);
        text.setFakeBoldText(bold);
        text.setTextAlign(align);
        c.drawText(s, x, y, text);
    }

    private String fit(String s, float size, boolean bold, float w) {
        text.setTextSize(sp(size));
        text.setFakeBoldText(bold);
        return TextUtils.ellipsize(s.replace('\n', ' '), text, Math.max(0, w), TextUtils.TruncateAt.END).toString();
    }

    private void box(Canvas c, float x, float y, float x2, float y2, float radius, int color) {
        fill.setShader(null);
        fill.setColor(color);
        r.set(x, y, x2, y2);
        c.drawRoundRect(r, radius, radius, fill);
    }

    private void frame(Canvas c, float x, float y, float x2, float y2, float radius, int color, float w) {
        line.setColor(color);
        line.setStrokeWidth(w);
        r.set(x + w / 2, y + w / 2, x2 - w / 2, y2 - w / 2);
        c.drawRoundRect(r, radius, radius, line);
    }

    private boolean holiday(LocalDate d) {
        for (Ical.Occ o : of(d)) if (o.holiday) return true;
        return false;
    }

    private int dayColor(LocalDate d, boolean dim) {
        int col = holiday(d) ? HOLIDAY : d.getDayOfWeek() == DayOfWeek.SUNDAY ? SUNDAY : Ui.TEXT;
        return dim ? (col & 0xFFFFFF) | 0x55000000 : col;
    }

    @Override protected void onDraw(Canvas c) {
        if (mode == YEAR) year(c); else if (mode == WEEK) week(c); else month(c);
    }

    /** Tageszahl; heute als gefüllter Kreis in der Akzentfarbe. */
    private void number(Canvas c, LocalDate d, float cx, float cy, float size, boolean dim) {
        boolean today = d.equals(LocalDate.now());
        if (today) {
            fill.setShader(null);
            fill.setColor(Ui.ACCENT);
            c.drawCircle(cx, cy - sp(size) * 0.36f, sp(size) * 0.92f, fill);
        }
        draw(c, String.valueOf(d.getDayOfMonth()), cx, cy, size, today ? Ui.ON_ACCENT : dayColor(d, dim), true, Paint.Align.CENTER);
    }

    private void cursor(Canvas c, float x, float y, float x2, float y2) {
        if (printing) return;
        if (isFocused()) box(c, x, y, x2, y2, dp(6), (Ui.ACCENT & 0xFFFFFF) | 0x30000000);
        frame(c, x, y, x2, y2, dp(6), isFocused() ? Ui.ACCENT : 0x77FFFFFF, dp(isFocused() ? 2.5f : 1.2f));
    }

    private void month(Canvas c) {
        LocalDate[] rg = range(MONTH, day);
        int rows = (int) ((rg[1].toEpochDay() - rg[0].toEpochDay() + 1) / 7);
        float kw = dp(30), top = sp(22), w = (getWidth() - kw) / 7f, h = (getHeight() - top) / rows, chip = sp(15.5f);
        for (int i = 0; i < 7; i++) draw(c, DAYS[i], kw + w * (i + 0.5f), sp(14), 13, i == 6 ? SUNDAY : Ui.MUTED, true, Paint.Align.CENTER);
        line.setColor(0x22FFFFFF);
        line.setStrokeWidth(1);
        for (int row = 0; row < rows; row++) {
            float y = top + row * h;
            LocalDate mo = rg[0].plusDays(row * 7L);
            draw(c, String.valueOf(mo.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)), kw / 2 - dp(2), y + h / 2 + sp(4), 11, Ui.MUTED, false, Paint.Align.CENTER);
            for (int i = 0; i < 7; i++) {
                LocalDate d = mo.plusDays(i);
                float x = kw + i * w, g = dp(2);
                boolean dim = d.getMonthValue() != day.getMonthValue();
                box(c, x + g, y + g, x + w - g, y + h - g, dp(6), dim ? 0x08FFFFFF : i >= 5 ? 0x1CFFFFFF : 0x12FFFFFF);
                number(c, d, x + dp(18), y + g + sp(19), 14.5f, dim);
                // Feiertag neben der Zahl, übrige Termine als farbige Streifen
                float ty = y + g + sp(27);
                List<Ical.Occ> l = of(d);
                int room = Math.max(1, (int) ((y + h - g - ty) / chip)), n = 0, plain = 0;
                for (Ical.Occ o : l) if (!o.holiday) plain++;
                for (Ical.Occ o : l) {
                    if (o.holiday) {
                        draw(c, fit(o.title, 10, false, w - dp(40)), x + dp(34), y + g + sp(18), 10, dim ? 0x55FF7B72 : HOLIDAY, false, Paint.Align.LEFT);
                        continue;
                    }
                    if (n == room - 1 && plain > room) {
                        draw(c, "+" + (plain - n) + " weitere", x + dp(8), ty + n * chip + sp(10.5f), 10, Ui.MUTED, false, Paint.Align.LEFT);
                        break;
                    }
                    float cy = ty + n * chip;
                    int a = dim ? 0x40000000 : 0xFF000000;
                    box(c, x + dp(5), cy, x + w - dp(5), cy + chip - dp(2), dp(3), (o.color & 0xFFFFFF) | (dim ? 0x22000000 : 0x55000000));
                    box(c, x + dp(5), cy, x + dp(8), cy + chip - dp(2), dp(1.5f), (o.color & 0xFFFFFF) | a);
                    draw(c, fit((o.time != null && o.first.equals(d) ? o.time + " " : "") + o.title, 10.5f, false, w - dp(18)), x + dp(11), cy + sp(10.8f), 10.5f,
                            dim ? 0x77FFFFFF : 0xFFFFFFFF, false, Paint.Align.LEFT);
                    n++;
                }
                if (d.equals(day)) cursor(c, x + g, y + g, x + w - g, y + h - g);
            }
        }
    }

    private void week(Canvas c) {
        LocalDate mo = range(WEEK, day)[0];
        float w = getWidth() / 7f, h = getHeight(), g = dp(3), top = sp(62);
        for (int i = 0; i < 7; i++) {
            LocalDate d = mo.plusDays(i);
            float x = i * w;
            box(c, x + g, g, x + w - g, h - g, dp(8), i >= 5 ? 0x1CFFFFFF : 0x12FFFFFF);
            draw(c, DAYS[i], x + w / 2, sp(17), 13, i == 6 ? SUNDAY : Ui.MUTED, true, Paint.Align.CENTER);
            number(c, d, x + w / 2, sp(46), 19, false);
            float y = top;
            List<Ical.Occ> l = of(d);
            for (int k = 0; k < l.size(); k++) {
                Ical.Occ o = l.get(k);
                String when = o.time == null || !o.first.equals(d) ? "" : o.time + (o.end != null && o.last.equals(o.first) ? "–" + o.end : "");
                int col = o.holiday ? HOLIDAY : o.color;
                float card = sp(when.isEmpty() ? 36 : 49);
                boolean lastFits = y + card <= h - g - dp(4), more = k < l.size() - 1 && y + 2 * card > h - g - sp(14);
                if (!lastFits || more && k < l.size() - 1 && y + card > h - g - sp(18)) {
                    draw(c, "+" + (l.size() - k) + " weitere", x + dp(10), Math.min(y + sp(12), h - g - dp(5)), 11, Ui.MUTED, false, Paint.Align.LEFT);
                    break;
                }
                box(c, x + dp(7), y, x + w - dp(7), y + card - dp(4), dp(4), (col & 0xFFFFFF) | 0x50000000);
                box(c, x + dp(7), y, x + dp(10.5f), y + card - dp(4), dp(2), col | 0xFF000000);
                float ty = y + sp(13);
                if (!when.isEmpty()) {
                    text.setTextSize(sp(11));
                    text.setFakeBoldText(false);
                    if (text.measureText(when) > w - dp(24)) when = String.valueOf(o.time); // schmale Spalte: nur der Beginn
                    draw(c, when, x + dp(15), ty, 11, 0xDDFFFFFF, false, Paint.Align.LEFT);
                    ty += sp(13.5f);
                }
                String[] t = wrap(o.title, 12, w - dp(26));
                draw(c, t[0], x + dp(15), ty, 12, 0xFFFFFFFF, true, Paint.Align.LEFT);
                if (!t[1].isEmpty()) draw(c, t[1], x + dp(15), ty + sp(14), 12, 0xFFFFFFFF, true, Paint.Align.LEFT);
                y += card;
            }
            if (d.equals(day)) cursor(c, x + g, g, x + w - g, h - g);
        }
    }

    /** Auf zwei Zeilen verteilen, möglichst an einem Leerzeichen. */
    private String[] wrap(String s, float size, float w) {
        s = s.replace('\n', ' ');
        text.setTextSize(sp(size));
        text.setFakeBoldText(true);
        int n = text.breakText(s, true, w, null);
        if (n >= s.length()) return new String[]{s, ""};
        int at = s.lastIndexOf(' ', n);
        if (at >= n / 3) return new String[]{s.substring(0, at), fit(s.substring(at).trim(), size, true, w)};
        at = Math.max(1, n - 1); // langes Wort: mit Bindestrich trennen
        return new String[]{s.substring(0, at) + "-", fit(s.substring(at), size, true, w)};
    }

    private void year(Canvas c) {
        float w = getWidth() / 4f, h = getHeight() / 3f, g = dp(4);
        LocalDate now = LocalDate.now();
        for (int m = 0; m < 12; m++) {
            LocalDate first = LocalDate.of(day.getYear(), m + 1, 1);
            float x = (m % 4) * w, y = (m / 4) * h;
            boolean thisMonth = first.getYear() == now.getYear() && m + 1 == now.getMonthValue();
            box(c, x + g, y + g, x + w - g, y + h - g, dp(8), 0x12FFFFFF);
            draw(c, first.format(MONTH_NAME), x + dp(12), y + g + sp(16), 13.5f, thisMonth ? Ui.ACCENT : Ui.TEXT, true, Paint.Align.LEFT);
            float x0 = x + dp(8), cw = (w - dp(16)) / 7, y0 = y + g + sp(20), ch = (h - 2 * g - sp(22)) / 7;
            float size = Math.min(11.5f, ch / sp(1) * 0.8f);
            for (int i = 0; i < 7; i++) draw(c, DAYS[i], x0 + cw * (i + 0.5f), y0 + ch * 0.75f, size * 0.85f, i == 6 ? SUNDAY : Ui.MUTED, false, Paint.Align.CENTER);
            int off = first.getDayOfWeek().getValue() - 1;
            for (int k = 0; k < first.lengthOfMonth(); k++) {
                LocalDate d = first.plusDays(k);
                float cx = x0 + cw * ((off + k) % 7 + 0.5f), cy = y0 + ch * ((off + k) / 7 + 1.75f);
                // Termine: Tag in der Farbe des Kalenders hinterlegt
                int mark = 0;
                for (Ical.Occ o : of(d)) if (!o.holiday) { mark = o.color; break; }
                if (mark != 0) box(c, cx - cw * 0.42f, cy - ch * 0.72f, cx + cw * 0.42f, cy + ch * 0.2f, dp(3), (mark & 0xFFFFFF) | 0x88000000);
                if (d.equals(now)) box(c, cx - cw * 0.42f, cy - ch * 0.72f, cx + cw * 0.42f, cy + ch * 0.2f, dp(3), Ui.ACCENT);
                draw(c, String.valueOf(k + 1), cx, cy, size, d.equals(now) ? Ui.ON_ACCENT : dayColor(d, false), holiday(d) || d.equals(now), Paint.Align.CENTER);
            }
            if (m + 1 == day.getMonthValue()) cursor(c, x + g, y + g, x + w - g, y + h - g);
        }
    }
}
