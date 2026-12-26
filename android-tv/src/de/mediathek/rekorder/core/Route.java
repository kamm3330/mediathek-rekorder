package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Route vom OSRM-Dienst des FOSSGIS e. V. (routing.openstreetmap.de): höchstens eine Anfrage je Sekunde, keine Massenabfragen. */
public final class Route {
    public static final String[] MODES = {"car", "bike", "foot"}, NAMES = {"Auto", "Fahrrad", "zu Fuß"};
    public static final String SOURCE = "Route: routing.openstreetmap.de (FOSSGIS e. V., OSRM) · Daten © OpenStreetMap-Mitwirkende (ODbL)\nKartenfehler melden: openstreetmap.org/fixthemap";

    public int mode;
    public double meters, seconds;
    /** Breite, Länge abwechselnd. */
    public double[] line;
    /** Anweisungen, je {Text, Strecke bis zur nächsten}. */
    public final List<String[]> steps = new ArrayList<>();

    private Route() {}

    public static Route load(int mode, double lat, double lon, double lat2, double lon2) throws Exception {
        String u = String.format(Locale.ROOT, "https://routing.openstreetmap.de/routed-%s/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=polyline&steps=true",
                MODES[mode], lon, lat, lon2, lat2);
        String t;
        try {
            t = Http.getText(u)[1];
        } catch (java.io.IOException e) {
            if (String.valueOf(e.getMessage()).contains("HTTP 400")) throw new FatalException("Zwischen diesen Orten gibt es keine Route (" + NAMES[mode] + ").");
            throw e;
        }
        return parse(new JSONObject(t), mode);
    }

    static Route parse(JSONObject o, int mode) throws Exception {
        JSONArray l = o.optJSONArray("routes");
        if (l == null || l.length() == 0) throw new FatalException("Zwischen diesen Orten gibt es keine Route (" + NAMES[mode] + ").");
        // Orte ohne Straße (Übersee, Inseln) verschiebt der Dienst stillschweigend an die nächste, evtl. Tausende km entfernt
        JSONArray w = o.optJSONArray("waypoints");
        for (int i = 0; w != null && i < w.length(); i++) {
            double off = w.getJSONObject(i).optDouble("distance", 0);
            if (off > 5000) throw new FatalException((i == 0 ? "Der Start" : "Das Ziel") + " ist " + distance(off) + " von der nächsten erreichbaren Straße entfernt – dorthin gibt es keine Route (" + NAMES[mode] + ").");
        }
        JSONObject x = l.getJSONObject(0);
        Route r = new Route();
        r.mode = mode;
        r.meters = x.optDouble("distance", 0);
        r.seconds = x.optDouble("duration", 0);
        r.line = decode(x.optString("geometry"));
        JSONArray legs = x.optJSONArray("legs");
        for (int i = 0; legs != null && i < legs.length(); i++) {
            JSONArray s = legs.getJSONObject(i).optJSONArray("steps");
            double wait = 0;
            for (int k = 0; s != null && k < s.length(); k++) {
                JSONObject st = s.getJSONObject(k);
                String t = text(st);
                double d = st.optDouble("distance", 0);
                // Reine Namenswechsel auf kurzen Stücken und Hinweise ohne Abbiegen zur vorigen Anweisung zählen
                if (t == null && !r.steps.isEmpty()) {
                    wait += d;
                    r.steps.get(r.steps.size() - 1)[1] = distance(wait);
                    continue;
                }
                wait = d;
                r.steps.add(new String[]{t == null ? "Losfahren" : t, d > 0 ? distance(d) : ""});
            }
        }
        return r;
    }

    /** Google-Polyline, Genauigkeit 5 Stellen. */
    static double[] decode(String s) {
        double[] r = new double[64];
        int n = 0, i = 0;
        long la = 0, lo = 0;
        while (i < s.length()) {
            for (int k = 0; k < 2; k++) {
                long v = 0;
                int shift = 0, b;
                do {
                    b = s.charAt(i++) - 63;
                    v |= (long) (b & 31) << shift;
                    shift += 5;
                } while (b >= 32 && i < s.length());
                long d = (v & 1) != 0 ? ~(v >> 1) : v >> 1;
                if (k == 0) la += d; else lo += d;
            }
            if (n + 2 > r.length) r = java.util.Arrays.copyOf(r, r.length * 2);
            r[n++] = la / 1e5;
            r[n++] = lo / 1e5;
        }
        return java.util.Arrays.copyOf(r, n);
    }

    private static String dir(String m) {
        switch (m) {
            case "left": return "links";
            case "right": return "rechts";
            case "sharp left": return "scharf links";
            case "sharp right": return "scharf rechts";
            case "slight left": return "leicht links";
            case "slight right": return "leicht rechts";
            case "uturn": return "wenden";
            default: return "geradeaus";
        }
    }

    /** null = keine eigene Anweisung nötig. */
    private static String text(JSONObject s) {
        JSONObject m = s.optJSONObject("maneuver");
        String type = m == null ? "" : m.optString("type"), mod = m == null ? "" : m.optString("modifier"), d = dir(mod);
        String name = str(s, "name"), ref = str(s, "ref"), to = str(s, "destinations");
        String road = name.isEmpty() ? ref : ref.isEmpty() || name.contains(ref) ? name : name + " (" + ref + ")";
        String on = road.isEmpty() ? "" : " auf " + road, dest = to.isEmpty() ? "" : " Richtung " + to.replaceFirst("^[^:]*: ", "");
        boolean straight = d.equals("geradeaus");
        switch (type) {
            case "depart": return road.isEmpty() ? "Start" : "Start auf " + road;
            case "arrive": return "Ziel erreicht" + (mod.contains("left") ? " (links)" : mod.contains("right") ? " (rechts)" : "");
            case "new name": case "notification": return null;
            case "continue": if (straight) return null; return d.equals("wenden") ? "Wenden" + on : (d.startsWith("leicht") ? "" : "") + cap(d) + " weiter" + on;
            case "merge": return "Einfädeln" + on + dest;
            case "on ramp": return "Auffahrt nehmen" + (straight ? "" : " (" + d + ")") + on + dest;
            case "off ramp": { String x = str(s, "exits"); return "Ausfahrt " + (x.isEmpty() ? "" : x + " ") + "nehmen" + (straight ? "" : " (" + d + ")") + on + dest; }
            case "fork": return "An der Gabelung " + (d.contains("links") ? "links" : d.contains("rechts") ? "rechts" : "geradeaus") + " halten" + on + dest;
            case "end of road": return "Am Ende der Straße " + d + on + dest;
            case "roundabout": case "rotary": {
                int n = m.optInt("exit", 0);
                return "Im Kreisverkehr " + (n > 0 ? "die " + n + ". Ausfahrt nehmen" : "ausfahren") + on + dest;
            }
            case "roundabout turn": return "Am kleinen Kreisverkehr " + d + on;
            case "exit roundabout": case "exit rotary": return null;
            default: return d.equals("wenden") ? "Wenden" + on : straight && road.isEmpty() ? null : (straight ? "Geradeaus" : cap(d) + " abbiegen") + on + dest;
        }
    }

    private static String cap(String s) { return s.substring(0, 1).toUpperCase(Locale.GERMAN) + s.substring(1); }

    private static String str(JSONObject o, String k) { return o.isNull(k) ? "" : o.optString(k, "").trim(); }

    public static String distance(double m) {
        return m < 995 ? Math.round(m / 10) * 10 + " m" : String.format(Locale.GERMAN, m < 99_500 ? "%.1f km" : "%.0f km", m / 1000);
    }

    public static String time(double sec) {
        long m = Math.max(1, Math.round(sec / 60));
        return m < 60 ? m + " Min." : m / 60 + " Std. " + m % 60 + " Min.";
    }

    public String summary() { return NAMES[mode] + ": " + distance(meters) + " · " + time(seconds); }

    public String directions(String from, String to) {
        StringBuilder b = new StringBuilder("Von: " + from + "\nNach: " + to + "\n\n" + summary() + (mode == 0 ? " (ohne Verkehrslage)" : "") + "\n");
        int n = 1;
        for (String[] s : steps) b.append('\n').append(n++).append(".  ").append(s[0]).append(s[1].isEmpty() ? "" : "  –  " + s[1]);
        return b + "\n\n" + SOURCE;
    }
}
