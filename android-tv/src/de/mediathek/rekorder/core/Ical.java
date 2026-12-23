package de.mediathek.rekorder.core;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Kalenderdateien (iCalendar, .ics) mit Serienterminen und die deutschen Feiertage. Reines Java, am PC testbar. */
public final class Ical {
    /** Ein Termin an konkreten Tagen; last = letzter Tag (einschließlich). time null = ganztägig. */
    public static final class Occ {
        public LocalDate first, last;
        public LocalTime time, end;
        public String title = "", place = "", text = "", calendar = "";
        public int color;
        public boolean holiday;
    }

    private static final class Event {
        String uid = "", title = "", place = "", text = "";
        LocalDateTime start;
        boolean allDay;
        /** Zeitzone des Beginns; null = Ortszeit. */
        ZoneId zone;
        Duration length = Duration.ZERO;
        Map<String, String> rule;
        final Set<LocalDateTime> skip = new HashSet<>();
        final List<LocalDateTime> extra = new ArrayList<>();
        LocalDateTime recurrence;
    }

    private final List<Event> events = new ArrayList<>();
    private static final int MAX_STEPS = 60000;

    private Ical() {}

    public int size() { return events.size(); }

    public static Ical parse(String text) throws java.io.IOException {
        if (!text.contains("BEGIN:VCALENDAR")) throw new java.io.IOException("Das ist keine Kalenderdatei (.ics)");
        Ical c = new Ical();
        Event e = null;
        LocalDateTime end = null;
        boolean cancelled = false;
        int nested = 0;
        // Fortgesetzte Zeilen beginnen mit Leerzeichen oder Tab
        for (String l : text.replaceAll("\r?\n[ \t]", "").split("\r?\n")) {
            int colon = colon(l);
            if (colon < 0) continue;
            String[] head = l.substring(0, colon).split(";");
            String name = head[0].toUpperCase(Locale.ROOT), v = l.substring(colon + 1).trim();
            if (name.equals("BEGIN")) {
                if (v.equalsIgnoreCase("VEVENT")) { e = new Event(); end = null; cancelled = false; nested = 0; }
                else if (e != null) nested++; // z. B. VALARM
                continue;
            }
            if (e == null) continue;
            if (name.equals("END")) {
                if (!v.equalsIgnoreCase("VEVENT")) { nested--; continue; }
                if (e.start != null && (!cancelled || e.recurrence != null)) {
                    if (end != null && end.isAfter(e.start)) e.length = Duration.between(e.start, end);
                    else if (e.allDay && e.length.isZero()) e.length = Duration.ofDays(1);
                    if (cancelled) e.title = null; // abgesagter Einzeltermin einer Serie
                    c.events.add(e);
                }
                e = null;
                continue;
            }
            if (nested > 0) continue;
            String tz = "";
            for (int i = 1; i < head.length; i++) if (head[i].toUpperCase(Locale.ROOT).startsWith("TZID=")) tz = head[i].substring(5).replace("\"", "");
            try {
                switch (name) {
                    case "UID": e.uid = v; break;
                    case "SUMMARY": e.title = unescape(v); break;
                    case "LOCATION": e.place = unescape(v); break;
                    case "DESCRIPTION": e.text = unescape(v); break;
                    case "STATUS": cancelled = v.equalsIgnoreCase("CANCELLED"); break;
                    case "DTSTART":
                        e.allDay = v.length() == 8;
                        e.zone = v.endsWith("Z") ? ZoneOffset.UTC : e.allDay ? null : zone(tz);
                        e.start = time(v);
                        break;
                    case "DTEND": {
                        LocalDateTime t = time(v);
                        ZoneId z = v.endsWith("Z") ? ZoneOffset.UTC : v.length() == 8 ? null : zone(tz);
                        end = z != null && e.zone != null && !z.equals(e.zone) ? t.atZone(z).withZoneSameInstant(e.zone).toLocalDateTime() : t;
                        break;
                    }
                    case "DURATION": e.length = duration(v); break;
                    case "RRULE": {
                        e.rule = new HashMap<>();
                        for (String p : v.toUpperCase(Locale.ROOT).split(";")) {
                            int i = p.indexOf('=');
                            if (i > 0) e.rule.put(p.substring(0, i), p.substring(i + 1));
                        }
                        break;
                    }
                    case "EXDATE": for (String x : v.split(",")) e.skip.add(inZone(x.trim(), tz, e)); break;
                    case "RDATE": for (String x : v.split(",")) if (!x.contains("/")) e.extra.add(inZone(x.trim(), tz, e)); break;
                    case "RECURRENCE-ID": e.recurrence = inZone(v, tz, e); break;
                    default: break;
                }
            } catch (RuntimeException ignored) { /* eine kaputte Zeile verwirft nicht den ganzen Kalender */ }
        }
        // Einzeln geänderte Termine ersetzen den Termin der Serie
        Map<String, Event> masters = new HashMap<>();
        for (Event x : c.events) if (x.rule != null && x.recurrence == null) masters.put(x.uid, x);
        for (Event x : c.events) if (x.recurrence != null && masters.containsKey(x.uid)) masters.get(x.uid).skip.add(x.recurrence);
        c.events.removeIf(x -> x.title == null);
        return c;
    }

    /** Doppelpunkt außerhalb von Anführungszeichen. */
    private static int colon(String l) {
        boolean q = false;
        for (int i = 0; i < l.length(); i++) {
            char ch = l.charAt(i);
            if (ch == '"') q = !q;
            else if (ch == ':' && !q) return i;
        }
        return -1;
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'n' || n == 'N' ? '\n' : n);
            } else b.append(ch);
        }
        return b.toString().trim();
    }

    private static ZoneId zone(String id) {
        if (id.isEmpty()) return null;
        try { return ZoneId.of(id); } catch (RuntimeException e) {
            return ZoneId.of("Europe/Berlin"); // eigene Namen, z. B. „W. Europe Standard Time“ aus Outlook
        }
    }

    private static LocalDateTime time(String v) {
        if (v.length() == 8) return LocalDate.parse(v, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay();
        return LocalDateTime.parse(v.substring(0, 15), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"));
    }

    /** Zeitangabe in die Zeitzone des Terminbeginns umrechnen (EXDATE steht oft in UTC). */
    private static LocalDateTime inZone(String v, String tz, Event e) {
        LocalDateTime t = time(v);
        ZoneId from = v.endsWith("Z") ? ZoneOffset.UTC : v.length() == 8 ? null : zone(tz);
        return from == null || e.zone == null || from.equals(e.zone) ? t : t.atZone(from).withZoneSameInstant(e.zone).toLocalDateTime();
    }

    private static Duration duration(String v) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\+?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?").matcher(v);
        if (!m.matches()) return Duration.ZERO;
        long[] f = {7 * 86400, 86400, 3600, 60, 1};
        long s = 0;
        for (int i = 0; i < 5; i++) if (m.group(i + 1) != null) s += f[i] * Long.parseLong(m.group(i + 1));
        return Duration.ofSeconds(s);
    }

    // ------------------------------------------------------------------ Termine eines Zeitraums

    /** Alle Termine, die einen der Tage from … to berühren (Ortszeit here). */
    public List<Occ> between(LocalDate from, LocalDate to, ZoneId here) {
        List<Occ> r = new ArrayList<>();
        for (Event e : events) {
            // Ein Tag Reserve für Zeitzonen, dazu die Dauer des Termins
            LocalDateTime a = from.atStartOfDay().minusDays(1).minus(e.length), b = to.plusDays(2).atStartOfDay();
            Set<LocalDateTime> starts = new TreeSet<>();
            starts.add(e.start); // zählt immer, auch wenn er nicht zur Serienregel passt
            if (e.rule != null) expand(e, a, b, starts);
            starts.addAll(e.extra);
            for (LocalDateTime s : starts) {
                if (e.skip.contains(s) || s.isBefore(a) || s.isAfter(b)) continue;
                Occ o = new Occ();
                LocalDateTime st = s, en = s.plus(e.length);
                if (e.zone != null) {
                    st = s.atZone(e.zone).withZoneSameInstant(here).toLocalDateTime();
                    en = st.plus(e.length);
                }
                o.first = st.toLocalDate();
                // Ende genau um Mitternacht zählt nicht mehr zum nächsten Tag
                LocalDate lastDay = en.toLocalTime().equals(LocalTime.MIDNIGHT) ? en.toLocalDate().minusDays(1) : en.toLocalDate();
                o.last = lastDay.isBefore(o.first) ? o.first : lastDay;
                if (!e.allDay) {
                    o.time = st.toLocalTime();
                    if (!e.length.isZero()) o.end = en.toLocalTime();
                }
                if (o.last.isBefore(from) || o.first.isAfter(to)) continue;
                o.title = e.title.isEmpty() ? "(ohne Titel)" : e.title;
                o.place = e.place;
                o.text = e.text;
                r.add(o);
            }
        }
        return r;
    }

    private static int num(Map<String, String> m, String k, int d) {
        try { return Integer.parseInt(m.getOrDefault(k, "")); } catch (NumberFormatException e) { return d; }
    }

    private static List<Integer> nums(Map<String, String> m, String k) {
        List<Integer> r = new ArrayList<>();
        for (String s : m.getOrDefault(k, "").split(",")) try { r.add(Integer.parseInt(s.trim())); } catch (NumberFormatException ignored) { }
        return r;
    }

    private static final List<String> DAYS = java.util.Arrays.asList("MO", "TU", "WE", "TH", "FR", "SA", "SU");

    private static void expand(Event e, LocalDateTime from, LocalDateTime to, Set<LocalDateTime> out) {
        Map<String, String> m = e.rule;
        String freq = m.getOrDefault("FREQ", "");
        int step = Math.max(1, num(m, "INTERVAL", 1)), count = num(m, "COUNT", -1);
        LocalDateTime until = null;
        String u = m.getOrDefault("UNTIL", "");
        if (!u.isEmpty()) {
            LocalDateTime t = time(u);
            until = u.length() == 8 ? t.plusDays(1).minusSeconds(1)
                    : u.endsWith("Z") && e.zone != null ? t.atZone(ZoneOffset.UTC).withZoneSameInstant(e.zone).toLocalDateTime() : t;
        }
        List<Integer> months = nums(m, "BYMONTH"), monthDays = nums(m, "BYMONTHDAY"), setPos = nums(m, "BYSETPOS");
        // BYDAY: {Ordnungszahl (0 = jede), Wochentag 0–6}
        List<int[]> days = new ArrayList<>();
        for (String s : m.getOrDefault("BYDAY", "").split(",")) {
            s = s.trim();
            if (s.length() < 2) continue;
            int d = DAYS.indexOf(s.substring(s.length() - 2));
            String n = s.substring(0, s.length() - 2).replace("+", "");
            if (d >= 0) days.add(new int[]{n.isEmpty() ? 0 : Integer.parseInt(n), d});
        }
        LocalDate first = e.start.toLocalDate();
        LocalTime at = e.start.toLocalTime();
        int n = 0;
        long i0 = 0;
        if (count < 0) { // weit zurückliegender Beginn: vergangene Perioden überspringen
            long gap = java.time.temporal.ChronoUnit.DAYS.between(first, from.toLocalDate());
            int per = freq.equals("DAILY") ? 1 : freq.equals("WEEKLY") ? 7 : freq.equals("MONTHLY") ? 31 : 366;
            i0 = Math.max(0, gap / per / step - 2);
        }
        for (long i = i0; i < i0 + MAX_STEPS; i++) {
            TreeSet<LocalDate> set = new TreeSet<>();
            LocalDate p; // Beginn der Periode
            switch (freq) {
                case "DAILY":
                    p = first.plusDays(i * step);
                    if ((months.isEmpty() || months.contains(p.getMonthValue())) && (days.isEmpty() || hasDay(days, p))
                            && (monthDays.isEmpty() || monthDays.contains(p.getDayOfMonth()))) set.add(p);
                    break;
                case "WEEKLY":
                    p = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(i * step);
                    if (days.isEmpty()) set.add(p.plusDays(first.getDayOfWeek().getValue() - 1));
                    for (int[] d : days) set.add(p.plusDays(d[1]));
                    if (!months.isEmpty()) set.removeIf(x -> !months.contains(x.getMonthValue()));
                    break;
                case "MONTHLY":
                    p = first.withDayOfMonth(1).plusMonths(i * step);
                    if (months.isEmpty() || months.contains(p.getMonthValue())) inMonth(set, p, days, monthDays, first.getDayOfMonth());
                    break;
                case "YEARLY":
                    p = first.withDayOfMonth(1).withMonth(1).plusYears(i * step);
                    if (months.isEmpty() && monthDays.isEmpty() && !days.isEmpty()) inYear(set, p, days);
                    else if (months.isEmpty()) inMonth(set, p.withMonth(first.getMonthValue()), days, monthDays, first.getDayOfMonth());
                    else for (int mo : months) if (mo >= 1 && mo <= 12) inMonth(set, p.withMonth(mo), days, monthDays, first.getDayOfMonth());
                    break;
                default: // unbekannte Regel: nur der erste Termin
                    out.add(e.start);
                    return;
            }
            if (!setPos.isEmpty() && !set.isEmpty()) {
                List<LocalDate> all = new ArrayList<>(set);
                set.clear();
                for (int k : setPos) {
                    int x = k > 0 ? k - 1 : all.size() + k;
                    if (x >= 0 && x < all.size()) set.add(all.get(x));
                }
            }
            for (LocalDate d : set) {
                LocalDateTime t = d.atTime(at);
                if (t.isBefore(e.start)) continue;
                if (until != null && t.isAfter(until)) return;
                if (count >= 0 && ++n > count) return;
                if (t.isAfter(to)) return;
                if (!t.isBefore(from)) out.add(t);
            }
            if (p.atStartOfDay().isAfter(to)) return;
        }
    }

    private static boolean hasDay(List<int[]> days, LocalDate d) {
        for (int[] x : days) if (x[1] == d.getDayOfWeek().getValue() - 1) return true;
        return false;
    }

    private static void inMonth(Set<LocalDate> set, LocalDate p, List<int[]> days, List<Integer> monthDays, int day) {
        int len = p.lengthOfMonth();
        if (!monthDays.isEmpty()) {
            for (int d : monthDays) {
                int x = d > 0 ? d : len + 1 + d;
                if (x >= 1 && x <= len && (days.isEmpty() || hasDay(days, p.withDayOfMonth(x)))) set.add(p.withDayOfMonth(x));
            }
        } else if (!days.isEmpty()) {
            for (int[] d : days) {
                DayOfWeek w = DayOfWeek.of(d[1] + 1);
                if (d[0] == 0) for (LocalDate x = p.with(TemporalAdjusters.nextOrSame(w)); x.getMonth() == p.getMonth(); x = x.plusWeeks(1)) set.add(x);
                else {
                    LocalDate x = p.with(TemporalAdjusters.dayOfWeekInMonth(d[0], w));
                    if (x.getMonth() == p.getMonth() && x.getYear() == p.getYear()) set.add(x);
                }
            }
        } else if (day <= len) {
            set.add(p.withDayOfMonth(day)); // 31. gibt es nicht in jedem Monat, 29.2. nicht in jedem Jahr
        }
    }

    private static void inYear(Set<LocalDate> set, LocalDate p, List<int[]> days) {
        for (int[] d : days) {
            DayOfWeek w = DayOfWeek.of(d[1] + 1);
            LocalDate a = p.with(TemporalAdjusters.nextOrSame(w)), z = p.with(TemporalAdjusters.lastDayOfYear()).with(TemporalAdjusters.previousOrSame(w));
            if (d[0] == 0) for (LocalDate x = a; !x.isAfter(z); x = x.plusWeeks(1)) set.add(x);
            else {
                LocalDate x = d[0] > 0 ? a.plusWeeks(d[0] - 1) : z.minusWeeks(-d[0] - 1);
                if (x.getYear() == p.getYear()) set.add(x);
            }
        }
    }

    // ------------------------------------------------------------------ Feiertage

    /** Kürzel und Namen der Bundesländer; der erste Eintrag zeigt nur bundesweite Feiertage. */
    public static final String[][] LANDS = {{"", "nur bundesweite"}, {"BW", "Baden-Württemberg"}, {"BY", "Bayern"}, {"BE", "Berlin"},
            {"BB", "Brandenburg"}, {"HB", "Bremen"}, {"HH", "Hamburg"}, {"HE", "Hessen"}, {"MV", "Mecklenburg-Vorpommern"},
            {"NI", "Niedersachsen"}, {"NW", "Nordrhein-Westfalen"}, {"RP", "Rheinland-Pfalz"}, {"SL", "Saarland"}, {"SN", "Sachsen"},
            {"ST", "Sachsen-Anhalt"}, {"SH", "Schleswig-Holstein"}, {"TH", "Thüringen"}};

    public static LocalDate easter(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = (a + 11 * h + 22 * l) / 451;
        return LocalDate.of(y, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1);
    }

    /** Gesetzliche Feiertage eines Jahres (in ganz oder überwiegend dem Bundesland). */
    public static List<Occ> holidays(int y, String land) {
        List<Occ> r = new ArrayList<>();
        LocalDate o = easter(y);
        add(r, LocalDate.of(y, 1, 1), "Neujahr");
        if (in(land, "BW BY ST")) add(r, LocalDate.of(y, 1, 6), "Heilige Drei Könige");
        if (in(land, "BE") && y >= 2019 || in(land, "MV") && y >= 2023) add(r, LocalDate.of(y, 3, 8), "Internationaler Frauentag");
        add(r, o.minusDays(2), "Karfreitag");
        if (in(land, "BB")) add(r, o, "Ostersonntag");
        add(r, o.plusDays(1), "Ostermontag");
        add(r, LocalDate.of(y, 5, 1), "Tag der Arbeit");
        add(r, o.plusDays(39), "Christi Himmelfahrt");
        if (in(land, "BB")) add(r, o.plusDays(49), "Pfingstsonntag");
        add(r, o.plusDays(50), "Pfingstmontag");
        if (in(land, "BW BY HE NW RP SL")) add(r, o.plusDays(60), "Fronleichnam");
        if (in(land, "BE") && y == 2025) add(r, LocalDate.of(y, 5, 8), "80. Jahrestag der Befreiung");
        if (in(land, "BE") && y == 2028) add(r, LocalDate.of(y, 6, 17), "75. Jahrestag des Volksaufstands");
        if (in(land, "SL BY")) add(r, LocalDate.of(y, 8, 15), "Mariä Himmelfahrt");
        if (in(land, "TH") && y >= 2019) add(r, LocalDate.of(y, 9, 20), "Weltkindertag");
        add(r, LocalDate.of(y, 10, 3), "Tag der Deutschen Einheit");
        if (in(land, "BB MV SN ST TH") || in(land, "HB HH NI SH") && y >= 2018 || y == 2017) add(r, LocalDate.of(y, 10, 31), "Reformationstag");
        if (in(land, "BW BY NW RP SL")) add(r, LocalDate.of(y, 11, 1), "Allerheiligen");
        if (in(land, "SN")) add(r, LocalDate.of(y, 11, 23).with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY)), "Buß- und Bettag");
        add(r, LocalDate.of(y, 12, 25), "1. Weihnachtstag");
        add(r, LocalDate.of(y, 12, 26), "2. Weihnachtstag");
        return r;
    }

    private static boolean in(String land, String list) { return !land.isEmpty() && list.contains(land); }

    private static void add(List<Occ> r, LocalDate d, String name) {
        Occ o = new Occ();
        o.first = o.last = d;
        o.title = name;
        o.calendar = "Feiertage";
        o.holiday = true;
        r.add(o);
    }
}
