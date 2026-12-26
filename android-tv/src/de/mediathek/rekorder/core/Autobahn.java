package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Baustellen, Sperrungen und Warnungen der Autobahn GmbH (https://verkehr.autobahn.de, offene Schnittstelle ohne Schlüssel). */
public final class Autobahn {
    private Autobahn() {}

    private static final String API = "https://verkehr.autobahn.de/o/autobahn/";
    public static final int CLOSURE = 0, WARNING = 1, ROADWORK = 2;
    private static final String[] SERVICE = {"closure", "warning", "roadworks"};

    public static final class Item {
        public String id, road, title, direction, text;
        public int kind;
        /** Beginnt erst später; short = Tagesbaustelle; ramp = nur Auf-/Abfahrt gesperrt. */
        public boolean future, brief, ramp;
        public double lat, lon;
        /** Abschnitt: Länge, Breite im Wechsel; null = nur ein Punkt. */
        public float[] line;
        /** Entfernung vom Standort in km. */
        public double km;

        public String kindName() {
            String s = kind == CLOSURE ? ramp ? "Auf-/Abfahrt gesperrt" : "Sperrung" : kind == WARNING ? "Warnung" : brief ? "Tagesbaustelle" : "Baustelle";
            return future ? s + " (geplant)" : s;
        }
    }

    /** Alle Autobahnen, z. B. A1 … A995. */
    public static List<String> roads() throws Exception { return roads(Http.getText(API)[1]); }

    static List<String> roads(String json) throws Exception {
        JSONArray a = new JSONObject(json).getJSONArray("roads");
        List<String> r = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            String s = a.getString(i).trim();
            if (s.matches("A\\d+[a-zA-Z]?") && !r.contains(s)) r.add(s);
        }
        return r;
    }

    public static List<Item> load(String road, int kind) throws Exception { return parse(Http.getText(API + road + "/services/" + SERVICE[kind])[1], road, kind); }

    static List<Item> parse(String json, String road, int kind) throws Exception {
        List<Item> r = new ArrayList<>();
        JSONArray a = new JSONObject(json).optJSONArray(SERVICE[kind]);
        if (a == null) return r;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i), c = o == null ? null : o.optJSONObject("coordinate");
            if (c == null) continue;
            Item x = new Item();
            x.lat = c.optDouble("lat", 0);
            x.lon = c.optDouble("long", 0);
            if (x.lat < 40 || x.lat > 60 || x.lon < 0 || x.lon > 20) continue;
            x.id = o.optString("identifier");
            x.road = road;
            x.kind = kind;
            x.title = o.optString("title").trim();
            x.direction = o.optString("subtitle").trim().replace("->", "→");
            String type = o.optString("display_type");
            x.future = o.optBoolean("future");
            x.brief = type.startsWith("SHORT_TERM");
            x.ramp = type.contains("ENTRY_EXIT");
            JSONArray d = o.optJSONArray("description");
            StringBuilder b = new StringBuilder();
            for (int k = 0; d != null && k < d.length(); k++) b.append(k > 0 ? "\n" : "").append(d.optString(k).trim().replace("->", "→"));
            x.text = b.toString().replaceAll("\n{3,}", "\n\n").trim();
            JSONObject g = o.optJSONObject("geometry");
            JSONArray p = g == null || !g.optString("type").equals("LineString") ? null : g.optJSONArray("coordinates");
            if (p != null && p.length() > 1) {
                int n = p.length(), step = Math.max(1, n / 60); // für die Karte genügt eine grobe Linie
                float[] l = new float[2 * ((n - 1 + step - 1) / step + 1)];
                int m = 0;
                for (int k = 0; k < n - 1; k += step) m = put(l, m, p.optJSONArray(k));
                m = put(l, m, p.optJSONArray(n - 1));
                x.line = m == l.length ? l : java.util.Arrays.copyOf(l, m);
            }
            r.add(x);
        }
        return r;
    }

    private static int put(float[] l, int m, JSONArray p) {
        if (p == null || p.length() < 2) return m;
        l[m] = (float) p.optDouble(0);
        l[m + 1] = (float) p.optDouble(1);
        return m + 2;
    }

    public static double km(double la1, double lo1, double la2, double lo2) {
        double r = Math.PI / 180, a = Math.sin((la2 - la1) * r / 2), b = Math.sin((lo2 - lo1) * r / 2);
        return 12742 * Math.asin(Math.min(1, Math.sqrt(a * a + Math.cos(la1 * r) * Math.cos(la2 * r) * b * b)));
    }

    /** Ungefährer Bereich je Autobahn (Breite von, Länge von, Breite bis, Länge bis), damit für den Umkreis nicht alle geladen werden. */
    private static final String BOXES = ";A1:49.2,6.6,54.2,10.9;A2:51.4,6.9,52.5,12.5;A3:48.7,6.0,52.0,13.2;A4:50.7,5.9,51.4,15.2;A5:47.8,7.4,50.9,9.5;A6:49.0,6.8,49.7,11.6;A7:47.8,9.4,54.5,10.5;A8:47.6,6.2,49.6,13.1;A9:48.0,11.0,52.3,12.9;A10:52.1,12.6,52.6,14.0;A11:52.7,13.3,53.7,15.0;A12:51.9,13.5,52.7,14.8;A13:51.0,13.0,52.5,14.5;A14:51.1,11.3,53.7,13.1;A15:51.3,13.9,52.1,15.2;A17:50.6,13.4,51.2,14.1;A19:53.2,11.9,54.3,12.7;A20:53.3,10.8,54.2,14.2;A24:52.9,10.1,53.7,12.7;A27:52.7,8.4,54.0,9.8;A28:52.7,7.4,53.7,9.1;A29:52.7,7.8,53.6,8.5;A30:52.0,6.9,52.5,8.6;A31:52.6,7.0,53.5,7.7;A33:51.9,7.9,52.4,8.4;A36:51.4,9.9,52.5,12.0;A38:51.1,11.4,51.6,12.7;A39:51.9,9.8,53.5,10.9;A40:51.2,6.0,51.6,7.6;A42:51.3,6.6,51.7,7.4;A43:51.3,7.0,51.7,7.5;A44:50.6,5.9,51.7,10.0;A45:49.9,7.2,51.7,9.2;A46:51.0,6.7,51.6,8.2;A48:50.0,7.0,50.8,8.3;A49:50.9,9.0,51.4,9.6;A52:51.1,6.5,51.9,7.3;A57:51.1,5.8,51.8,6.8;A59:50.6,6.6,51.5,7.4;A60:49.8,6.0,50.4,8.7;A61:49.2,7.3,50.5,8.7;A63:49.1,7.2,50.0,8.5;A65:48.8,7.5,49.6,8.7;A66:49.9,8.0,50.3,8.8;A70:49.5,10.3,50.3,11.5;A71:50.3,10.2,51.5,11.5;A72:50.3,12.1,51.2,13.4;A73:49.0,10.0,51.0,11.8;A81:47.8,8.4,49.9,10.0;A92:48.1,11.5,49.1,13.1;A93:47.5,12.0,49.9,12.4;A94:47.7,11.1,48.6,13.4;A95:47.2,10.6,48.5,12.1;A96:47.7,10.8,48.5,12.1;A98:47.2,7.2,48.0,8.4;A99:47.7,11.1,48.5,12.4;A100:52.3,13.1,52.7,13.6;A103:52.1,12.7,52.9,13.9;A111:52.4,13.1,52.7,13.5;A115:52.2,13.0,52.6,13.4;A117:52.0,13.0,52.8,14.2;A226:53.5,10.1,54.3,11.3;A281:52.7,8.1,53.5,9.3;A352:52.1,9.2,52.9,10.4;A391:51.9,9.9,52.7,11.1;A392:51.9,9.9,52.7,11.1;A445:51.1,7.3,51.9,8.5;A448:51.3,7.1,51.6,7.6;A480:50.2,7.9,51.0,9.3;A516:51.4,6.6,51.7,7.1;A535:50.8,6.5,51.7,7.7;A544:50.4,5.6,51.2,6.8;A555:50.4,6.4,51.2,7.6;A560:50.6,6.9,50.9,7.4;A562:50.3,6.5,51.1,7.8;A565:50.5,6.9,50.9,7.3;A571:50.1,6.6,50.9,7.8;A620:48.8,6.4,49.6,7.6;A643:49.6,7.6,50.4,8.8;A648:49.7,8.0,50.5,9.2;A64a:49.4,6.1,50.2,7.3;A656:49.1,7.9,49.9,9.1;A659:49.1,8.0,49.9,9.2;A661:49.9,8.4,50.4,8.9;A995:47.7,11.0,48.5,12.2;";

    /** Mindestabstand der Autobahn zum Ort in km (0 = Bereich enthält ihn oder ist unbekannt). */
    public static double distance(String road, double lat, double lon) {
        int i = BOXES.indexOf(";" + road + ":");
        if (i < 0) return 0;
        String[] p = BOXES.substring(i + road.length() + 2, BOXES.indexOf(';', i + 1)).split(",");
        double a = Double.parseDouble(p[0]), b = Double.parseDouble(p[1]), c = Double.parseDouble(p[2]), d = Double.parseDouble(p[3]);
        return km(lat, lon, Math.max(a, Math.min(c, lat)), Math.max(b, Math.min(d, lon)));
    }

    public static String type(Item x) { return x.road + " · " + String.format(Locale.GERMAN, "%.0f km", x.km); }
}
