package de.mediathek.rekorder.core;

import static de.mediathek.rekorder.core.MathTopics.n;
import static de.mediathek.rekorder.core.MathTopics.p;
import static de.mediathek.rekorder.core.MathTopics.plot;
import static de.mediathek.rekorder.core.MathTopics.ps;
import static de.mediathek.rekorder.core.MathTopics.t;

import java.util.Locale;

/**
 * Physik-Themen für „MATH“: Grundlagen der Mechanik und der Elektrizitätslehre. Eigene Texte, Rechnungen und Zeichnungen;
 * Gliederung und Seitenzahlen folgen der Formelsammlung Physik von Klemens Fersch (fersch.de).
 */
final class PhysicsTopics {
    private PhysicsTopics() {}

    private static final double G = 9.81;
    private static final int ME = MathTopics.PHYSICS, EL = MathTopics.PHYSICS + 1;

    // ------------------------------------------------------------------ Zeichenhilfen

    /** Pfeil mit Spitze; size = Länge der Spitze. */
    private static void arrow(Scene s, int color, double x, double y, double x2, double y2, double size, String label, int side) {
        double l = Math.hypot(x2 - x, y2 - y);
        if (l > 1e-9) {
            double u = (x2 - x) / l, v = (y2 - y) / l, h = Math.min(size, l * .6);
            s.line(color, x, y, x2, y2);
            s.line(color, x2 - h * u + h * .5 * v, y2 - h * v - h * .5 * u, x2, y2, x2 - h * u - h * .5 * v, y2 - h * v + h * .5 * u);
        }
        if (label != null) s.text(color, x2, y2, label, side);
    }

    private static void rect(Scene s, int color, double x, double y, double w, double h) { s.poly(color, x, y, x + w, y, x + w, y + h, x, y + h); }

    private static void frame(Scene s, int color, double x, double y, double w, double h) { s.line(color, x, y, x + w, y, x + w, y + h, x, y + h, x, y); }

    /** Senkrechte Schraubenfeder von y (oben) nach y2. */
    private static void spring(Scene s, int color, double x, double y, double y2, double w) {
        double[] q = new double[2 * 20];
        for (int i = 0; i < 20; i++) {
            q[2 * i] = i < 2 || i > 17 ? x : x + (i % 2 == 0 ? w : -w);
            q[2 * i + 1] = y + (y2 - y) * i / 19;
        }
        s.line(color, q);
    }

    private static void ceiling(Scene s, double x, double x2, double y) {
        s.line(0, x, y, x2, y);
        for (double a = x; a < x2 - .01; a += (x2 - x) / 8) s.line(5, a, y, a + (x2 - x) / 10, y + .3);
    }

    /** Widerstand waagrecht, Mitte (x|y), Breite 1,6. */
    private static void resH(Scene s, int color, double x, double y, String t) {
        rect(s, color, x - .8, y - .25, 1.6, .5);
        s.text(color, x, y + .6, t, 0);
    }

    private static void resV(Scene s, int color, double x, double y, String t, int side) {
        rect(s, color, x - .25, y - .8, .5, 1.6);
        s.text(color, x + side * .3, y, t, side);
    }

    /** Spannungsquelle in einer senkrechten Leitung. */
    private static void source(Scene s, double x, double y, String t) {
        s.line(0, x - .5, y + .12, x + .5, y + .12);
        s.line(0, x - .25, y - .12, x + .25, y - .12);
        s.text(3, x - .55, y, t, -1);
    }

    /** Wert mit passender Vorsilbe: 0,0025 A → 2,5 mA. */
    static String si(double v, String unit) {
        double a = Math.abs(v);
        if (a == 0 || Double.isNaN(v) || Double.isInfinite(v)) return n(v) + " " + unit;
        String[] pre = {"p", "n", "µ", "m", "", "k", "M", "G"};
        int e = (int) Math.max(-4, Math.min(3, Math.floor(Math.log10(a) / 3 + 1e-9)));
        double x = v / Math.pow(1000, e);
        int digits = Math.abs(x) >= 100 ? 1 : Math.abs(x) >= 10 ? 2 : 3;
        String t = String.format(Locale.GERMAN, "%." + digits + "f", x).replaceAll("0+$", "").replaceAll(",$", "");
        return t.replace('-', '−') + " " + pre[e + 4] + unit;
    }

    // ------------------------------------------------------------------ 4 Grundlagen Mechanik

    static void mechanics() {
        String[] place = {"Erde (Mitteleuropa)", "Mond", "Mars", "Venus", "Jupiter", "Erde (Äquator)", "Erde (Pol)"};
        double[] pull = {9.81, 1.62, 3.71, 8.87, 24.79, 9.78, 9.83};

        t(ME, 5, "Masse", "Die Masse m sagt, wie viel Materie ein Körper enthält. Einheit: Kilogramm (kg).\n\n• Sie ist überall gleich – auf der Erde, auf dem Mond und im freien Weltall.\n"
                + "• Sie ist träge: je größer die Masse, desto mehr Kraft braucht eine Änderung von Tempo oder Richtung (F = m · a).\n• Massen ziehen sich gegenseitig an. Daraus entsteht das Gewicht.",
                ps(p("Masse m in kg", .1, 1000, .1, 70), p("Kraft F in N", 0, 5000, 5, 140)), (v, s) -> {
            double b = 1 + Math.cbrt(v[0]) / 4, a = v[1] / v[0], l = Math.min(8, .3 + Math.sqrt(a));
            s.line(5, -4, 0, 12, 0);
            rect(s, 1, 0, 0, b, b);
            s.text(0, b / 2, b / 2, n(v[0]) + " kg", 0);
            if (v[1] > 0) arrow(s, 4, b, b / 2, b + l, b / 2, .4, "a = " + n(a) + " m/s²", 1);
            s.view(-3, -1, Math.max(9, b + l + 5), Math.max(5, b + 1));
            StringBuilder r = new StringBuilder("Trägheit: a = F / m = " + n(v[1]) + " N / " + n(v[0]) + " kg = " + n(a) + " m/s²\n\nDie Masse bleibt überall " + n(v[0]) + " kg, nur das Gewicht ändert sich:");
            for (int i = 0; i < 5; i++) r.append("\n").append(place[i]).append(": ").append(n(v[0] * pull[i])).append(" N");
            return r.toString();
        });

        t(ME, 5, "Kräfte addieren", "Kräfte erkennt man an ihrer Wirkung: Sie verformen Körper, machen sie schneller oder langsamer oder lenken sie um. Einheit: Newton, 1 N = 1 kg·m/s².\n\n"
                + "Eine Kraft hat Betrag und Richtung (Vektor).\n• gleiche Richtung: F = F₁ + F₂\n• entgegengesetzt: F = F₁ − F₂\n• unter einem Winkel α: Diagonale im Kräfteparallelogramm, F² = F₁² + F₂² + 2·F₁·F₂·cos α",
                ps(p("F₁ in N", 0, 1000, 1, 50), p("F₂ in N", 0, 1000, 1, 30), p("Winkel α in °", 0, 180, 1, 60)), (v, s) -> {
            double w = Math.toRadians(v[2]), x = v[1] * Math.cos(w), y = v[1] * Math.sin(w), rx = v[0] + x, r = Math.hypot(rx, y), m = Math.max(1, Math.max(v[0], v[1]));
            s.dash(5, v[0], 0, rx, y, x, y);
            arrow(s, 2, 0, 0, v[0], 0, m * .06, "F₁", 1);
            arrow(s, 3, 0, 0, x, y, m * .06, "F₂", x < 0 ? -1 : 1);
            arrow(s, 4, 0, 0, rx, y, m * .06, "F = " + n(r) + " N", 1);
            s.line(5, Scene.arc(0, 0, m * .18, 0, v[2]));
            s.view(Math.min(0, x) - m * .25, -m * .2, Math.max(v[0], rx) + m * .55, Math.max(y, m * .3) + m * .2);
            double f = Math.toDegrees(Math.atan2(y, rx));
            return "F = √(F₁² + F₂² + 2·F₁·F₂·cos α)\n  = √(" + n(v[0] * v[0]) + " + " + n(v[1] * v[1]) + " + 2 · " + n(v[0]) + " · " + n(v[1]) + " · " + n(Math.cos(w)) + ")\n  = " + n(r) + " N"
                    + (r < 1e-9 ? "\n\nDie Kräfte heben sich auf (Gleichgewicht)." : "\n\nRichtung: " + n(f) + "° gegen F₁") + "\n\ngleiche Richtung: " + n(v[0] + v[1]) + " N\nentgegengesetzt: " + n(Math.abs(v[0] - v[1])) + " N";
        });

        t(ME, 6, "Gewichtskraft", "Die Gewichtskraft ist die Kraft, mit der ein Himmelskörper eine Masse anzieht:\n\nF_G = m · g\n\ng heißt Fallbeschleunigung oder Ortsfaktor. In Mitteleuropa ist g ≈ 9,81 m/s² (= 9,81 N/kg), auf dem Mond nur etwa ein Sechstel davon.",
                ps(p("Masse m in kg", 0, 1000, .5, 50), p("Fallbeschl. g in m/s²", 0, 30, .01, G)), (v, s) -> {
            double f = v[0] * v[1], l = 3 + 3 * Math.min(1, f / 1500);
            ceiling(s, -1.5, 1.5, 8);
            spring(s, 5, 0, 8, 8 - l, .4);
            rect(s, 1, -.6, 7 - l, 1.2, 1);
            s.text(1, .7, 7.5 - l, n(v[0]) + " kg", 1);
            arrow(s, 4, 0, 7 - l, 0, 7 - l - 2, .35, "F_G = " + n(f) + " N", 1);
            s.view(-4, -1.5, 5, 9);
            StringBuilder r = new StringBuilder("F_G = m · g = " + n(v[0]) + " kg · " + n(v[1]) + " m/s² = " + n(f) + " N\n\nUmgestellt:  m = F_G / g     g = F_G / m\n\nDieselbe Masse an anderen Orten:");
            for (int i = 0; i < place.length; i++) r.append("\n").append(place[i]).append(" (g = ").append(n(pull[i])).append("): ").append(n(v[0] * pull[i])).append(" N");
            return r.toString();
        });

        t(ME, 6, "Dichte", "Die Dichte ρ (Rho) sagt, wie viel Masse in einem bestimmten Volumen steckt:\n\nρ = m / V     m = ρ · V     V = m / ρ\n\nEinheiten: 1 g/cm³ = 1 kg/dm³ = 1000 kg/m³. Wasser hat rund 1 g/cm³. Was eine kleinere Dichte hat als Wasser, schwimmt.",
                ps(p("Masse m in g", .1, 100000, 1, 116), p("Volumen V in cm³", .1, 100000, .5, 6)), (v, s) -> {
            double d = v[0] / v[1];
            String[] name = {"Kork", "Holz", "Wasser", "Beton", "Alu", "Eisen", "Kupfer", "Blei", "Gold"};
            double[] rho = {.2, .7, 1, 2.4, 2.7, 7.87, 8.96, 11.34, 19.3};
            int best = 0;
            for (int i = 0; i < rho.length; i++) if (Math.abs(Math.log(rho[i] / d)) < Math.abs(Math.log(rho[best] / d))) best = i;
            for (int i = 0; i < rho.length; i++) {
                rect(s, i == best ? 1 : 5, i, 0, .7, rho[i]);
                s.text(i == best ? 1 : 5, i + .35, i % 2 == 0 ? -1.1 : -2.4, name[i], 0);
            }
            s.dash(4, -.2, Math.min(23, d), 9, Math.min(23, d));
            s.text(4, 1.6, Math.min(23, d) + 1, "ρ = " + n(d) + " g/cm³", 0);
            s.equal = false;
            s.view(-.5, -3.3, 9.2, Math.max(21, Math.min(23, d) + 2.5));
            return "ρ = m / V = " + n(v[0]) + " g / " + n(v[1]) + " cm³ = " + n(d) + " g/cm³ = " + n(d * 1000) + " kg/m³\n\nam nächsten: " + name[best] + " (" + n(rho[best]) + " g/cm³)\nIn Wasser: "
                    + (Math.abs(d - 1) < 1e-9 ? "schwebt" : d < 1 ? "schwimmt" : "geht unter");
        });

        t(ME, 7, "Wichte", "Die Wichte γ (Gamma) ist das Gewicht je Volumen. Anders als die Dichte hängt sie vom Ort ab:\n\nγ = F_G / V = ρ · g\n\nEinheit: N/m³, oft kN/m³. Sie wird vor allem im Bauwesen für Lasten benutzt.",
                ps(p("Gewicht F_G in N", 0, 100000, 10, 2400), p("Volumen V in m³", .01, 100, .01, .1)), (v, s) -> {
            double g = v[0] / v[1];
            frame(s, 1, 0, 0, 3, 3);
            s.line(1, 0, 3, 1, 4, 4, 4, 4, 1, 3, 0);
            s.line(1, 3, 3, 4, 4);
            s.text(1, 1.5, 1.5, "V = " + n(v[1]) + " m³", 0);
            arrow(s, 4, 1.5, 0, 1.5, -2, .35, "F_G = " + n(v[0]) + " N", 1);
            s.view(-2, -2.8, 7, 4.8);
            return "γ = F_G / V = " + n(v[0]) + " N / " + n(v[1]) + " m³ = " + n(g) + " N/m³ = " + n(g / 1000) + " kN/m³\n\nzugehörige Dichte (g = 9,81 m/s²):\nρ = γ / g = " + n(g / G) + " kg/m³\n\nZum Vergleich: Wasser 9,81 kN/m³, Stahlbeton 25 kN/m³, Stahl 78,5 kN/m³";
        });

        t(ME, 7, "Reibung", "Reibung bremst Körper, die sich berühren. Sie hängt von der Oberfläche (Reibungszahl µ) und der Normalkraft F_N ab, mit der die Körper aufeinander drücken – nicht von der Größe der Fläche:\n\nF_R = µ · F_N\n\n"
                + "• Haftreibung: Körper ruht (größter Wert)\n• Gleitreibung: Körper rutscht\n• Rollreibung: Körper rollt (kleinster Wert)",
                ps(p("Masse m in kg", .1, 2000, 1, 40), p("Haftzahl µ_H", 0, 1.5, .01, .6), p("Gleitzahl µ_G", 0, 1.5, .01, .4), p("Zugkraft F in N", 0, 20000, 5, 200)), (v, s) -> {
            double fn = v[0] * G, h = v[1] * fn, g = Math.min(v[1], v[2]) * fn, m = Math.max(Math.max(h, v[3]), 1);
            boolean moves = v[3] > h;
            double r = moves ? g : v[3];
            s.line(5, -6, 0, 8, 0);
            rect(s, 1, -1, 0, 2.4, 1.4);
            s.text(0, .2, .7, n(v[0]) + " kg", 0);
            arrow(s, 3, 1.4, .7, 1.4 + 4 * v[3] / m, .7, .3, "F", 1);
            arrow(s, 4, -1, .15, -1 - 4 * r / m, .15, .3, null, 0);
            s.text(4, -1 - 4 * r / m, .75, "F_R", 0);
            arrow(s, 2, .2, 0, .2, -1.6, .3, "F_N", 1);
            s.view(-7, -2.3, 8, 2.6);
            return "F_N = m · g = " + n(fn) + " N (waagrechte Fläche)\n\ngrößte Haftreibung: µ_H · F_N = " + n(h) + " N\nGleitreibung: µ_G · F_N = " + n(g) + " N\n\n"
                    + (moves ? "Die Zugkraft ist größer als die Haftreibung: Der Körper rutscht.\nBeschleunigung a = (F − F_R) / m = " + n((v[3] - g) / v[0]) + " m/s²" : "Der Körper bleibt liegen. Zum Losreißen braucht es mehr als " + n(h) + " N.")
                    + (v[2] > v[1] ? "\n\n(µ_G kann nicht größer sein als µ_H, gerechnet wird mit µ_H.)" : "")
                    + "\n\nTypische Haftzahlen: Gummi auf trockenem Asphalt 0,8 · Holz auf Holz 0,5 · Stahl auf Stahl 0,15 · Stahl auf Eis 0,03";
        });

        t(ME, 7, "Schiefe Ebene", "Auf einer schiefen Ebene teilt sich die Gewichtskraft auf:\n\nHangabtriebskraft  F_H = F_G · sin α = F_G · h / l   (den Hang hinunter)\nNormalkraft  F_N = F_G · cos α = F_G · b / l   (auf die Unterlage)\n\n"
                + "Je steiler der Hang, desto größer der Hangabtrieb. Der Körper rutscht, wenn tan α größer ist als die Haftzahl µ.",
                ps(p("Masse m in kg", .1, 5000, 1, 10), p("Winkel α in °", 0, 89, 1, 30), p("Haftzahl µ", 0, 1.5, .01, .3)), (v, s) -> {
            double w = Math.toRadians(v[1]), f = v[0] * G, fh = f * Math.sin(w), fn = f * Math.cos(w), c = Math.cos(w), d = Math.sin(w), l = 8;
            s.poly(5, 0, 0, l * c, 0, l * c, l * d);
            s.line(0, Scene.arc(0, 0, 1.6, 0, v[1]));
            s.text(0, 1.9 * Math.cos(w / 2), 1.9 * Math.sin(w / 2), "α", 1);
            double x = 4.5 * c, y = 4.5 * d, a = 1;
            s.poly(1, x - a * c, y - a * d, x + a * c, y + a * d, x + a * c - 1.2 * d, y + a * d + 1.2 * c, x - a * c - 1.2 * d, y - a * d + 1.2 * c);
            double mx = x - .6 * d, my = y + .6 * c, k = 4;
            arrow(s, 0, mx, my, mx, my - k, .3, "F_G", 1);
            arrow(s, 4, mx, my, mx - k * d * c, my - k * d * d, .3, d > .05 ? "F_H" : null, -1);
            arrow(s, 2, mx, my, mx + k * c * d, my - k * c * c, .3, "F_N", 1);
            s.fit();
            return "F_G = m · g = " + n(f) + " N\nF_H = F_G · sin " + n(v[1]) + "° = " + n(fh) + " N\nF_N = F_G · cos " + n(v[1]) + "° = " + n(fn) + " N\n\nSteigung: tan α = " + n(Math.tan(w) * 100) + " %\ngrößte Haftreibung: µ · F_N = " + n(v[2] * fn) + " N\n→ "
                    + (fh > v[2] * fn ? "Der Körper rutscht." : "Der Körper bleibt liegen.") + "\nGrenzwinkel: arctan µ = " + n(Math.toDegrees(Math.atan(v[2]))) + "°";
        });

        t(ME, 8, "Hookesches Gesetz", "Eine Feder dehnt sich im gleichen Verhältnis wie die Kraft, die an ihr zieht – doppelte Kraft, doppelte Dehnung:\n\nF = D · s\n\nD ist die Federkonstante (Federhärte) in N/m. Das gilt nur, solange die Feder nicht überdehnt wird.",
                ps(p("Federkonstante D in N/m", 1, 10000, 5, 100), p("Kraft F in N", 0, 1000, 1, 15)), (v, s) -> {
            double x = v[1] / v[0], l = 2 + 4 * x / (x + .15);
            ceiling(s, -1, 1, 8);
            spring(s, 5, 0, 8, 6, .4);
            ceiling(s, 3, 5, 8);
            spring(s, 1, 4, 8, 8 - l, .4);
            rect(s, 1, 3.5, 7.2 - l, 1, .8);
            s.dash(5, 0, 6, 6.5, 6);
            s.line(3, 6.2, 6, 6.2, 8 - l);
            s.text(3, 6.2, (14 - l) / 2, "s = " + si(x, "m"), 1);
            arrow(s, 4, 4, 7.2 - l, 4, 5.6 - l, .3, "F", -1);
            s.view(-2, -.8, 10, 8.8);
            return "s = F / D = " + n(v[1]) + " N / " + n(v[0]) + " N/m = " + n(x) + " m = " + n(x * 100) + " cm\n\nGespeicherte Energie: E = ½ · D · s² = " + n(.5 * v[0] * x * x) + " J\n\nUmgestellt:  F = D · s     D = F / s";
        });

        t(ME, 9, "Drehmoment", "Das Drehmoment M beschreibt, wie stark eine Kraft einen Körper dreht:\n\nM = F · l     (Kraft senkrecht zum Hebelarm)\n\nEinheit: Newtonmeter (Nm). Ein längerer Schraubenschlüssel spart Kraft. Zieht die Kraft schräg, zählt nur der senkrechte Anteil: M = F · l · sin α.",
                ps(p("Kraft F in N", 0, 5000, 5, 200), p("Hebelarm l in m", .01, 10, .01, .3), p("Winkel α in °", 0, 180, 1, 90)), (v, s) -> {
            double m = v[0] * v[1] * Math.sin(Math.toRadians(v[2])), w = Math.toRadians(180 - v[2]);
            s.circle(5, 0, 0, .7);
            s.dot(0, 0, 0, null);
            s.line(1, 0, 0, 6, 0);
            s.text(1, 3, .5, "l = " + n(v[1]) + " m", 0);
            arrow(s, 4, 6, 0, 6 + 3 * Math.cos(w), 3 * Math.sin(w), .35, "F = " + n(v[0]) + " N", 1);
            s.line(3, Scene.arc(0, 0, 1.6, 20, 20 + Math.min(300, 40 + Math.abs(m))));
            s.view(-2.5, -2.3, 12, 4);
            return "M = F · l · sin α = " + n(v[0]) + " N · " + n(v[1]) + " m · " + n(Math.sin(Math.toRadians(v[2]))) + " = " + n(m) + " Nm\n\nFür dasselbe Drehmoment mit doppeltem Hebelarm genügt die halbe Kraft.\nRadschrauben am Auto: meist 100 bis 140 Nm.";
        });

        t(ME, 9, "Hebelgesetz", "Ein Hebel ist im Gleichgewicht, wenn die Drehmomente links und rechts gleich sind:\n\nF₁ · l₁ = F₂ · l₂\n\n„Kraft mal Kraftarm gleich Last mal Lastarm.“ Was man an Kraft spart, muss man an Weg zulegen. Beispiele: Wippe, Schere, Zange, Schubkarre.",
                ps(p("Kraft F₁ in N", 0, 5000, 5, 100), p("Arm l₁ in m", .1, 20, .1, 2), p("Kraft F₂ in N", 0, 5000, 5, 50), p("Arm l₂ in m", .1, 20, .1, 4)), (v, s) -> {
            double a = v[0] * v[1], b = v[2] * v[3], k = 8 / (v[1] + v[3]), tilt = Math.max(-.25, Math.min(.25, (a - b) / Math.max(1, a + b))), x = -v[1] * k, y = v[3] * k, m = Math.max(1, Math.max(v[0], v[2]));
            if (Math.abs(a - b) < 1e-9 * Math.max(1, a)) tilt = 0;
            s.poly(5, -.6, -1.4, .6, -1.4, 0, 0);
            s.line(0, x, x * tilt, y, y * tilt);
            arrow(s, 2, x, x * tilt, x, x * tilt - 2.6 * v[0] / m, .3, "F₁", -1);
            arrow(s, 4, y, y * tilt, y, y * tilt - 2.6 * v[2] / m, .3, "F₂", 1);
            s.text(2, x / 2, x * tilt / 2 + .5, "l₁", 0);
            s.text(4, y / 2, y * tilt / 2 + .5, "l₂", 0);
            s.view(x - 1.6, -5, y + 1.6, 2.6);
            return "links: F₁ · l₁ = " + n(a) + " Nm\nrechts: F₂ · l₂ = " + n(b) + " Nm\n\n" + (tilt == 0 ? "Gleichgewicht." : a > b ? "Der Hebel kippt nach links." : "Der Hebel kippt nach rechts.")
                    + "\n\nGleichgewicht wäre bei\nF₂ = F₁ · l₁ / l₂ = " + n(a / v[3]) + " N" + (v[2] > 0 ? "   oder   l₂ = F₁ · l₁ / F₂ = " + n(a / v[2]) + " m" : "");
        });

        t(ME, 9, "Druck", "Druck ist Kraft je Fläche:\n\np = F / A\n\nEinheit: Pascal, 1 Pa = 1 N/m². 100 000 Pa = 1 bar, etwa der Luftdruck. Dieselbe Kraft auf kleiner Fläche ergibt großen Druck (Nadel, Messer), auf großer Fläche kleinen Druck (Ski, Schneeschuh).",
                ps(p("Kraft F in N", 0, 100000, 10, 700), p("Fläche A in cm²", .01, 100000, 1, 400)), (v, s) -> {
            double q = v[0] / (v[1] / 1e4), w = Math.max(.15, Math.min(8, Math.sqrt(v[1]) / 5));
            s.line(5, -6, 0, 6, 0);
            rect(s, 1, -w / 2, 0, w, .7);
            arrow(s, 4, 0, 4, 0, .75, .4, null, 0);
            s.text(4, .2, 3.4, "F = " + n(v[0]) + " N", 1);
            s.text(1, w / 2, .35, "A = " + n(v[1]) + " cm²", 1);
            for (int i = 0; i < 7; i++) arrow(s, 2, w * (i / 6. - .5), 0, w * (i / 6. - .5), -1.2, .2, null, 0);
            s.view(-6, -1.8, 7.5, 4.5);
            return "p = F / A = " + n(v[0]) + " N / " + n(v[1] / 1e4) + " m² = " + si(q, "Pa") + "\n  = " + n(q / 1e5) + " bar = " + n(q / 100) + " hPa\n\nUmgestellt:  F = p · A     A = F / p\n\nZum Vergleich: Autoreifen 2,3 bar · Fahrradreifen 4 bar · Normaldruck der Luft 1013 hPa";
        });

        t(ME, 9, "Schweredruck", "In einer Flüssigkeit drückt das Gewicht der Säule darüber. Der Schweredruck wächst mit der Tiefe, die Form des Gefäßes spielt keine Rolle:\n\np = ρ · g · h\n\nIn Wasser nimmt der Druck je 10 m Tiefe um rund 1 bar zu. Für den Gesamtdruck kommt der Luftdruck dazu.",
                ps(p("Tiefe h in m", 0, 11000, .5, 10), p("Dichte ρ in kg/m³", 1, 14000, 10, 1000)), (v, s) -> {
            double q = v[1] * G * v[0], h = 5 * v[0] / (v[0] + 8);
            s.poly(2, 0, 0, 6, 0, 6, 6, 0, 6);
            s.line(0, 0, 7, 0, 0, 6, 0, 6, 7);
            s.line(1, 3, 6, 3, 6 - h);
            s.dot(4, 3, 6 - h, null);
            s.text(1, 3, 6 - h / 2, "h = " + n(v[0]) + " m", 1);
            s.text(4, 3, 6 - h - .5, "p = " + si(q, "Pa"), 0);
            s.view(-2, -.6, 8, 7.3);
            return "p = ρ · g · h = " + n(v[1]) + " · 9,81 · " + n(v[0]) + " = " + si(q, "Pa") + " = " + n(q / 1e5) + " bar\n\nmit Luftdruck (1,013 bar): " + n(q / 1e5 + 1.01325) + " bar\nKraft auf 1 cm²: " + n(q / 1e4) + " N\n\nDichten in kg/m³: Süßwasser 1000, Meerwasser 1025, Öl 900, Quecksilber 13 595";
        });

        t(ME, 10, "Auftrieb in Flüssigkeiten", "Auf die Unterseite eines eingetauchten Körpers drückt mehr als auf die Oberseite, weil sie tiefer liegt. Der Unterschied ist der Auftrieb:\n\nF_A = ρ_Fl · g · V\n\nV ist das verdrängte Volumen. Der Auftrieb ist so groß wie das Gewicht der verdrängten Flüssigkeit (Archimedes).",
                ps(p("Volumen V in dm³", .01, 10000, .5, 20), p("Dichte ρ_Fl in kg/m³", 1, 14000, 10, 1000)), (v, s) -> {
            double f = v[1] * G * v[0] / 1000, a = 1 + 2 * Math.cbrt(v[0]) / (Math.cbrt(v[0]) + 3);
            s.poly(2, 0, 0, 7, 0, 7, 6, 0, 6);
            s.line(0, 0, 7, 0, 0, 7, 0, 7, 7);
            rect(s, 1, 3.5 - a / 2, 2.4 - a / 2, a, a);
            for (int i = -1; i <= 1; i++) {
                arrow(s, 5, 3.5 + i * a / 3, 3.2 + a / 2, 3.5 + i * a / 3, 2.4 + a / 2, .2, null, 0);
                arrow(s, 5, 3.5 + i * a / 3, .5, 3.5 + i * a / 3, 2.4 - a / 2, .2, null, 0);
            }
            arrow(s, 4, 3.5, 2.4, 3.5, 5.6, .35, "F_A = " + n(f) + " N", 1);
            s.view(-1.5, -.5, 8.5, 7.3);
            return "F_A = ρ_Fl · g · V = " + n(v[1]) + " · 9,81 · " + n(v[0] / 1000) + " m³ = " + n(f) + " N\n\nDer Körper wirkt eingetaucht um " + n(f / G) + " kg leichter.\nverdrängte Flüssigkeit: " + n(v[0]) + " Liter = " + n(v[0] * v[1] / 1000) + " kg";
        });

        t(ME, 10, "Körper in Flüssigkeiten", "Ob ein Körper schwimmt, entscheidet der Vergleich der Dichten:\n\n• ρ_K < ρ_Fl: steigt auf und schwimmt\n• ρ_K = ρ_Fl: schwebt\n• ρ_K > ρ_Fl: sinkt\n\nBeim Schwimmen taucht er so weit ein, dass Auftrieb und Gewicht gleich sind: h_ein / h = ρ_K / ρ_Fl.",
                ps(p("Dichte Körper in kg/m³", 1, 22000, 10, 700), p("Dichte Flüssigkeit in kg/m³", 1, 14000, 10, 1000), p("Höhe h in cm", .1, 1000, 1, 20)), (v, s) -> {
            double q = v[0] / v[1], y = q < 1 ? 6 - 2 * q : q == 1 ? 2.2 : 0;
            s.poly(2, 0, 0, 7, 0, 7, 6, 0, 6);
            s.line(0, 0, 8, 0, 0, 7, 0, 7, 8);
            rect(s, 1, 2.2, y, 2.6, 2);
            double cy = y + 1;
            arrow(s, 4, 3.2, cy, 3.2, cy - 1.8, .3, "F_G", -1);
            arrow(s, 3, 3.8, cy, 3.8, cy + (q > 1 ? 1.8 / q : 1.8), .3, "F_A", 1);
            s.view(-1.5, -1.6, 8.5, 8.8);
            return "ρ_K = " + n(v[0]) + ",  ρ_Fl = " + n(v[1]) + " kg/m³\n\n" + (q < 1 ? "Der Körper schwimmt.\nEingetaucht: " + n(q * 100) + " % = " + n(q * v[2]) + " cm von " + n(v[2]) + " cm\nÜber der Oberfläche: " + n((1 - q) * v[2]) + " cm"
                    : q == 1 ? "Der Körper schwebt." : "Der Körper sinkt.\nEr wiegt eingetaucht noch " + n((1 - 1 / q) * 100) + " % seines Gewichts.") + "\n\nEis (917) in Meerwasser (1025): rund 89 % liegen unter Wasser.";
        });
    }

    // ------------------------------------------------------------------ 5 Elektrizitätslehre – Grundlagen

    static void electricity() {
        double e = 1.602176634e-19;

        t(EL, 25, "Ladung", "Elektrische Ladung Q gibt es positiv und negativ. Gleiche Ladungen stoßen sich ab, verschiedene ziehen sich an.\n\nEinheit: Coulomb, 1 C = 1 As. Die kleinste freie Ladung ist die Elementarladung e = 1,602 · 10⁻¹⁹ C. Jede Ladung ist ein Vielfaches davon:\n\nQ = N · e = I · t",
                ps(p("Strom I in A", 0, 1000, .1, 2), p("Zeit t in s", 0, 86400, 1, 10)), (v, s) -> {
            double q = v[0] * v[1];
            s.line(5, 0, 0, 10, 0);
            s.line(5, 0, 3, 10, 3);
            int k = (int) Math.min(18, Math.ceil(Math.sqrt(q)));
            for (int i = 0; i < k; i++) {
                double x = .6 + (i * 3.7) % 9, y = .5 + (i * 1.3) % 2.1;
                s.circle(2, x, y, .28);
                s.line(2, x - .14, y, x + .14, y);
            }
            arrow(s, 4, 3, 3.9, 7, 3.9, .3, "Elektronen", 1);
            s.view(-.5, -.8, 11, 4.8);
            return "Q = I · t = " + n(v[0]) + " A · " + n(v[1]) + " s = " + n(q) + " C = " + n(q / 3600) + " Ah\n\nAnzahl der Elektronen: N = Q / e = " + n(q / e) + "\n\n1 Ah = 3600 C. Ein Handy-Akku mit 5000 mAh enthält 18 000 C.";
        });

        t(EL, 25, "Stromstärke", "Die Stromstärke I sagt, wie viel Ladung je Sekunde durch einen Leiter fließt:\n\nI = Q / t\n\nEinheit: Ampere, 1 A = 1 C/s. Die technische Stromrichtung geht von Plus nach Minus, die Elektronen bewegen sich umgekehrt.",
                ps(p("Ladung Q in C", 0, 100000, 1, 120), p("Zeit t in s", .1, 86400, 1, 60)), (v, s) -> {
            double i = v[0] / v[1];
            plot(s, -v[1] * .08, v[1] * 1.2, -Math.max(1, v[0]) * .12, Math.max(1, v[0]) * 1.2);
            s.func(1, x -> x < 0 ? Double.NaN : i * x);
            s.dash(5, v[1], 0, v[1], v[0], 0, v[0]);
            s.dot(4, v[1], v[0], "Q = " + n(v[0]) + " C");
            return "I = Q / t = " + n(v[0]) + " C / " + n(v[1]) + " s = " + si(i, "A") + "\n\nBild: Ladung über der Zeit, die Steigung ist die Stromstärke.\n\nZum Vergleich: LED 20 mA · Wasserkocher 9 A · Haussicherung 16 A";
        });

        t(EL, 25, "Ohmsches Gesetz", "Bei einem ohmschen Widerstand wächst der Strom im gleichen Verhältnis wie die Spannung:\n\nU = R · I     R = U / I     I = U / R\n\nEinheit des Widerstands: Ohm, 1 Ω = 1 V/A. Der Kehrwert G = 1/R heißt Leitwert (Siemens, S).",
                ps(p("Spannung U in V", 0, 1000, .5, 12), p("Widerstand R in Ω", .1, 1000000, 1, 100)), (v, s) -> {
            double i = v[0] / v[1];
            s.line(0, 0, 1.7, 0, 0, 7, 0, 7, 1);
            s.line(0, 7, 3, 7, 4, 0, 4, 0, 2.3);
            source(s, 0, 2, "U = " + n(v[0]) + " V");
            resV(s, 1, 7, 2, "R = " + si(v[1], "Ω"), 1);
            s.line(0, 7, 2.8, 7, 3);
            arrow(s, 4, 2, 4, 4.6, 4, .35, null, 0);
            s.text(4, 3.4, 4.6, "I = " + si(i, "A"), 0);
            s.view(-3.5, -.8, 11, 5.3);
            return "I = U / R = " + n(v[0]) + " V / " + n(v[1]) + " Ω = " + si(i, "A") + "\n\nLeitwert: G = 1 / R = " + si(1 / v[1], "S") + "\nLeistung: P = U · I = " + si(v[0] * i, "W") + "\n\nDoppelte Spannung → doppelter Strom, doppelter Widerstand → halber Strom.";
        });

        t(EL, 25, "Spannung und Strom", "Die Spannung U treibt den Strom an. Sie sagt, wie viel Energie W jede Ladung mitbekommt:\n\nU = W / Q     Einheit: Volt, 1 V = 1 J/C\n\nIm I-U-Diagramm ergibt ein ohmscher Widerstand eine Gerade durch den Ursprung. Je kleiner R, desto steiler ist sie.",
                ps(p("Spannung U in V", 0, 400, .5, 12), p("Widerstand R₁ in Ω", .1, 10000, 1, 20), p("Widerstand R₂ in Ω", .1, 10000, 1, 60)), (v, s) -> {
            double a = v[0] / v[1], b = v[0] / v[2], x = Math.max(1, v[0]), y = Math.max(1e-6, Math.max(a, b));
            plot(s, -x * .1, x * 1.3, -y * .12, y * 1.25);
            s.func(1, u -> u < 0 ? Double.NaN : u / v[1]);
            s.func(2, u -> u < 0 ? Double.NaN : u / v[2]);
            s.dash(5, v[0], 0, v[0], Math.max(a, b));
            s.dot(1, v[0], a, "R₁");
            s.dot(2, v[0], b, "R₂");
            return "I₁ = U / R₁ = " + si(a, "A") + "\nI₂ = U / R₂ = " + si(b, "A") + "\n\nEnergie je Coulomb: " + n(v[0]) + " J\n\nBild: waagrecht die Spannung in Volt, senkrecht der Strom in Ampere.";
        });

        t(EL, 26, "Reihenschaltung (2 Widerstände)", "Hintereinander geschaltet fließt überall derselbe Strom, die Spannung teilt sich auf:\n\nR = R₁ + R₂\nI = I₁ = I₂\nU = U₁ + U₂     U₁ / U₂ = R₁ / R₂\n\nAm größeren Widerstand liegt die größere Spannung. Wird der Kreis irgendwo unterbrochen, ist alles aus.",
                ps(p("Spannung U in V", 0, 1000, .5, 12), p("R₁ in Ω", .1, 100000, 1, 100), p("R₂ in Ω", .1, 100000, 1, 200)), (v, s) -> {
            double r = v[1] + v[2], i = v[0] / r;
            s.line(0, 0, 1.7, 0, 0, 9, 0, 9, 4, 7.3, 4);
            s.line(0, 5.7, 4, 3.8, 4);
            s.line(0, 2.2, 4, 0, 4, 0, 2.3);
            source(s, 0, 2, "U = " + n(v[0]) + " V");
            resH(s, 1, 3, 4, "R₁ = " + si(v[1], "Ω"));
            resH(s, 2, 6.5, 4, "R₂ = " + si(v[2], "Ω"));
            s.text(1, 3, 3.2, "U₁ = " + si(i * v[1], "V"), 0);
            s.text(2, 6.5, 3.2, "U₂ = " + si(i * v[2], "V"), 0);
            arrow(s, 4, 6, 0, 3.5, 0, .35, null, 0);
            s.text(4, 4.8, .6, "I = " + si(i, "A"), 0);
            s.view(-3.5, -.6, 10, 5.4);
            return "R = R₁ + R₂ = " + n(r) + " Ω\nI = U / R = " + si(i, "A") + "\n\nU₁ = R₁ · I = " + si(i * v[1], "V") + "\nU₂ = R₂ · I = " + si(i * v[2], "V") + "\nProbe: U₁ + U₂ = " + n(i * r) + " V";
        });

        t(EL, 27, "Parallelschaltung (2 Widerstände)", "Nebeneinander geschaltet liegt überall dieselbe Spannung an, der Strom teilt sich auf:\n\n1/R = 1/R₁ + 1/R₂     R = R₁ · R₂ / (R₁ + R₂)\nU = U₁ = U₂\nI = I₁ + I₂     I₁ / I₂ = R₂ / R₁\n\nDer Gesamtwiderstand ist kleiner als der kleinste Einzelwiderstand. So sind alle Steckdosen im Haus geschaltet.",
                ps(p("Spannung U in V", 0, 1000, .5, 12), p("R₁ in Ω", .1, 100000, 1, 100), p("R₂ in Ω", .1, 100000, 1, 200)), (v, s) -> {
            double r = v[1] * v[2] / (v[1] + v[2]), a = v[0] / v[1], b = v[0] / v[2];
            s.line(0, 0, 1.7, 0, 0, 7.5, 0, 7.5, 1.2);
            s.line(0, 7.5, 2.8, 7.5, 4, 0, 4, 0, 2.3);
            s.line(0, 4, 0, 4, 1.2);
            s.line(0, 4, 2.8, 4, 4);
            s.dot(0, 4, 0, null);
            s.dot(0, 4, 4, null);
            source(s, 0, 2, "U = " + n(v[0]) + " V");
            resV(s, 1, 4, 2, si(v[1], "Ω"), -1);
            resV(s, 2, 7.5, 2, si(v[2], "Ω"), -1);
            arrow(s, 1, 4.25, 3.9, 4.25, 3, .25, null, 0);
            s.text(1, 4.3, 3.4, "I₁ = " + si(a, "A"), 1);
            arrow(s, 2, 7.75, 3.9, 7.75, 3, .25, null, 0);
            s.text(2, 7.8, 3.4, "I₂ = " + si(b, "A"), 1);
            arrow(s, 4, 1, 4, 2.6, 4, .3, null, 0);
            s.text(4, 1.9, 4.5, "I = " + si(a + b, "A"), 0);
            s.view(-3.3, -.6, 12.4, 5.2);
            return "R = R₁ · R₂ / (R₁ + R₂) = " + n(r) + " Ω\n\nI₁ = U / R₁ = " + si(a, "A") + "\nI₂ = U / R₂ = " + si(b, "A") + "\nI = I₁ + I₂ = " + si(a + b, "A") + "\nProbe: U / R = " + si(v[0] / r, "A");
        });

        MathTopics.Param[] many = ps(p("Spannung U in V", 0, 1000, .5, 24), p("R₁ in Ω", .1, 100000, 1, 100), p("R₂ in Ω", .1, 100000, 1, 220), p("R₃ in Ω (0 = fehlt)", 0, 100000, 1, 330), p("R₄ in Ω (0 = fehlt)", 0, 100000, 1, 0));

        t(EL, 27, "Reihenschaltung (n Widerstände)", "Beliebig viele Widerstände hintereinander werden einfach addiert:\n\nR = R₁ + R₂ + R₃ + …\nI ist überall gleich.\nU = U₁ + U₂ + U₃ + …     Uₖ = Rₖ · I", many, (v, s) -> {
            double r = 0;
            for (int i = 1; i < 5; i++) r += v[i];
            double cur = v[0] / r, x = 0;
            StringBuilder b = new StringBuilder("R = " + n(r) + " Ω\nI = U / R = " + si(cur, "A") + "\n");
            for (int i = 1; i < 5; i++) {
                if (v[i] == 0) continue;
                double w = 10 * v[i] / r;
                rect(s, i, x, 0, w, 1.5);
                if (w > .8) s.text(i, x + w / 2, w > 2 ? 2 : i % 2 == 0 ? 2 : -.5, "U" + (char) ('₀' + i) + " = " + si(cur * v[i], "V"), 0);
                x += w;
                b.append("\nU").append((char) ('₀' + i)).append(" = ").append(n(v[i])).append(" Ω · I = ").append(si(cur * v[i], "V"));
            }
            s.view(-.8, -1.6, 10.8, 3);
            return b + "\n\nBild: So teilt sich die Spannung auf.";
        });

        t(EL, 27, "Parallelschaltung (n Widerstände)", "Bei beliebig vielen Widerständen nebeneinander addieren sich die Kehrwerte (Leitwerte):\n\n1/R = 1/R₁ + 1/R₂ + 1/R₃ + …\nU ist überall gleich.\nI = I₁ + I₂ + I₃ + …     Iₖ = U / Rₖ\n\nn gleiche Widerstände ergeben zusammen R₁ / n.", many, (v, s) -> {
            double g = 0, x = 0;
            for (int i = 1; i < 5; i++) if (v[i] > 0) g += 1 / v[i];
            StringBuilder b = new StringBuilder("1/R = " + n(g) + " S\nR = " + n(1 / g) + " Ω\nI = U / R = " + si(v[0] * g, "A") + "\n");
            for (int i = 1; i < 5; i++) {
                if (v[i] == 0) continue;
                double w = 10 / v[i] / g;
                rect(s, i, x, 0, w, 1.5);
                if (w > .8) s.text(i, x + w / 2, w > 2 ? 2 : i % 2 == 0 ? 2 : -.5, "I" + (char) ('₀' + i) + " = " + si(v[0] / v[i], "A"), 0);
                x += w;
                b.append("\nI").append((char) ('₀' + i)).append(" = U / ").append(n(v[i])).append(" Ω = ").append(si(v[0] / v[i], "A"));
            }
            s.view(-.8, -1.6, 10.8, 3);
            return b + "\n\nBild: So teilt sich der Strom auf.";
        });

        t(EL, 28, "Widerstand und Temperatur", "Der Widerstand von Metallen steigt mit der Temperatur (Kaltleiter):\n\nΔR = α · ΔT · R₂₀\nR = R₂₀ · (1 + α · ΔT)     ΔT = T − 20 °C\n\nα ist der Temperaturbeiwert: Kupfer 0,0039 · Aluminium 0,0040 · Wolfram 0,0045 · Konstantan fast 0 (je Kelvin). Halbleiter haben ein negatives α (Heißleiter).",
                ps(p("R₂₀ in Ω", .1, 100000, 1, 100), p("Beiwert α · 1000 in 1/K", -50, 50, .1, 3.9), p("Temperatur T in °C", -200, 1000, 1, 80)), (v, s) -> {
            double a = v[1] / 1000, r = v[0] * (1 + a * (v[2] - 20)), x0 = Math.min(-20, v[2] - 20), x1 = Math.max(120, v[2] + 20), y0 = v[0] * (1 + a * (x0 - 20)), y1 = v[0] * (1 + a * (x1 - 20)), lo = Math.min(0, Math.min(y0, y1)), hi = Math.max(y0, y1);
            plot(s, x0, x1, lo - (hi - lo) * .05, hi + (hi - lo) * .15);
            s.func(1, x -> v[0] * (1 + a * (x - 20)));
            s.dot(3, 20, v[0], "20 °C");
            s.dot(4, v[2], r, n(r) + " Ω");
            return "ΔT = " + n(v[2]) + " − 20 = " + n(v[2] - 20) + " K\nΔR = α · ΔT · R₂₀ = " + n(r - v[0]) + " Ω\nR = " + n(r) + " Ω  (" + n(r / v[0] * 100) + " %)" + (r < 0 ? "\n\nNegativ kann ein Widerstand nicht werden: Die Formel gilt nur für mäßige Temperaturen." : "");
        });

        t(EL, 28, "Spezifischer Widerstand", "Der Widerstand eines Drahtes hängt von Material, Länge und Querschnitt ab:\n\nR = ρ · l / A\n\nDoppelte Länge → doppelter Widerstand, doppelter Querschnitt → halber Widerstand.\n\nρ in Ω·mm²/m: Silber 0,016 · Kupfer 0,0178 · Aluminium 0,028 · Eisen 0,1 · Konstantan 0,5",
                ps(p("ρ · 1000 in Ω·mm²/m", 1, 2000, .1, 17.8), p("Länge l in m", .1, 10000, 1, 50), p("Querschnitt A in mm²", .01, 500, .25, 1.5), p("Strom I in A", 0, 200, .5, 10)), (v, s) -> {
            double r = v[0] / 1000 * v[1] / v[2], h = .25 + 1.2 * Math.sqrt(v[2]) / (Math.sqrt(v[2]) + 2);
            s.poly(1, 0, -h, 9, -h, 9, h, 0, h);
            s.circle(1, 0, 0, h);
            s.text(1, 4.5, h + .6, "l = " + n(v[1]) + " m", 0);
            s.text(1, 0, -h - .6, "A = " + n(v[2]) + " mm²", 0);
            s.text(4, 5, 0, "R = " + si(r, "Ω"), 0);
            s.view(-2.5, -2.6, 10, 2.6);
            return "R = ρ · l / A = " + n(v[0] / 1000) + " · " + n(v[1]) + " / " + n(v[2]) + " = " + n(r) + " Ω\n\nDrahtdurchmesser: " + n(Math.sqrt(4 * v[2] / Math.PI)) + " mm\n\nBei " + n(v[3]) + " A:\nSpannungsverlust U = R · I = " + n(r * v[3]) + " V\nWärme P = R · I² = " + n(r * v[3] * v[3]) + " W\n(Bei einer Leitung mit Hin- und Rückleiter zählt die doppelte Länge.)";
        });

        t(EL, 28, "Spezifischer Leitwert", "Der spezifische Leitwert κ (Kappa, auch γ) ist der Kehrwert des spezifischen Widerstands. Er sagt, wie gut ein Material leitet:\n\nκ = 1 / ρ     R = l / (κ · A)\n\nIn m/(Ω·mm²): Silber 62 · Kupfer 56 · Gold 44 · Aluminium 36 · Eisen 10",
                ps(p("κ in m/(Ω·mm²)", .1, 70, .5, 56), p("Länge l in m", .1, 10000, 1, 50), p("Querschnitt A in mm²", .01, 500, .25, 1.5)), (v, s) -> {
            String[] name = {"Silber", "Kupfer", "Gold", "Alu", "Eisen", "Konst."};
            double[] kap = {62, 56, 44, 36, 10, 2};
            for (int i = 0; i < kap.length; i++) { rect(s, 5, i, 0, .7, kap[i]); s.text(5, i + .35, -4, name[i], 0); }
            rect(s, 1, 6.2, 0, .7, v[0]);
            s.text(1, 6.55, -4, "gewählt", 0);
            s.equal = false;
            s.view(-.4, -8, 7.3, 74);
            double r = v[1] / (v[0] * v[2]);
            return "ρ = 1 / κ = " + n(1 / v[0]) + " Ω·mm²/m\nR = l / (κ · A) = " + n(v[1]) + " / (" + n(v[0]) + " · " + n(v[2]) + ") = " + n(r) + " Ω\nLeitwert G = 1 / R = " + si(1 / r, "S");
        });

        t(EL, 28, "Messbereichserweiterung", "Ein Messwerk verträgt nur kleine Ströme. Für größere Werte hilft ein Zusatzwiderstand (n = Faktor der Erweiterung):\n\nSpannungsmesser: Vorwiderstand in Reihe     R_V = (n − 1) · R_i\nStrommesser: Nebenwiderstand (Shunt) parallel     R_N = R_i / (n − 1)\n\nDer Vorwiderstand nimmt die übrige Spannung auf, der Shunt leitet den übrigen Strom vorbei.",
                ps(p("Innenwiderstand R_i in Ω", .1, 1000000, 1, 100), p("Vollausschlag I_m in mA", .001, 1000, .1, 1), p("neuer Bereich in V", .001, 10000, 1, 10), p("neuer Bereich in A", .001, 1000, .1, 1)), (v, s) -> {
            double im = v[1] / 1000, um = v[0] * im, nu = v[2] / um, ni = v[3] / im;
            s.line(0, 0, 3.5, 1.2, 3.5);
            s.line(0, 2.8, 3.5, 5.1, 3.5);
            s.line(0, 6.9, 3.5, 8.5, 3.5);
            resH(s, 1, 2, 3.5, "R_V");
            s.circle(0, 6, 3.5, .9);
            s.text(0, 6, 3.5, "V", 0);
            s.line(0, 0, 0, 5.1, 0);
            s.line(0, 6.9, 0, 8.5, 0);
            s.circle(0, 6, 0, .9);
            s.text(0, 6, 0, "A", 0);
            s.line(0, 3.8, 0, 3.8, -1.6, 5.2, -1.6);
            s.line(0, 6.8, -1.6, 8, -1.6, 8, 0);
            rect(s, 2, 5.2, -1.85, 1.6, .5);
            s.text(2, 5, -2.3, "R_N", 0);
            s.view(-.5, -2.8, 9, 5);
            return "Messwerk: U_m = R_i · I_m = " + si(um, "V") + "\n\nAls Spannungsmesser bis " + n(v[2]) + " V:  n = " + n(nu) + "\n" + (nu <= 1 ? "kein Vorwiderstand nötig" : "R_V = (n − 1) · R_i = " + si((nu - 1) * v[0], "Ω"))
                    + "\n\nAls Strommesser bis " + n(v[3]) + " A:  n = " + n(ni) + "\n" + (ni <= 1 ? "kein Nebenwiderstand nötig" : "R_N = R_i / (n − 1) = " + si(v[0] / (ni - 1), "Ω"));
        });

        t(EL, 29, "Kirchhoffsche Gesetze", "Knotenregel: In einen Knoten fließt genauso viel Strom hinein wie heraus.   ΣI = 0\n\nMaschenregel: In einem geschlossenen Umlauf ist die Summe aller Spannungen null – die Quellenspannung verteilt sich auf die Verbraucher.   ΣU = 0\n\nDamit lässt sich jedes Netz aus Widerständen berechnen.",
                ps(p("I₁ hinein in A", -100, 100, .5, 5), p("I₂ hinein in A", -100, 100, .5, 3), p("I₃ heraus in A", -100, 100, .5, 2), p("Quelle U in V", 0, 1000, .5, 24), p("U₁ in V", 0, 1000, .5, 10)), (v, s) -> {
            double i4 = v[0] + v[1] - v[2];
            s.dot(0, 0, 0, null);
            boolean[] in = {v[0] >= 0, v[1] >= 0, v[2] < 0, i4 < 0};
            double[][] at = {{-4, 2}, {-4, -2}, {4, 2}, {4, -2}};
            String[] t = {"I₁ = " + n(v[0]), "I₂ = " + n(v[1]), "I₃ = " + n(v[2]), "I₄ = " + n(i4)};
            for (int i = 0; i < 4; i++) {
                int c = i == 3 ? 4 : i < 2 ? 2 : 3;
                double x = at[i][0], y = at[i][1];
                if (in[i]) arrow(s, c, x, y, x * .12, y * .12, .35, null, 0); else arrow(s, c, x * .12, y * .12, x, y, .35, null, 0);
                s.text(c, x, y, t[i] + " A", x < 0 ? -1 : 1);
            }
            s.view(-7.5, -3, 7.5, 3);
            return "Knoten: I₁ + I₂ = I₃ + I₄\nI₄ = " + n(v[0]) + " + " + MathTopics.k(v[1]) + " − " + MathTopics.k(v[2]) + " = " + n(i4) + " A" + (i4 < 0 ? "  (fließt in Wirklichkeit hinein)" : "")
                    + "\n\nMasche: U = U₁ + U₂\nU₂ = " + n(v[3]) + " − " + n(v[4]) + " = " + n(v[3] - v[4]) + " V";
        });

        t(EL, 29, "Spannungsteiler", "Zwei Widerstände in Reihe teilen eine Spannung im Verhältnis der Widerstände:\n\nunbelastet:  U₂ = U · R₂ / (R₁ + R₂)\n\nHängt am Ausgang ein Verbraucher R_L, liegt er parallel zu R₂. Dadurch sinkt die Ausgangsspannung:\n\nR₂L = R₂ · R_L / (R₂ + R_L)     U₂ = U · R₂L / (R₁ + R₂L)",
                ps(p("Spannung U in V", 0, 1000, .5, 12), p("R₁ in Ω", .1, 1000000, 10, 1000), p("R₂ in Ω", .1, 1000000, 10, 2000), p("Last R_L in Ω", .1, 1000000, 100, 10000)), (v, s) -> {
            double u = v[0] * v[2] / (v[1] + v[2]), p = v[2] * v[3] / (v[2] + v[3]), ul = v[0] * p / (v[1] + p);
            s.line(0, 0, 2.7, 0, 0, 7.5, 0, 7.5, .7);
            s.line(0, 0, 3.3, 0, 6, 4, 6, 4, 5.3);
            s.line(0, 4, 3.7, 4, 2.3);
            s.line(0, 4, .7, 4, 0);
            s.line(0, 4, 3, 7.5, 3, 7.5, 2.3);
            source(s, 0, 3, "U = " + n(v[0]) + " V");
            resV(s, 1, 4, 4.5, "R₁", -1);
            resV(s, 2, 4, 1.5, "R₂", -1);
            resV(s, 3, 7.5, 1.5, "R_L", 1);
            s.dot(4, 4, 3, null);
            s.text(4, 5.8, 3.5, "U₂ = " + si(ul, "V"), 0);
            s.view(-3.5, -.6, 9.5, 6.6);
            return "unbelastet: U₂ = " + n(v[0]) + " · " + n(v[2]) + " / " + n(v[1] + v[2]) + " = " + n(u) + " V\n\nmit Last:\nR₂L = " + n(p) + " Ω\nU₂ = " + n(ul) + " V  (" + n(u == 0 ? 0 : (1 - ul / u) * 100) + " % weniger)\nLaststrom: " + si(ul / v[3], "A") + "\n\nFaustregel: Die Last sollte mindestens zehnmal so groß sein wie R₂.";
        });
    }
}
