package de.mediathek.rekorder.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Himmelsmechanik für „SKY“: Sternzeit, Horizontkoordinaten, Sonne, Mond und Planeten. Reines Java, ohne Internet, am PC testbar.
 * Planeten: Bahnelemente des JPL (E. M. Standish, „Approximate Positions of the Planets“, gültig 1800–2050), Mond: Hauptglieder
 * nach Meeus. Genauigkeit wenige Bogenminuten – für eine Himmelskarte mehr als genug. Alle Winkel im Bogenmaß.
 */
public final class Astro {
    private Astro() {}

    private static final double R = Math.PI / 180, TAU = 2 * Math.PI, AU = 149597870.7;
    public static final int SUN = 0, MOON = 1;
    public static final String[] NAMES = {"Sonne", "Mond", "Merkur", "Venus", "Mars", "Jupiter", "Saturn", "Uranus", "Neptun"};
    /** Kennungen für JPL Horizons, in derselben Reihenfolge. */
    public static final String[] HORIZONS = {"10", "301", "199", "299", "499", "599", "699", "799", "899"};

    public static final class Body {
        public String name;
        /** Richtung im Äquatorsystem des Datums (Einheitsvektor), beim Mond schon vom Standort aus gesehen. */
        public double[] v;
        public double az, alt, mag;
        /** Entfernung in km, beleuchteter Anteil 0–1. */
        public double km, lit;
        /** Mond: Winkel Mond–Sonne in Länge, 0 = Neumond, π = Vollmond. */
        public double phase;
    }

    public static double jd(long ms) { return ms / 86400000.0 + 2440587.5; }

    /** Jahrhunderte seit J2000 (Erddrehung und Planetenzeit unterscheiden sich um gut eine Minute). */
    private static double cent(double jd) { return (jd + 69.0 / 86400 - 2451545) / 36525; }

    /** Ortssternzeit; lon östlich positiv. */
    public static double lst(double jd, double lon) {
        double d = jd - 2451545, t = d / 36525;
        return norm((280.46061837 + 360.98564736629 * d + 0.000387933 * t * t) * R + lon);
    }

    public static double norm(double x) { x %= TAU; return x < 0 ? x + TAU : x; }

    public static double[] vec(double ra, double dec) {
        return new double[]{Math.cos(dec) * Math.cos(ra), Math.cos(dec) * Math.sin(ra), Math.sin(dec)};
    }

    public static double[] mul(double[] m, double[] v) {
        return new double[]{m[0] * v[0] + m[1] * v[1] + m[2] * v[2], m[3] * v[0] + m[4] * v[1] + m[5] * v[2], m[6] * v[0] + m[7] * v[1] + m[8] * v[2]};
    }

    public static double[] mulM(double[] a, double[] b) {
        double[] r = new double[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) r[i * 3 + j] += a[i * 3 + k] * b[k * 3 + j];
        return r;
    }

    /** Präzession: Äquatorsystem J2000 → Datum. */
    public static double[] precession(double jd) {
        double t = cent(jd), s = R / 3600;
        double a = (2306.2181 * t + 0.30188 * t * t) * s, z = (2306.2181 * t + 1.09468 * t * t) * s, h = (2004.3109 * t - 0.42665 * t * t) * s;
        double ca = Math.cos(a), sa = Math.sin(a), cz = Math.cos(z), sz = Math.sin(z), ch = Math.cos(h), sh = Math.sin(h);
        return new double[]{ca * ch * cz - sa * sz, -sa * ch * cz - ca * sz, -sh * cz, ca * ch * sz + sa * cz, -sa * ch * sz + ca * cz, -sh * sz, ca * sh, -sa * sh, ch};
    }

    /** Äquatorsystem des Datums → Horizont: x = Norden, y = Osten, z = Zenit. */
    public static double[] horizon(double lst, double lat) {
        double cl = Math.cos(lst), sl = Math.sin(lst), cp = Math.cos(lat), sp = Math.sin(lat);
        return new double[]{-sp * cl, -sp * sl, cp, -sl, cl, 0, cp * cl, cp * sl, sp};
    }

    public static double az(double[] h) { return norm(Math.atan2(h[1], h[0])); }

    public static double alt(double[] h) { return Math.asin(Math.max(-1, Math.min(1, h[2]))); }

    private static double obliquity(double t) { return (23.4392911 - 0.0130042 * t) * R; }

    /** a, e, i, L, Länge des Perihels, Knoten; je Wert und Änderung pro Jahrhundert. Merkur, Venus, Erde, Mars … Neptun. */
    private static final double[][] EL = {
            {0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749, 252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081},
            {0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890, 181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418},
            {1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668, 100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0, 0},
            {1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131, -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343},
            {5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714, 34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106},
            {9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609, 49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794},
            {19.18916464, -0.00196176, 0.04725744, -0.00004397, 0.77263783, -0.00242939, 313.23810451, 428.48202785, 170.95427630, 0.40805281, 74.01692503, 0.04240589},
            {30.06992276, 0.00026291, 0.00859048, 0.00005105, 1.77004347, 0.00035372, -55.12002969, 218.45945325, 44.96476227, -0.32241464, 131.78422574, -0.00508664}};

    /** Heliozentrischer Ort in AE, Ekliptik J2000. */
    private static double[] helio(int p, double t) {
        double[] k = EL[p];
        double a = k[0] + k[1] * t, e = k[2] + k[3] * t, i = (k[4] + k[5] * t) * R, l = (k[6] + k[7] * t) * R, w = (k[8] + k[9] * t) * R, o = (k[10] + k[11] * t) * R;
        double m = norm(l - w), ea = m + e * Math.sin(m);
        for (int n = 0; n < 8; n++) ea -= (ea - e * Math.sin(ea) - m) / (1 - e * Math.cos(ea));
        double x = a * (Math.cos(ea) - e), y = a * Math.sqrt(1 - e * e) * Math.sin(ea);
        double cw = Math.cos(w - o), sw = Math.sin(w - o), co = Math.cos(o), so = Math.sin(o), ci = Math.cos(i), si = Math.sin(i);
        return new double[]{(cw * co - sw * so * ci) * x + (-sw * co - cw * so * ci) * y, (cw * so + sw * co * ci) * x + (-sw * so + cw * co * ci) * y, sw * si * x + cw * si * y};
    }

    /** Planet 0 Merkur … 7 Neptun: Ort zur Sonne in AE, Ekliptik J2000 (x zum Frühlingspunkt, z nach Norden). */
    public static double[] planet(int p, double jd) { return helio(p, cent(jd)); }

    private static double len(double[] v) { return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); }

    private static double[] ecl(double[] v, double eps) {
        double c = Math.cos(eps), s = Math.sin(eps);
        return new double[]{v[0], c * v[1] - s * v[2], s * v[1] + c * v[2]};
    }

    /** Alle Körper in der Reihenfolge von NAMES. lat, lon (Ost positiv) im Bogenmaß. */
    public static List<Body> bodies(double jd, double lat, double lon) {
        List<Body> r = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) r.add(body(i, jd, lat, lon));
        return r;
    }

    public static Body body(int n, double jd, double lat, double lon) {
        double t = cent(jd), lst = lst(jd, lon);
        Body b = new Body();
        b.name = NAMES[n];
        double[] earth = helio(2, t);
        if (n == MOON) {
            moon(b, t, lst, lat, earth, jd);
        } else {
            double[] g = {-earth[0], -earth[1], -earth[2]};
            double dist = len(g), helio = 0;
            if (n != SUN) {
                double[] q = null;
                for (int k = 0; k < 2; k++) { // Lichtlaufzeit
                    q = helio(n - 2 < 2 ? n - 2 : n - 1, t - dist * 0.0057755183 / 36525);
                    g = new double[]{q[0] - earth[0], q[1] - earth[1], q[2] - earth[2]};
                    dist = len(g);
                }
                helio = len(q);
            }
            b.km = dist * AU;
            double[] eq = mul(precession(jd), ecl(g, 23.4392911 * R));
            b.v = new double[]{eq[0] / dist, eq[1] / dist, eq[2] / dist};
            if (n == SUN) {
                b.mag = -26.74;
                b.lit = 1;
            } else {
                double re = len(earth), cp = Math.max(-1, Math.min(1, (helio * helio + dist * dist - re * re) / (2 * helio * dist)));
                b.lit = (1 + cp) / 2;
                b.mag = 5 * Math.log10(helio * dist) + phaseMag(n, Math.acos(cp) / R);
            }
        }
        double[] h = mul(horizon(lst, lat), b.v);
        b.az = az(h);
        b.alt = alt(h);
        return b;
    }

    /** Helligkeit bei 1 AE Abstand abhängig vom Phasenwinkel in Grad (Meeus, Kap. 41; Saturn ohne Ringstellung). */
    private static double phaseMag(int n, double i) {
        switch (n) {
            case 2: return -0.42 + 0.0380 * i - 0.000273 * i * i + 0.000002 * i * i * i;
            case 3: return -4.40 + 0.0009 * i + 0.000239 * i * i - 0.00000065 * i * i * i;
            case 4: return -1.52 + 0.016 * i;
            case 5: return -9.40 + 0.005 * i;
            case 6: return -8.88 + 0.044 * i;
            case 7: return -7.19;
            default: return -6.87;
        }
    }

    /** D, M, M', F, Länge (1e-6 Grad), Entfernung (m). */
    private static final int[][] ML = {{0, 0, 1, 0, 6288774, -20905355}, {2, 0, -1, 0, 1274027, -3699111}, {2, 0, 0, 0, 658314, -2955968}, {0, 0, 2, 0, 213618, -569925},
            {0, 1, 0, 0, -185116, 48888}, {0, 0, 0, 2, -114332, -3149}, {2, 0, -2, 0, 58793, 246158}, {2, -1, -1, 0, 57066, -152138}, {2, 0, 1, 0, 53322, -170733},
            {2, -1, 0, 0, 45758, -204586}, {0, 1, -1, 0, -40923, -129620}, {1, 0, 0, 0, -34720, 108743}, {0, 1, 1, 0, -30383, 104755}, {2, 0, 0, -2, 15327, 10321},
            {0, 0, 1, 2, -12528, 0}, {0, 0, 1, -2, 10980, 79661}, {4, 0, -1, 0, 10675, -34782}, {0, 0, 3, 0, 10034, -23210}, {4, 0, -2, 0, 8548, -21636},
            {2, 1, -1, 0, -7888, 24208}, {2, 1, 0, 0, -6766, 30824}, {1, 0, -1, 0, -5163, -8379}, {1, 1, 0, 0, 4987, -16675}, {2, -1, 1, 0, 4036, -12831}};
    /** D, M, M', F, Breite (1e-6 Grad). */
    private static final int[][] MB = {{0, 0, 0, 1, 5128122}, {0, 0, 1, 1, 280602}, {0, 0, 1, -1, 277693}, {2, 0, 0, -1, 173237}, {2, 0, -1, 1, 55413}, {2, 0, -1, -1, 46271},
            {2, 0, 0, 1, 32573}, {0, 0, 2, 1, 17198}, {2, 0, 1, -1, 9266}, {0, 0, 2, -1, 8822}, {2, -1, 0, -1, 8216}, {2, 0, -2, -1, 4324}, {2, 0, 1, 1, 4200}, {2, 1, 0, -1, -3359}};

    private static void moon(Body b, double t, double lst, double lat, double[] earth, double jd) {
        double lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t * t, d = (297.8501921 + 445267.1114034 * t - 0.0018819 * t * t) * R,
                m = (357.5291092 + 35999.0502909 * t) * R, mp = (134.9633964 + 477198.8675055 * t + 0.0087414 * t * t) * R,
                f = (93.2720950 + 483202.0175233 * t - 0.0036539 * t * t) * R, e = 1 - 0.002516 * t;
        double sl = 0, sr = 0, sb = 0;
        for (int[] k : ML) {
            double a = k[0] * d + k[1] * m + k[2] * mp + k[3] * f, c = k[1] == 0 ? 1 : e;
            sl += k[4] * c * Math.sin(a);
            sr += k[5] * c * Math.cos(a);
        }
        for (int[] k : MB) sb += k[4] * (k[1] == 0 ? 1 : e) * Math.sin(k[0] * d + k[1] * m + k[2] * mp + k[3] * f);
        double lam = (lp + sl / 1e6) * R, bet = sb / 1e6 * R, km = 385000.56 + sr / 1000;
        double[] g = ecl(vec(lam, bet), obliquity(t));
        // Vom Standort aus gesehen (Parallaxe bis zu 1 Grad)
        double[] o = vec(lst, lat);
        double[] x = {g[0] * km - o[0] * 6371, g[1] * km - o[1] * 6371, g[2] * km - o[2] * 6371};
        b.km = len(x);
        b.v = new double[]{x[0] / b.km, x[1] / b.km, x[2] / b.km};
        double sun = Math.atan2(-earth[1], -earth[0]) + 5029.1 / 3600 * R * t; // Länge der Sonne, auf das Datum bezogen
        b.phase = norm(lam - sun);
        double el = Math.acos(Math.cos(bet) * Math.cos(lam - sun)), pa = Math.atan2(AU * len(earth) * Math.sin(el), km - AU * len(earth) * Math.cos(el)); // Phasenwinkel
        b.lit = (1 + Math.cos(pa)) / 2;
        double pd = Math.abs(pa / R);
        b.mag = -12.73 + 0.026 * pd + 4e-9 * pd * pd * pd * pd;
    }

    /** Auf- und Untergang in den nächsten 24 Stunden (ms, 0 = keiner) und Höchststand: {Aufgang, Untergang, Höchststand, größte Höhe in Grad}. */
    public static double[] riseSet(int n, long from, double lat, double lon) {
        double limit = (n == SUN || n == MOON ? -0.833 : -0.567) * R; // Lichtbrechung und Scheibenrand
        double[] r = new double[4];
        r[3] = -99;
        long step = 6 * 60_000;
        double was = body(n, jd(from), lat, lon).alt - limit;
        for (long t = from + step; t <= from + 86_400_000L; t += step) {
            double now = body(n, jd(t), lat, lon).alt - limit;
            if (was < 0 != now < 0) {
                double x = t - step + step * (was / (was - now));
                int i = now >= 0 ? 0 : 1;
                if (r[i] == 0) r[i] = x;
            }
            if ((now + limit) / R > r[3]) { r[3] = (now + limit) / R; r[2] = t; }
            was = now;
        }
        return r;
    }

    public static String moonPhase(double p) {
        int i = (int) Math.floor((p / R + 22.5) / 45) % 8;
        return new String[]{"Neumond", "zunehmende Sichel", "erstes Viertel", "zunehmender Mond", "Vollmond", "abnehmender Mond", "letztes Viertel", "abnehmende Sichel"}[i];
    }

    public static String direction(double az) {
        return new String[]{"N", "NO", "O", "SO", "S", "SW", "W", "NW"}[(int) Math.round(norm(az) / (Math.PI / 4)) % 8];
    }
}
