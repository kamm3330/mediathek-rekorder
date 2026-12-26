package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Vorhersage und Warnungen des Deutschen Wetterdienstes (Schnittstelle der DWD-App, dwd.api.bund.dev) für die nächste Station. */
public final class Dwd {
    private Dwd() {}

    private static final String URL = "https://app-prod-ws.warnwetter.de/v30/stationOverviewExtended?stationIds=";
    /** Nicht jede Station im Katalog liefert Daten: so viele der nächsten auf einmal abfragen. */
    private static final int ASK = 10;

    public static final class Station {
        public String id, name;
        public double lat, lon, km;
    }

    public static final class Hour {
        public long t;
        /** °C, mm, %, hPa; NaN = unbekannt. */
        public double temp, rain, humidity, pressure;
        public int icon;
        public boolean day;
    }

    public static final class Day {
        /** JJJJ-MM-TT */
        public String date;
        /** °C, mm, km/h, Grad, Stunden Sonne. */
        public double min, max, rain, wind, gust, dir, sun;
        public int icon;
    }

    public static final class Warning {
        public String title, text;
        public long start, end;
        public int level;
    }

    public static final class Report {
        public Station station;
        public final List<Hour> hours = new ArrayList<>();
        public final List<Day> days = new ArrayList<>();
        public final List<Warning> warnings = new ArrayList<>();
    }

    /** Die n nächsten Stationen; list = assets/dwd-stationen.txt. */
    public static List<Station> nearest(InputStream list, double lat, double lon, int n) throws Exception {
        List<Station> l = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(list, StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) {
                String[] p = s.split("\\|");
                if (p.length < 4) continue;
                Station x = new Station();
                x.id = p[0];
                x.name = p[1];
                x.lat = Double.parseDouble(p[2]);
                x.lon = Double.parseDouble(p[3]);
                x.km = km(lat, lon, x.lat, x.lon);
                l.add(x);
            }
        }
        l.sort((a, b) -> Double.compare(a.km, b.km));
        return l.subList(0, Math.min(n, l.size()));
    }

    private static double km(double a, double b, double c, double d) {
        double r = Math.PI / 180, x = Math.sin((c - a) * r / 2), y = Math.sin((d - b) * r / 2);
        return 12742 * Math.asin(Math.sqrt(x * x + Math.cos(a * r) * Math.cos(c * r) * y * y));
    }

    public static Report load(InputStream list, double lat, double lon) throws Exception {
        List<Station> near = nearest(list, lat, lon, ASK);
        StringBuilder ids = new StringBuilder();
        for (Station s : near) ids.append(ids.length() == 0 ? "" : ",").append(s.id);
        return parse(new JSONObject(Http.getText(URL + ids)[1]), near);
    }

    static Report parse(JSONObject o, List<Station> near) throws Exception {
        for (Station s : near) {
            JSONObject x = o.optJSONObject(s.id);
            JSONArray days = x == null ? null : x.optJSONArray("days");
            if (days == null || days.length() == 0 || s.km > 100) continue;
            Report r = new Report();
            r.station = s;
            for (int i = 0; i < days.length(); i++) {
                JSONObject d = days.getJSONObject(i);
                Day y = new Day();
                y.date = d.optString("dayDate");
                y.min = tenth(d, "temperatureMin");
                y.max = tenth(d, "temperatureMax");
                y.rain = tenth(d, "precipitation");
                y.wind = tenth(d, "windSpeed");
                y.gust = tenth(d, "windGust");
                y.dir = tenth(d, "windDirection");
                y.sun = tenth(d, "sunshine") / 60;
                y.icon = d.optInt("icon", 0);
                r.days.add(y);
            }
            JSONObject f = x.optJSONObject("forecast1");
            JSONArray t = f == null ? null : f.optJSONArray("temperature"), ic = f == null ? null : f.optJSONArray("icon");
            if (t != null && ic != null) for (int i = 0; i < Math.min(t.length(), ic.length()); i++) {
                Hour h = new Hour();
                h.t = f.getLong("start") + i * f.getLong("timeStep");
                h.temp = tenth(t, i);
                h.rain = tenth(f.optJSONArray("precipitationTotal"), i);
                h.humidity = tenth(f.optJSONArray("humidity"), i);
                h.pressure = tenth(f.optJSONArray("surfacePressure"), i);
                h.icon = ic.optInt(i, 0);
                JSONArray day = f.optJSONArray("isDay");
                h.day = day == null || day.optBoolean(i, true);
                r.hours.add(h);
            }
            JSONArray w = x.optJSONArray("warnings");
            if (w != null) for (int i = 0; i < w.length(); i++) {
                JSONObject a = w.getJSONObject(i);
                Warning n = new Warning();
                n.title = text(a, "headLine", text(a, "headline", text(a, "event", "Warnung")));
                String more = text(a, "instruction", "");
                n.text = text(a, "descriptionText", text(a, "description", "")) + (more.isEmpty() ? "" : "\n\n" + more);
                n.start = a.optLong("start");
                n.end = a.optLong("end");
                n.level = a.optInt("level");
                r.warnings.add(n);
            }
            return r;
        }
        throw new java.io.IOException("Der DWD hat keine Vorhersage für eine Station in der Nähe (nur Deutschland und Umgebung)");
    }

    private static String text(JSONObject o, String k, String def) {
        String s = o.isNull(k) ? "" : o.optString(k).trim();
        return s.isEmpty() ? def : s;
    }

    /** Zehntelwerte; 32767 bzw. fehlend = unbekannt. */
    private static double tenth(JSONObject o, String k) { return value(o.optDouble(k, Double.NaN)); }

    private static double tenth(JSONArray a, int i) { return a == null || i >= a.length() ? Double.NaN : value(a.optDouble(i, Double.NaN)); }

    private static double value(double v) { return Math.abs(v) >= 32000 ? Double.NaN : v / 10; }

    /** Symbolnummern der DWD-App: {Zeichen, Beschreibung}. */
    public static String[] icon(int n, boolean day) {
        switch (n) {
            case 1: return new String[]{day ? "☀️" : "🌙", day ? "sonnig" : "klar"};
            case 2: return new String[]{day ? "🌤️" : "🌙", "leicht bewölkt"};
            case 3: return new String[]{day ? "⛅" : "☁️", "bewölkt mit Auflockerungen"};
            case 4: return new String[]{"☁️", "bedeckt"};
            case 5: return new String[]{"🌫️", "Nebel"};
            case 6: return new String[]{"🌫️", "Nebel, Glättegefahr"};
            case 7: return new String[]{"🌧️", "leichter Regen"};
            case 8: return new String[]{"🌧️", "Regen"};
            case 9: return new String[]{"🌧️", "starker Regen"};
            case 10: return new String[]{"🌧️", "leichter Regen, Glättegefahr"};
            case 11: return new String[]{"🌧️", "starker Regen, Glättegefahr"};
            case 12: return new String[]{"🌨️", "Regen, vereinzelt Schnee"};
            case 13: return new String[]{"🌨️", "Schneeregen"};
            case 14: return new String[]{"❄️", "leichter Schneefall"};
            case 15: return new String[]{"❄️", "Schneefall"};
            case 16: return new String[]{"❄️", "starker Schneefall"};
            case 17: return new String[]{"🌨️", "Hagel"};
            case 18: return new String[]{day ? "🌦️" : "🌧️", "leichte Schauer"};
            case 19: return new String[]{day ? "🌦️" : "🌧️", "starke Schauer"};
            case 20: case 21: return new String[]{"🌨️", "Schneeregenschauer"};
            case 22: case 23: return new String[]{"🌨️", "Schneeschauer"};
            case 24: case 25: return new String[]{"🌨️", "Hagelschauer"};
            case 26: return new String[]{"🌩️", "Gewitter"};
            case 27: return new String[]{"⛈️", "Gewitter mit Regen"};
            case 28: return new String[]{"⛈️", "Gewitter mit starkem Regen"};
            case 29: case 30: return new String[]{"⛈️", "Gewitter mit Hagel"};
            case 31: return new String[]{"💨", "windig"};
            default: return new String[]{"·", ""};
        }
    }
}
