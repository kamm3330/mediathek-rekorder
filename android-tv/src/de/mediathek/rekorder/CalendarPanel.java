package de.mediathek.rekorder;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Ical;
import de.mediathek.rekorder.core.Sftp;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Kalender: Woche, Monat, Jahr mit Feiertagen und den Kalendern (.ics) aus Kalender.txt, z. B. Mülltonnen. */
final class CalendarPanel extends Panel {
    static final String FILE = "Kalender.txt";
    private static final long REFRESH = 6 * 3600_000L;
    private static final String[] MODES = {"Woche", "Monat", "Jahr"};
    private static final int[] COLORS = {0xFFFFA726, 0xFF66BB6A, 0xFF42A5F5, 0xFFAB47BC, 0xFF26C6DA, 0xFFEC407A, 0xFFFFEE58, 0xFF8D6E63};
    private static final Object[][] NAMED = {{"rot", 0xFFEF5350}, {"orange", 0xFFFFA726}, {"gelb", 0xFFFFEE58}, {"grün", 0xFF66BB6A}, {"türkis", 0xFF26C6DA},
            {"blau", 0xFF42A5F5}, {"lila", 0xFFAB47BC}, {"rosa", 0xFFEC407A}, {"braun", 0xFF8D6E63}, {"grau", 0xFF90A4AE}, {"schwarz", 0xFF607D8B}};

    /** Ein eingebundener Kalender. */
    private static final class Source {
        String name, address, error;
        int color;
        Ical data;
    }

    private CalendarView cal;
    private TextView head, dayHead, dayText;
    private final Button[] modes = new Button[3];
    private List<Source> sources = new ArrayList<>();
    private String where = "";
    private long loadedAt;
    private int gen, dataGen;
    private LocalDate today = LocalDate.now();

    CalendarPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Kalender"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        Button prev = small("‹", () -> step(-1));
        prev.setContentDescription("Zurück");
        top.addView(prev, Ui.lp(a, 46, 36, 0, 0, 0, 6, 0));
        Button next = small("›", () -> step(1));
        next.setContentDescription("Vor");
        top.addView(next, Ui.lp(a, 46, 36, 0, 0, 0, 6, 0));
        top.addView(small("Heute", () -> show(cal.mode(), LocalDate.now())), Ui.lp(a, -2, 36, 0, 0, 0, 14, 0));
        head = Ui.line(a, 19, Ui.TEXT, true);
        top.addView(head, Ui.lp(a, 0, -2, 1, 0, 0, 10, 0));
        for (int i = 0; i < 3; i++) {
            final int m = i;
            modes[i] = small(MODES[i], () -> show(m, cal.day()));
            top.addView(modes[i], Ui.lp(a, 82, 36, 0, 0, 0, 6, 0));
        }
        top.addView(small("Drucken", this::print), Ui.lp(a, -2, 36, 0, 8, 0, 0, 0));
        Button more = small("Kalender ▾", this::menu);
        top.addView(more, Ui.lp(a, -2, 36, 0, 8, 0, 0, 0));
        Ui.trapEnds(prev, more);
        prev.setNextFocusLeftId(View.NO_ID); // ◄ ganz links: in die Leiste
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.TOP);
        LinearLayout left = Ui.col(a);
        left.setBackground(Ui.shape(a, Ui.PANEL, 0));
        left.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8));
        cal = new CalendarView(a);
        cal.setOnClickListener(v -> open());
        cal.onMove = this::moved;
        left.addView(cal, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        body.addView(left, Ui.lp(a, 0, -1, 3.2f, 0, 0, 12, 0));
        LinearLayout right = Ui.col(a);
        right.setClipChildren(true);
        right.setBackground(Ui.shape(a, Ui.PANEL, 0));
        right.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        dayHead = Ui.text(a, "", 16, Ui.TEXT, true);
        right.addView(dayHead, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));
        dayText = Ui.text(a, "", 13.5f, Ui.TEXT, false);
        dayText.setLineSpacing(0, 1.12f);
        dayText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(dayText, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        body.addView(right, Ui.lp(a, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "◄ ► ▲ ▼: Tag wählen      OK: Jahr › Monat › Woche › Tag im Vollbild      ▲ oben hinaus: Knöpfe (‹ › blättern)      Kanal ▲▼: blättern", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        int m = Prefs.sp(a).getInt("calendarMode", CalendarView.MONTH);
        cal.set(Math.max(0, Math.min(2, m)), LocalDate.now());
        return p;
    }

    /** Seite 1: die Ansicht wie am Bildschirm, aber schwarz auf weiß; danach die Termine als Liste. */
    private void print() {
        cal.printing = true;
        android.graphics.Bitmap b = Printing.paper(cal, 1.5f, 1);
        cal.printing = false;
        LocalDate d = cal.day();
        LocalDate[] r = CalendarView.range(cal.mode(), d);
        StringBuilder t = new StringBuilder();
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EE d. MMM", Locale.GERMAN);
        for (LocalDate x = r[0]; !x.isAfter(r[1]); x = x.plusDays(1)) {
            if (cal.mode() == CalendarView.MONTH && x.getMonth() != d.getMonth()) continue;
            for (Ical.Occ o : cal.of(x)) t.append(x.format(f)).append(":  ").append(o.time != null && o.first.equals(x) ? o.time + (o.end != null ? "–" + o.end : "") + " Uhr  " : "")
                    .append(o.title.replace('\n', ' ')).append(o.place.isEmpty() ? "" : " (" + o.place.replace('\n', ' ') + ")").append('\n');
        }
        String title = "Kalender " + head.getText();
        if (b == null) return;
        // Überschrift über das Bild setzen
        int h = b.getHeight() / 14;
        android.graphics.Bitmap page = android.graphics.Bitmap.createBitmap(b.getWidth(), b.getHeight() + h, android.graphics.Bitmap.Config.ARGB_8888);
        page.eraseColor(0xFFFFFFFF);
        android.graphics.Canvas c = new android.graphics.Canvas(page);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(h * .62f);
        p.setFakeBoldText(true);
        c.drawText(head.getText().toString(), h * .3f, h * .7f, p);
        c.drawBitmap(b, 0, h, null);
        Printing.document(a, title, t.toString(), page, null, null);
    }

    private Button small(String t, Runnable r) {
        Button b = Ui.button(a, t, r);
        b.setTextSize(14);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
        return b;
    }

    @Override void shown() {
        if (!today.equals(LocalDate.now())) { // über Mitternacht offen gelassen
            today = LocalDate.now();
            cal.set(cal.mode(), today);
        }
        refresh();
        if (System.currentTimeMillis() - loadedAt > REFRESH) load();
    }

    @Override void resume() { shown(); }

    @Override void focus() { cal.requestFocus(); }

    @Override boolean back() {
        if (!cal.hasFocus()) { cal.requestFocus(); return true; }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) { step(1); return true; }
        if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) { step(-1); return true; }
        return false;
    }

    // ------------------------------------------------------------------ Ansicht

    private void step(int dir) {
        LocalDate d = cal.day();
        show(cal.mode(), cal.mode() == CalendarView.WEEK ? d.plusWeeks(dir) : cal.mode() == CalendarView.MONTH ? d.plusMonths(dir) : d.plusYears(dir));
    }

    private void show(int mode, LocalDate d) {
        if (mode != cal.mode()) Prefs.sp(a).edit().putInt("calendarMode", mode).apply();
        cal.set(mode, d);
        refresh();
    }

    /** OK im Kalender: eine Stufe genauer, in der Woche der Tag im Vollbild. */
    private void open() {
        if (cal.mode() == CalendarView.YEAR) {
            LocalDate d = cal.day(), n = LocalDate.now();
            show(CalendarView.MONTH, d.getYear() == n.getYear() && d.getMonth() == n.getMonth() ? n : d.withDayOfMonth(1));
        } else if (cal.mode() == CalendarView.MONTH) {
            show(CalendarView.WEEK, cal.day());
        } else {
            FullText.show(a, dayHead.getText().toString().replace('\n', ' '), dayText.getText().toString(), null);
        }
    }

    private LocalDate[] shownRange;

    private void moved() {
        LocalDate[] r = CalendarView.range(cal.mode(), cal.day());
        if (shownRange == null || !r[0].equals(shownRange[0]) || !r[1].equals(shownRange[1])) refresh();
        else { labels(); details(); }
    }

    private void labels() {
        LocalDate d = cal.day();
        if (cal.mode() == CalendarView.YEAR) head.setText(String.valueOf(d.getYear()));
        else if (cal.mode() == CalendarView.MONTH) head.setText(d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)));
        else {
            LocalDate[] r = CalendarView.range(CalendarView.WEEK, d);
            head.setText("KW " + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) + "/" + d.get(IsoFields.WEEK_BASED_YEAR) + " · "
                    + (r[0].getMonth() == r[1].getMonth() ? r[0].getDayOfMonth() + "." : r[0].format(SHORT)) + "–" + r[1].format(SHORT));
        }
        for (int i = 0; i < 3; i++) {
            modes[i].setText((i == cal.mode() ? "● " : "") + MODES[i]);
            modes[i].setBackground(Ui.focusBg(a, i == cal.mode() ? 0xFF3A5068 : Ui.BTN, Ui.ACCENT, 0));
        }
    }

    /** Termine des sichtbaren Zeitraums zusammenstellen (im Hintergrund, große Kalender brauchen etwas). */
    private void refresh() {
        labels();
        final LocalDate[] r = shownRange = CalendarView.range(cal.mode(), cal.day());
        final int my = ++gen;
        final List<Source> src = sources;
        final Set<String> off = hiddenNames();
        final String land = Prefs.sp(a).getString("calendarLand", "");
        final boolean feast = !off.contains("Feiertage");
        new Thread(() -> {
            Map<LocalDate, List<Ical.Occ>> m = new HashMap<>();
            if (feast) for (int y = r[0].getYear(); y <= r[1].getYear(); y++) for (Ical.Occ o : Ical.holidays(y, land)) put(m, o, r);
            for (Source s : src) {
                if (s.data == null || off.contains(s.name)) continue;
                for (Ical.Occ o : s.data.between(r[0], r[1], ZoneId.systemDefault())) {
                    o.color = s.color;
                    o.calendar = s.name;
                    put(m, o, r);
                }
            }
            // Feiertage, Ganztägiges, dann nach Uhrzeit
            for (List<Ical.Occ> l : m.values()) l.sort((x, y) -> {
                int kx = x.holiday ? 0 : x.time == null ? 1 : 2, ky = y.holiday ? 0 : y.time == null ? 1 : 2;
                return kx != ky ? kx - ky : kx == 2 && !x.time.equals(y.time) ? x.time.compareTo(y.time) : x.title.compareToIgnoreCase(y.title);
            });
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                cal.events(m);
                details();
            });
        }, "kalender").start();
    }

    private static void put(Map<LocalDate, List<Ical.Occ>> m, Ical.Occ o, LocalDate[] r) {
        LocalDate d = o.first.isBefore(r[0]) ? r[0] : o.first, end = o.last.isAfter(r[1]) ? r[1] : o.last;
        for (; !d.isAfter(end); d = d.plusDays(1)) m.computeIfAbsent(d, k -> new ArrayList<>()).add(o);
    }

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d.M.", Locale.GERMAN);

    /** Rechts: der gewählte Tag bzw. in der Jahresansicht der gewählte Monat. */
    private void details() {
        LocalDate d = cal.day();
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        if (cal.mode() == CalendarView.YEAR) {
            dayHead.setText(d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)));
            Set<Ical.Occ> seen = new HashSet<>();
            for (LocalDate x = d.withDayOfMonth(1); x.getMonth() == d.getMonth(); x = x.plusDays(1))
                for (Ical.Occ o : cal.of(x)) if (seen.add(o)) line(b, o, x.format(SHORT) + "  " + o.title);
        } else {
            long away = d.toEpochDay() - LocalDate.now().toEpochDay();
            String rel = away == 0 ? "Heute" : away == 1 ? "Morgen" : away == -1 ? "Gestern" : away > 0 ? "in " + away + " Tagen" : "vor " + -away + " Tagen";
            dayHead.setText(d.format(DateTimeFormatter.ofPattern("EEEE,\nd. MMMM yyyy", Locale.GERMAN)) + "\n" + rel + " · KW " + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            for (Ical.Occ o : cal.of(d)) {
                StringBuilder t = new StringBuilder();
                if (o.time != null) t.append(o.time).append(o.end != null ? "–" + o.end : "").append(" Uhr\n   ");
                t.append(o.title);
                if (!o.first.equals(o.last)) t.append("\n   ").append(o.first.format(SHORT)).append(" – ").append(o.last.format(SHORT));
                if (!o.place.isEmpty()) t.append("\n   ").append(o.place.replace('\n', ' '));
                if (!o.text.isEmpty()) t.append("\n   ").append(o.text.length() > 600 ? o.text.substring(0, 600) + " …" : o.text);
                if (!o.holiday) t.append("\n   (").append(o.calendar).append(")");
                line(b, o, t.toString());
            }
        }
        if (b.length() == 0) b.append("Keine Termine");
        dayText.setText(b);
    }

    private static void line(android.text.SpannableStringBuilder b, Ical.Occ o, String t) {
        if (b.length() > 0) b.append(o.holiday || t.indexOf('\n') < 0 ? "\n" : "\n\n");
        int from = b.length();
        b.append("■ ");
        b.setSpan(new android.text.style.ForegroundColorSpan(o.holiday ? 0xFFFF7B72 : o.color | 0xFF000000), from, from + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.append(t);
    }

    // ------------------------------------------------------------------ Kalender einbinden

    private Set<String> hiddenNames() { return new HashSet<>(Prefs.sp(a).getStringSet("calendarHidden", new HashSet<>())); }

    /** Kalender.txt und die Kalender darin laden; nicht erreichbare kommen aus der Kopie auf dem Gerät. */
    private void load() {
        loadedAt = System.currentTimeMillis();
        final int my = ++dataGen;
        status("Kalender werden geladen …");
        new Thread(() -> {
            UserFiles.Text t = UserFiles.read(a, FILE);
            List<Source> l = parse(t.text);
            for (Source s : l) {
                try {
                    s.data = Ical.parse(s.address.startsWith("http") ? download(s.address) : UserFiles.readExisting(a, s.address));
                } catch (Exception | OutOfMemoryError e) {
                    s.error = e instanceof Exception ? Sftp.explain(e).replace("Stream", "Kalender") : "zu groß";
                }
            }
            a.runOnUiThread(() -> {
                if (my != dataGen || !Ui.alive(a)) return;
                sources = l;
                where = t.where;
                int bad = 0;
                for (Source s : l) if (s.error != null) bad++;
                status(l.isEmpty() ? "Weitere Kalender: Kalender.txt" : l.size() + " Kalender" + (bad > 0 ? " · " + bad + " nicht lesbar (Kalender ▾)" : ""));
                refresh();
            });
        }, "kalender-laden").start();
    }

    private String download(String url) throws Exception {
        File copy = new File(a.getFilesDir(), "kalender_" + Integer.toHexString(url.hashCode()) + ".ics");
        try {
            String s = new String(Http.getBytes(url, 0, -1), StandardCharsets.UTF_8);
            if (!s.contains("BEGIN:VCALENDAR")) throw new java.io.IOException("Unter der Adresse liegt keine Kalenderdatei (.ics)");
            try (java.io.OutputStream o = new java.io.FileOutputStream(copy)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
            return s;
        } catch (Exception e) {
            if (!copy.isFile()) throw e;
            try (java.io.InputStream in = new java.io.FileInputStream(copy)) { return new String(Http.readAll(in, 32 * 1024 * 1024), StandardCharsets.UTF_8); }
        }
    }

    /** Zeilen „Name=Adresse oder Datei.ics | Farbe“. */
    private static List<Source> parse(String text) {
        List<Source> r = new ArrayList<>();
        for (String l : text.replace("\uFEFF", "").split("\r?\n")) {
            l = l.trim();
            int i = l.indexOf('=');
            if (l.startsWith("#") || l.startsWith(";") || i <= 0) continue;
            Source s = new Source();
            s.name = l.substring(0, i).trim();
            String v = l.substring(i + 1).trim();
            s.color = COLORS[r.size() % COLORS.length];
            int bar = v.lastIndexOf('|');
            if (bar >= 0) {
                String c = v.substring(bar + 1).trim().toLowerCase(Locale.GERMAN);
                v = v.substring(0, bar).trim();
                for (Object[] n : NAMED) if (n[0].equals(c)) s.color = (Integer) n[1];
                if (c.matches("#[0-9a-f]{6}")) s.color = 0xFF000000 | Integer.parseInt(c.substring(1), 16);
            }
            s.address = v.replaceFirst("(?i)^webcals?://", "https://");
            // Dateien nur aus dem Aufnahme-Ordner selbst bzw. Unterordnern
            if (s.name.isEmpty() || v.isEmpty() || !s.address.startsWith("http") && (v.contains("..") || v.startsWith("/"))) continue;
            r.add(s);
        }
        return r;
    }

    private void menu() {
        List<String> n = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        Set<String> off = hiddenNames();
        List<String> names = new ArrayList<>();
        names.add("Feiertage");
        for (Source s : sources) names.add(s.name);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            Source s = i == 0 ? null : sources.get(i - 1);
            n.add((off.contains(name) ? "☐  " : "☑  ") + name + (s == null ? "" : s.error != null ? "  –  " + s.error : "  (" + s.data.size() + " Einträge)"));
            acts.add(() -> {
                Set<String> x = hiddenNames();
                if (!x.remove(name)) x.add(name);
                Prefs.sp(a).edit().putStringSet("calendarHidden", x).apply();
                refresh();
            });
        }
        String land = Prefs.sp(a).getString("calendarLand", "");
        int cur = 0;
        String[] lands = new String[Ical.LANDS.length];
        for (int i = 0; i < lands.length; i++) { lands[i] = Ical.LANDS[i][1]; if (Ical.LANDS[i][0].equals(land)) cur = i; }
        final int sel = cur;
        n.add("Feiertage für: " + lands[sel] + " …");
        acts.add(() -> Ui.choose(a, "Feiertage für", lands, sel, i -> {
            Prefs.sp(a).edit().putString("calendarLand", Ical.LANDS[i][0]).apply();
            refresh();
        }));
        n.add("↻ Kalender neu laden");
        acts.add(this::load);
        n.add("Eigenen Kalender einbinden (Anleitung) …");
        acts.add(() -> Ui.message(a, "Kalender einbinden, z. B. Mülltonnen", "Die Datei Kalender.txt im Ordner config am PC bearbeiten, eine Zeile pro Kalender:\n\n"
                + "Mülltonnen=muell.ics | orange\nFamilie=https://…/kalender.ics | grün\n\n"
                + "Viele Städte und Entsorger bieten die Abfuhrtermine als Kalenderdatei (.ics, „iCal“) an: herunterladen und in den Ordner config kopieren "
                + "oder die Adresse eintragen. Danach „↻ Kalender neu laden“.\n\nDatei: " + where));
        Ui.menu(a, "Kalender anzeigen", n.toArray(new String[0]), i -> acts.get(i).run());
    }
}
