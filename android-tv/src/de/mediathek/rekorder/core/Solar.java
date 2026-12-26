package de.mediathek.rekorder.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Sonnensystem für „EARTH“: Orte der Planeten (Bahnelemente vom JPL wie in Astro), Lage der Drehachsen (IAU) und Angaben.
 * Die Monde laufen vereinfacht auf Kreisbahnen mit echter Umlaufzeit; nur der Erdmond steht dort, wo er wirklich ist.
 */
public final class Solar {
    private Solar() {}

    private static final double R = Math.PI / 180, EPS = 23.4392911 * R;
    public static final double AU = 149597870.7;

    public static final class Body {
        public String name, kind, info, texture;
        /** Halbmesser in km; Drehachse RA/Dec und Drehwinkel W = w0 + w1·Tage in Grad. */
        public double radius, ra, dec, w0, w1;
        public int color;
        /** Mond: Planet, Bahnhalbmesser in km, Umlaufzeit in Tagen (negativ = rückläufig). */
        public Body parent;
        public double orbit, period;
        /** 0–7 Planeten aus Astro, 8 Pluto, 9 Ceres, −1 Sonne und Monde. */
        public int planet = -1;
        public final List<Body> moons = new ArrayList<>();
    }

    public static final List<Body> BODIES = new ArrayList<>();
    /** Sonne, Planeten und Zwergplaneten der Reihe nach. */
    public static final List<Body> MAIN = new ArrayList<>();

    private static Body b(String name, String kind, int planet, double radius, double ra, double dec, double w0, double w1, int color, String tex, String info) {
        Body b = new Body();
        b.name = name; b.kind = kind; b.planet = planet; b.radius = radius; b.ra = ra; b.dec = dec; b.w0 = w0; b.w1 = w1; b.color = color; b.texture = tex; b.info = info;
        BODIES.add(b);
        MAIN.add(b);
        return b;
    }

    private static void moon(Body p, String name, double radius, double orbit, double period, int color, String info) {
        Body b = new Body();
        b.name = name; b.kind = p.planet == 8 ? "Mond des Zwergplaneten " + p.name : "Mond " + (p.name.equals("Erde") ? "der Erde" : "des Planeten " + p.name);
        b.radius = radius; b.orbit = orbit; b.period = period; b.color = color; b.info = info; b.parent = p;
        b.ra = p.ra; b.dec = p.dec;
        b.w1 = 360 / period; // gebundene Drehung
        if (name.equals("Mond")) { b.texture = "moon"; b.ra = 269.9949; b.dec = 66.5392; b.w0 = 38.3213; b.w1 = 13.17635815; }
        p.moons.add(b);
        BODIES.add(b);
    }

    static {
        b("Sonne", "Stern", -1, 695700, 286.13, 63.87, 84.176, 14.1844, 0xFFFFD060, "sun",
                "Unser Stern: eine glühende Gaskugel aus Wasserstoff und Helium. Sie enthält 99,86 % der Masse des Sonnensystems.\n\nOberfläche: rund 5500 °C\nKern: rund 15 Mio. °C\nAlter: 4,6 Mrd. Jahre\nDrehung: etwa 25 Tage am Äquator\nLicht bis zur Erde: 8 min 19 s");
        b("Merkur", "Planet", 0, 2439.7, 281.01, 61.41, 329.5988, 6.1385108, 0xFFB0A59A, "mercury",
                "Kleinster und sonnennächster Planet, fast ohne Atmosphäre und voller Krater.\n\nTemperatur: −170 bis +430 °C\nTag (Sonnenaufgang bis Sonnenaufgang): 176 Erdtage\nMonde: keine");
        b("Venus", "Planet", 1, 6051.8, 272.76, 67.16, 160.20, -1.4813688, 0xFFE8D3A0, "venus",
                "Fast so groß wie die Erde, aber unter dichten Schwefelsäure-Wolken (hier zu sehen) der heißeste Planet. Dreht sich rückwärts.\n\nTemperatur: rund 465 °C\nLuftdruck: 92-mal wie auf der Erde\nDrehung: 243 Tage\nMonde: keine");
        Body e = b("Erde", "Planet", 2, 6371, 0, 90, 190.147, 360.9856235, 0xFF6FA8FF, "earth",
                "Unser Heimatplanet, der einzige bekannte Ort mit Leben. 71 % der Oberfläche sind Wasser. Die Nachtseite zeigt die Lichter der Städte.\n\nMittlere Temperatur: 15 °C\nAchsneigung: 23,4° (daher die Jahreszeiten)\nDrehung: 23 h 56 min");
        moon(e, "Mond", 1737.4, 384400, 27.321661, 0xFFBFBFBF, "Der einzige natürliche Begleiter der Erde; er zeigt uns immer dieselbe Seite. 1969 betraten ihn erstmals Menschen.\n\nTemperatur: −170 bis +120 °C\nStellung und Phase entsprechen der eingestellten Zeit.");
        Body m = b("Mars", "Planet", 3, 3389.5, 317.681, 52.887, 176.630, 350.89198226, 0xFFE0764A, "mars",
                "Der rote Planet: Eisenoxid färbt den Staub. Hier steht der höchste Vulkan des Sonnensystems, Olympus Mons (rund 22 km).\n\nMittlere Temperatur: −63 °C\nTag: 24 h 37 min\nMonde: 2");
        moon(m, "Phobos", 11.1, 9376, .31891, 0xFF8F8478, "Kartoffelförmiger Kleinmond; umrundet den Mars schneller, als dieser sich dreht.");
        moon(m, "Deimos", 6.2, 23463, 1.26244, 0xFF9F9588, "Der kleinere der beiden Marsmonde.");
        b("Ceres", "Zwergplanet", 9, 469.7, 291.42, 66.76, 170.65, 952.1532, 0xFFA39A90, null,
                "Größter Körper im Asteroidengürtel zwischen Mars und Jupiter. 2015 bis 2018 von der Raumsonde Dawn umkreist, die helle Salzflecken fand.\n\nDrehung: 9 h 4 min");
        Body j = b("Jupiter", "Planet", 4, 69911, 268.057, 64.495, 284.95, 870.5360, 0xFFD8B38C, "jupiter",
                "Der größte Planet, ein Gasriese mit mehr Masse als alle anderen Planeten zusammen. Der Große Rote Fleck ist ein Wirbelsturm, größer als die Erde.\n\nWolkentemperatur: rund −110 °C\nTag: 9 h 56 min\nMonde: über 90, vier große (Galilei 1610)");
        moon(j, "Io", 1821.6, 421700, 1.769138, 0xFFE8D060, "Der vulkanisch aktivste Körper im Sonnensystem, mit Schwefel bedeckt.");
        moon(j, "Europa", 1560.8, 671034, 3.551181, 0xFFD9CDBB, "Unter der glatten Eiskruste liegt vermutlich ein Ozean aus Salzwasser.");
        moon(j, "Ganymed", 2634.1, 1070412, 7.154553, 0xFFA79C8C, "Der größte Mond im Sonnensystem, größer als Merkur, mit eigenem Magnetfeld.");
        moon(j, "Kallisto", 2410.3, 1882709, 16.689018, 0xFF7E7468, "Eine der am dichtesten mit Kratern bedeckten Oberflächen überhaupt.");
        Body s = b("Saturn", "Planet", 5, 58232, 40.589, 83.537, 38.90, 810.7939024, 0xFFE6D2A2, "saturn",
                "Berühmt für seine Ringe aus Eis- und Gesteinsbrocken: rund 280 000 km breit, aber meist nur etwa 10 m dick. Seine Dichte ist geringer als die von Wasser.\n\nWolkentemperatur: rund −140 °C\nTag: 10 h 33 min\nMonde: weit über 100");
        moon(s, "Mimas", 198.2, 185539, .942422, 0xFFB8B8B8, "Ein riesiger Krater lässt ihn wie einen „Todesstern“ aussehen.");
        moon(s, "Enceladus", 252.1, 238042, 1.370218, 0xFFF2F6FA, "Eisgeysire am Südpol speisen den E-Ring; darunter liegt ein Ozean.");
        moon(s, "Tethys", 531.1, 294672, 1.887802, 0xFFD5D5D0, "Eismond mit einem Riss, der um fast drei Viertel des Umfangs reicht.");
        moon(s, "Dione", 561.4, 377415, 2.736915, 0xFFCFCFCB, "Eismond mit hellen Eisklippen.");
        moon(s, "Rhea", 763.8, 527068, 4.518212, 0xFFC4C2BE, "Zweitgrößter Saturnmond.");
        moon(s, "Titan", 2574.7, 1221865, 15.945421, 0xFFE0A040, "Einziger Mond mit dichter Atmosphäre; dort gibt es Seen aus flüssigem Methan. 2005 landete die Sonde Huygens.");
        moon(s, "Iapetus", 734.5, 3560854, 79.330183, 0xFF9C8C78, "Eine Hälfte ist hell wie Schnee, die andere dunkel wie Kohle.");
        Body u = b("Uranus", "Planet", 6, 25362, 257.311, -15.175, 203.81, -501.1600928, 0xFF9FE0E6, "uranus",
                "Der Eisriese liegt auf der Seite: Seine Achse ist um 98° geneigt, er „rollt“ um die Sonne. Dünne, dunkle Ringe.\n\nWolkentemperatur: rund −195 °C\nTag: 17 h 14 min\nMonde: knapp 30");
        moon(u, "Miranda", 235.8, 129390, 1.413479, 0xFFB5B5B5, "Bizarr zerklüftet, mit Klippen bis zu 20 km Höhe.");
        moon(u, "Ariel", 578.9, 191020, 2.520379, 0xFFC8C8C8, "Hellster der großen Uranusmonde.");
        moon(u, "Umbriel", 584.7, 266300, 4.144177, 0xFF7A7A7A, "Dunkelster der großen Uranusmonde.");
        moon(u, "Titania", 788.4, 435910, 8.705872, 0xFFB9ADA4, "Größter Uranusmond.");
        moon(u, "Oberon", 761.4, 583520, 13.463239, 0xFFA59A92, "Äußerster der großen Uranusmonde.");
        Body n = b("Neptun", "Planet", 7, 24622, 299.36, 43.46, 253.18, 536.3128492, 0xFF5B82F0, "neptune",
                "Der sonnenfernste Planet, mit den schnellsten Winden im Sonnensystem (bis rund 2000 km/h). 1846 nach Berechnungen gefunden.\n\nWolkentemperatur: rund −200 °C\nTag: 16 h 7 min\nMonde: mindestens 16");
        moon(n, "Triton", 1353.4, 354759, -5.876854, 0xFFDCCFC8, "Umkreist Neptun rückwärts und wurde vermutlich eingefangen; Stickstoffgeysire bei −235 °C.");
        Body p = b("Pluto", "Zwergplanet", 8, 1188.3, 132.993, -6.163, 302.695, 56.3625225, 0xFFD9BC9A, null,
                "Bis 2006 der neunte Planet, seitdem Zwergplanet im Kuipergürtel. 2015 flog die Sonde New Horizons vorbei und fand Berge aus Wassereis.\n\nTemperatur: rund −230 °C\nTag: 6,4 Erdtage\nMonde: 5");
        moon(p, "Charon", 606, 19591, 6.387230, 0xFFA8A29C, "Halb so groß wie Pluto; beide zeigen einander immer dieselbe Seite.");
    }

    /** a (AE), e, i, Knoten, Perihel-Argument, mittlere Anomalie zur Epoche (Grad), Bewegung in Grad/Tag, Epoche JD. */
    private static final double[] PLUTO = {39.48211675, .24882730, 17.14001206, 110.30393684, 113.76497945, 14.86012204, .00397568, 2451545},
            CERES = {2.7675, .0758, 10.594, 80.305, 73.597, 77.372, .21408, 2458600.5};

    private static double[] kepler(double[] k, double jd) {
        double m = ((k[5] + k[6] * (jd - k[7])) % 360) * R, e = k[1], ea = m;
        for (int i = 0; i < 12; i++) ea -= (ea - e * Math.sin(ea) - m) / (1 - e * Math.cos(ea));
        double x = k[0] * (Math.cos(ea) - e), y = k[0] * Math.sqrt(1 - e * e) * Math.sin(ea);
        double cw = Math.cos(k[4] * R), sw = Math.sin(k[4] * R), co = Math.cos(k[3] * R), so = Math.sin(k[3] * R), ci = Math.cos(k[2] * R), si = Math.sin(k[2] * R);
        return new double[]{(cw * co - sw * so * ci) * x + (-sw * co - cw * so * ci) * y, (cw * so + sw * co * ci) * x + (-sw * so + cw * co * ci) * y, sw * si * x + cw * si * y};
    }

    /** Ort zur Sonne in AE (Ekliptik), nur für MAIN. */
    public static double[] sun(Body b, double jd) {
        return b.planet < 0 ? new double[3] : b.planet == 8 ? kepler(PLUTO, jd) : b.planet == 9 ? kepler(CERES, jd) : Astro.planet(b.planet, jd);
    }

    /** Umlaufzeit in Tagen. */
    public static double year(Body b) {
        double[] y = {87.969, 224.701, 365.256, 686.980, 4332.59, 10759.22, 30688.5, 60182, 90560, 1681.6};
        return b.planet < 0 ? b.period : y[b.planet];
    }

    /** Himmelsrichtung RA/Dec (Bogenmaß) als Vektor der Ekliptik. */
    public static double[] ecliptic(double ra, double dec) {
        double x = Math.cos(dec) * Math.cos(ra), y = Math.cos(dec) * Math.sin(ra), z = Math.sin(dec);
        return new double[]{x, Math.cos(EPS) * y + Math.sin(EPS) * z, -Math.sin(EPS) * y + Math.cos(EPS) * z};
    }

    /** Achsen des Körpers als Spalten: [0] Nullmeridian am Äquator, [1] 90° Ost, [2] Nordpol. */
    public static double[][] axes(Body b, double jd) {
        double[] pole = ecliptic(b.ra * R, b.dec * R), node = ecliptic(b.ra * R + Math.PI / 2, 0), q = cross(pole, node);
        double w = ((b.w0 + b.w1 * (jd - 2451545)) % 360) * R;
        double[] x = new double[3];
        for (int i = 0; i < 3; i++) x[i] = node[i] * Math.cos(w) + q[i] * Math.sin(w);
        return new double[][]{x, cross(pole, x), pole};
    }

    static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }

    /** Richtung vom Planeten zum Mond (Einheitsvektor, Ekliptik). */
    public static double[] moonDir(Body m, double jd) {
        double d = jd - 2451545;
        if (m.name.equals("Mond")) {
            double l = (218.316 + 13.176396 * d % 360 + 6.289 * Math.sin((134.963 + 13.064993 * d) * R)) * R, b = 5.128 * Math.sin((93.272 + 13.229350 * d) * R) * R;
            return new double[]{Math.cos(b) * Math.cos(l), Math.cos(b) * Math.sin(l), Math.sin(b)};
        }
        return onOrbit(m, 2 * Math.PI * (d / m.period % 1) + m.orbit);
    }

    /** Punkt der Bahnebene (Äquatorebene des Planeten, beim Erdmond die Ekliptik) beim Winkel w. */
    public static double[] onOrbit(Body m, double w) {
        if (m.name.equals("Mond")) return new double[]{Math.cos(w), Math.sin(w), 0};
        double[] node = ecliptic(m.parent.ra * R + Math.PI / 2, 0), q = cross(ecliptic(m.parent.ra * R, m.parent.dec * R), node), r = new double[3];
        for (int i = 0; i < 3; i++) r[i] = node[i] * Math.cos(w) + q[i] * Math.sin(w);
        return r;
    }

    public static double len(double[] v) { return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); }
}
