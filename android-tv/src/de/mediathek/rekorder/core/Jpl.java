package de.mediathek.rekorder.core;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Genaue Angaben zu Sonne, Mond und Planeten von JPL Horizons (ssd-api.jpl.nasa.gov/doc/horizons.html). Reines Java. */
public final class Jpl {
    private Jpl() {}

    public static final class Info { public double az, alt, mag, lit, diam, km, speed; public String con = ""; }

    /** n = Nummer in Astro.NAMES; lat/lon in Grad (werden auf 0,1° gerundet übertragen). */
    public static Info info(int n, long ms, double lat, double lon) throws Exception {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        String[][] q = {{"COMMAND", Astro.HORIZONS[n]}, {"OBJ_DATA", "NO"}, {"EPHEM_TYPE", "OBSERVER"}, {"CENTER", "coord@399"}, {"COORD_TYPE", "GEODETIC"},
                {"SITE_COORD", String.format(Locale.ROOT, "%.1f,%.1f,0.1", lon, lat)}, {"START_TIME", f.format(new Date(ms))},
                {"STOP_TIME", f.format(new Date(ms + 60_000))}, {"STEP_SIZE", "1"}, {"QUANTITIES", "4,9,10,13,20,29"}, {"CSV_FORMAT", "YES"}};
        StringBuilder u = new StringBuilder("https://ssd.jpl.nasa.gov/api/horizons.api?format=text");
        for (String[] p : q) u.append('&').append(p[0]).append('=').append(URLEncoder.encode("'" + p[1] + "'", "UTF-8"));
        return parse(Http.getText(u.toString())[1]);
    }

    static Info parse(String t) throws java.io.IOException {
        int a = t.indexOf("$$SOE"), b = t.indexOf("$$EOE");
        if (a < 0 || b < a) throw new java.io.IOException("JPL Horizons liefert gerade keine Daten");
        // Zeit, Sonne, Mond, Azimut, Höhe, Helligkeit, Flächenhelligkeit, beleuchtet %, Durchmesser ", Entfernung AE, Geschwindigkeit km/s, Sternbild
        String[] c = t.substring(a + 5, b).trim().split("\n")[0].split(",");
        if (c.length < 12) throw new java.io.IOException("Unerwartete Antwort von JPL Horizons");
        Info i = new Info();
        i.az = num(c[3]);
        i.alt = num(c[4]);
        i.mag = num(c[5]);
        i.lit = num(c[7]);
        i.diam = num(c[8]);
        i.km = num(c[9]) * 149597870.7;
        i.speed = num(c[10]);
        i.con = c[11].trim();
        return i;
    }

    private static double num(String s) {
        try { return Double.parseDouble(s.trim()); } catch (NumberFormatException e) { return Double.NaN; }
    }
}
