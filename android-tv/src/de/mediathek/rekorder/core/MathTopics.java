package de.mediathek.rekorder.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleUnaryOperator;

/**
 * Themen für „MATH“: kurze Erklärung, einstellbare Werte, Rechenweg und Zeichnung. Eigene Texte und Rechnungen; die Gliederung und
 * die Seitenzahlen folgen der Formelsammlung von Klemens Fersch (fersch.de).
 */
public final class MathTopics {
    private MathTopics() {}

    public static final String[] CHAPTERS = {"1 Algebra", "2 Geometrie", "3 Funktionen", "4 Mechanik", "5 Elektrizität"};
    public static final String PDF = "https://www.fersch.de/pdfdoc/Mathematik.pdf";
    /** Vor Seite 1 der Formelsammlung liegen Titel und Inhaltsverzeichnis. */
    public static final int PDF_OFFSET = 4;
    /** Formelsammlung Physik desselben Autors für „4 Mechanik“ und „5 Elektrizität“; dort ist die gedruckte Seitenzahl die PDF-Seite. */
    public static final String PDF_PHYSICS = "https://www.fersch.de/pdfdoc/Physik.pdf";
    public static final int PHYSICS = 3;

    public static String pdf(int chapter) { return chapter >= PHYSICS ? PDF_PHYSICS : PDF; }

    public static int pdfPage(Topic t) { return t.chapter >= PHYSICS ? t.page : t.page + PDF_OFFSET; }

    public static final class Param {
        public final String name;
        public final double min, max, step, def;
        Param(String n, double min, double max, double step, double def) { name = n; this.min = min; this.max = max; this.step = step; this.def = def; }
    }

    interface Calc { String run(double[] v, Scene s); }

    public static final class Topic {
        public int chapter, page;
        public String title, theory;
        public Param[] params;
        /** Eigener Term statt fester Funktion. */
        public boolean term;
        Calc calc;

        /** Rechenweg/Ergebnis; füllt die Zeichnung. */
        public String solve(double[] v, Scene s) { return calc.run(v, s); }
    }

    // ------------------------------------------------------------------ Hilfen

    static Param p(String n, double min, double max, double step, double def) { return new Param(n, min, max, step, def); }

    static Param[] ps(Param... p) { return p; }

    /** Zahl mit höchstens 4 Nachkommastellen, deutsch. */
    public static String n(double x) {
        if (Double.isNaN(x)) return "nicht definiert";
        if (Double.isInfinite(x)) return x > 0 ? "∞" : "−∞";
        if (x != 0 && (Math.abs(x) >= 1e12 || Math.abs(x) < 5e-5)) {
            String[] e = String.format(Locale.GERMAN, "%.4e", x).split("e");
            return e[0].replaceAll(",?0+$", "").replace('-', '−') + "·10^" + Integer.parseInt(e[1].replace("+", ""));
        }
        String s = String.format(Locale.GERMAN, "%.4f", x).replaceAll("0+$", "").replaceAll(",$", "");
        return s.equals("-0") ? "0" : s.replace('-', '−');
    }

    /** In Klammern, wenn negativ. */
    static String k(double x) { return x < 0 ? "(" + n(x) + ")" : n(x); }

    /** „ + 3“ bzw. „ − 3“. */
    private static String pm(double x) { return (x < 0 ? " − " : " + ") + n(Math.abs(x)); }

    /** Term mit Vorzeichen: pm(−1, "x") → „ − x“, 0 → leer. */
    private static String pm(double c, String x) { return c == 0 ? "" : (c < 0 ? " − " : " + ") + (Math.abs(c) == 1 ? "" : n(Math.abs(c))) + x; }

    private static String co(double c, String x) { return c == 1 ? x : c == -1 ? "−" + x : n(c) + x; }

    /** Summe a·x² + b·x + c ohne überflüssige Glieder. */
    static String polyText(double... c) {
        String[] x = {"", "x", "x²", "x³", "x⁴"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < c.length; i++) {
            int e = c.length - 1 - i;
            if (c[i] == 0) continue;
            if (e == 0) b.append(b.length() == 0 ? n(c[i]) : pm(c[i]));
            else b.append(b.length() == 0 ? co(c[i], x[e]) : pm(c[i], x[e]));
        }
        return b.length() == 0 ? "0" : b.toString();
    }

    static long gcd(long a, long b) {
        a = Math.abs(a); b = Math.abs(b);
        while (b != 0) { long t = a % b; a = b; b = t; }
        return a;
    }

    static String primes(long x) {
        StringBuilder b = new StringBuilder();
        long r = x;
        for (long d = 2; d * d <= r; d++) {
            int e = 0;
            while (r % d == 0) { r /= d; e++; }
            if (e > 0) b.append(b.length() > 0 ? " · " : "").append(d).append(e > 1 ? sup(e) : "");
        }
        if (r > 1 || b.length() == 0) b.append(b.length() > 0 ? " · " : "").append(r);
        return b.toString();
    }

    static String sup(long e) {
        StringBuilder b = new StringBuilder();
        for (char c : String.valueOf(e).toCharArray()) b.append(c == '-' ? '⁻' : "⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(c - '0'));
        return b.toString();
    }

    private static String frac(long a, long b) {
        long g = Math.max(1, gcd(a, b));
        if (b < 0) g = -g;
        a /= g; b /= g;
        return (b == 1 ? String.valueOf(a) : a + "/" + b).replace('-', '−');
    }

    /** Reelle Lösungen von ax² + bx + c = 0. */
    static double[] roots2(double a, double b, double c) {
        if (a == 0) return b == 0 ? new double[0] : new double[]{-c / b + 0.0};
        double d = b * b - 4 * a * c;
        if (d < 0) return new double[0];
        if (d == 0) return new double[]{-b / (2 * a) + 0.0};
        double w = Math.sqrt(d), x = (-b - w) / (2 * a) + 0.0, y = (-b + w) / (2 * a) + 0.0;
        return new double[]{Math.min(x, y), Math.max(x, y)};
    }

    /** Reelle Lösungen von ax³ + bx² + cx + d = 0. */
    static double[] roots3(double a, double b, double c, double d) {
        if (a == 0) return roots2(b, c, d);
        double p = (3 * a * c - b * b) / (3 * a * a), q = (2 * b * b * b - 9 * a * b * c + 27 * a * a * d) / (27 * a * a * a), s = -b / (3 * a);
        double disc = q * q / 4 + p * p * p / 27;
        if (Math.abs(p) < 1e-12 && Math.abs(q) < 1e-12) return new double[]{s};
        if (Math.abs(disc) < 1e-11 * Math.max(1, q * q)) {
            double[] r = {3 * q / p + s, -1.5 * q / p + s};
            java.util.Arrays.sort(r);
            return r;
        }
        if (disc > 0) return new double[]{Math.cbrt(-q / 2 + Math.sqrt(disc)) + Math.cbrt(-q / 2 - Math.sqrt(disc)) + s};
        double m = 2 * Math.sqrt(-p / 3), w = Math.acos(Math.max(-1, Math.min(1, 3 * q / (p * m)))) / 3;
        double[] r = {m * Math.cos(w) + s, m * Math.cos(w - 2 * Math.PI / 3) + s, m * Math.cos(w - 4 * Math.PI / 3) + s};
        for (int i = 0; i < 3; i++) if (Math.abs(r[i]) < 1e-12) r[i] = 0;
        java.util.Arrays.sort(r);
        return r;
    }

    private static String list(double[] r) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < r.length; i++) b.append(i > 0 ? "   " : "").append(r.length > 1 ? "x" + (char) ('₁' + i) : "x").append(" = ").append(n(r[i]));
        return r.length == 0 ? "keine reelle Lösung" : b.toString();
    }

    /** Koordinatensystem, das die Punkte (x) und Funktionswerte dort zeigt. */
    static void plot(Scene s, double x0, double x1, double y0, double y1) {
        s.axes = true;
        s.equal = false;
        s.view(x0, y0, x1, y1);
    }

    private static final List<Topic> ALL = new ArrayList<>();

    public static List<Topic> all() { return ALL; }

    static Topic t(int ch, int page, String title, String theory, Param[] p, Calc c) {
        Topic t = new Topic();
        t.chapter = ch; t.page = page; t.title = title; t.theory = theory; t.params = p; t.calc = c;
        ALL.add(t);
        return t;
    }

    private static void bar(Scene s, double x, double y, double w, double h, int parts, int filled, int color) {
        for (int i = 0; i < parts; i++) {
            double a = x + w * i / parts, b = x + w * (i + 1) / parts;
            if (i < filled) s.poly(color, a, y, b, y, b, y + h, a, y + h); else s.line(5, a, y, b, y, b, y + h, a, y + h, a, y);
        }
    }

    static { algebra(); geometry(); functions(); PhysicsTopics.mechanics(); PhysicsTopics.electricity(); }

    // ------------------------------------------------------------------ 1 Algebra

    private static void algebra() {
        t(0, 5, "Primfaktoren, ggT, kgV", "Jede natürliche Zahl größer 1 lässt sich eindeutig in Primzahlen zerlegen.\n\nggT: gemeinsame Primfaktoren mit der kleineren Hochzahl. kgV: alle Primfaktoren mit der größeren Hochzahl. "
                + "Es gilt ggT · kgV = a · b.", ps(p("a", 1, 9999, 1, 24), p("b", 1, 9999, 1, 36)), (v, s) -> {
            long a = Math.round(v[0]), b = Math.round(v[1]), g = gcd(a, b);
            double m = Math.max(a, b);
            bar(s, 0, 3, 10 * a / m, 1, a / g <= 60 ? (int) (a / g) : 1, 999, 1);
            bar(s, 0, 1, 10 * b / m, 1, b / g <= 60 ? (int) (b / g) : 1, 999, 2);
            s.text(1, 0, 4.4, "a = " + a + " = " + a / g + " · " + g, 1);
            s.text(2, 0, 2.4, "b = " + b + " = " + b / g + " · " + g, 1);
            s.view(-.5, 0, 10.5, 5.2);
            StringBuilder e = new StringBuilder();
            for (long x = Math.max(a, b), y = Math.min(a, b); y != 0; ) { e.append("\n").append(x).append(" : ").append(y).append(" = ").append(x / y).append(" Rest ").append(x % y); long r = x % y; x = y; y = r; }
            return a + " = " + primes(a) + "\n" + b + " = " + primes(b) + "\n\nggT = " + g + "\nkgV = " + a / g * b + "\n\nEuklidischer Algorithmus:" + e;
        });
        t(0, 8, "Brüche", "Addieren und Subtrahieren: auf den Hauptnenner erweitern, dann die Zähler verrechnen.\nMultiplizieren: Zähler mal Zähler, Nenner mal Nenner.\nDividieren: mit dem Kehrwert malnehmen.",
                ps(p("Zähler a", -20, 20, 1, 1), p("Nenner b", 1, 20, 1, 2), p("Zähler c", -20, 20, 1, 1), p("Nenner d", 1, 20, 1, 3)), (v, s) -> {
            long a = Math.round(v[0]), b = Math.round(v[1]), c = Math.round(v[2]), d = Math.round(v[3]), h = b / gcd(b, d) * d;
            bar(s, 0, 3, 10, 1.1, (int) b, (int) Math.abs(a), 1);
            bar(s, 0, 1, 10, 1.1, (int) d, (int) Math.abs(c), 2);
            s.text(1, 0, 4.6, frac(a, b).equals(a + "/" + b) ? a + "/" + b : a + "/" + b + " = " + frac(a, b), 1);
            s.text(2, 0, 2.6, frac(c, d).equals(c + "/" + d) ? c + "/" + d : c + "/" + d + " = " + frac(c, d), 1);
            s.view(-.5, .5, 10.5, 5.2);
            String x = "(" + a + "/" + b + ")", y = "(" + c + "/" + d + ")";
            return ("Hauptnenner: " + h + "\n\n" + x + " + " + y + " = " + a * (h / b) + "/" + h + " + " + k(c * (h / d)) + "/" + h + " = " + frac(a * (h / b) + c * (h / d), h)
                    + "\n" + x + " − " + y + " = " + frac(a * (h / b) - c * (h / d), h) + "\n" + x + " · " + y + " = " + a * c + "/" + b * d + " = " + frac(a * c, b * d)
                    + "\n" + x + " : " + y + " = " + (c == 0 ? "nicht möglich (Division durch 0)" : frac(a * d, b * c)) + "\n\nals Dezimalzahl: " + n((double) a / b) + " und " + n((double) c / d)).replace('-', '−');
        });
        t(0, 15, "Prozentrechnung", "Grundwert G ist das Ganze (100 %), Prozentsatz p der Anteil, Prozentwert P der Teil.\n\nP = G · p / 100\np = P / G · 100\nG = P · 100 / p\n\nZunahme um p %: mal (1 + p/100), Abnahme: mal (1 − p/100).",
                ps(p("Grundwert G", 0, 100000, 10, 250), p("Prozent p", 0, 200, 1, 19)), (v, s) -> {
            double w = v[0] * v[1] / 100;
            s.line(5, 0, 1, 10, 1, 10, 2, 0, 2, 0, 1);
            s.poly(1, 0, 1, v[1] / 10, 1, v[1] / 10, 2, 0, 2);
            s.text(1, v[1] / 20, 2.5, n(v[1]) + " %  =  " + n(w), 0);
            s.text(5, Math.max(10, v[1] / 10) / 2, .5, "100 %  =  " + n(v[0]), 0);
            s.view(-.5, -.3, Math.max(10, v[1] / 10) + .5, 3.4);
            return "P = " + n(v[0]) + " · " + n(v[1]) + " / 100 = " + n(w) + "\n\n" + n(v[0]) + " + " + n(v[1]) + " %  = " + n(v[0]) + " · " + n(1 + v[1] / 100) + " = " + n(v[0] + w)
                    + "\n" + n(v[0]) + " − " + n(v[1]) + " %  = " + n(v[0]) + " · " + n(1 - v[1] / 100) + " = " + n(v[0] - w)
                    + "\n\n" + n(v[0]) + " enthält schon " + n(v[1]) + " % (z. B. Mehrwertsteuer):\nohne: " + n(v[0] / (1 + v[1] / 100)) + ", Anteil: " + n(v[0] - v[0] / (1 + v[1] / 100));
        });
        t(0, 18, "Potenzen", "aⁿ ist n-mal der Faktor a.\n\na⁰ = 1     a⁻ⁿ = 1 / aⁿ\naᵐ · aⁿ = aᵐ⁺ⁿ     aᵐ : aⁿ = aᵐ⁻ⁿ\n(aᵐ)ⁿ = aᵐ·ⁿ\naⁿ · bⁿ = (a·b)ⁿ", ps(p("Basis a", -10, 10, .5, 2), p("Hochzahl m", -8, 8, 1, 3), p("Hochzahl n", -8, 8, 1, 2)), (v, s) -> {
            double a = v[0];
            long m = Math.round(v[1]), q = Math.round(v[2]);
            plot(s, -.6, 8.6, 0, 1);
            double lo = 0, hi = 1;
            for (int i = 0; i <= 8; i++) { double y = Math.pow(a, i); s.dot(1, i, y, i <= 3 || i == 8 ? n(y) : null); lo = Math.min(lo, y); hi = Math.max(hi, y); }
            s.y0 = lo - (hi - lo) * .1; s.y1 = hi + (hi - lo) * .15;
            StringBuilder f = new StringBuilder();
            for (int i = 0; i < Math.abs(m); i++) f.append(i > 0 ? " · " : "").append(k(a));
            String A = k(a);
            return A + sup(m) + " = " + (m == 0 ? "1" : m > 0 ? f + " = " + n(Math.pow(a, m)) : "1 / (" + f + ") = " + n(Math.pow(a, m)))
                    + "\n\n" + A + sup(m) + " · " + A + sup(q) + " = " + A + sup(m + q) + " = " + n(Math.pow(a, m + q)) + "\n" + A + sup(m) + " : " + A + sup(q) + " = " + A + sup(m - q) + " = " + n(Math.pow(a, m - q))
                    + "\n(" + A + sup(m) + ")" + sup(q) + " = " + A + sup(m * q) + " = " + n(Math.pow(a, m * q)) + "\n\nBild: a⁰, a¹, a² … a⁸";
        });
        t(0, 19, "Wurzeln", "Die n-te Wurzel aus a ist die nicht negative Zahl, deren n-te Potenz a ergibt.\n\nⁿ√a = a^(1/n)     ⁿ√(aᵐ) = a^(m/n)\n√a · √b = √(a·b)     √a : √b = √(a:b)\n\nTeilweise Wurzelziehen: √(k²·b) = k·√b",
                ps(p("a", 0, 10000, 1, 72), p("n", 2, 9, 1, 2)), (v, s) -> {
            int n = (int) Math.round(v[1]);
            long a = Math.round(v[0]), q = 1;
            double w = Math.pow(v[0], 1.0 / n);
            for (long i = 2; Math.pow(i, n) <= a; i++) if (a % Math.round(Math.pow(i, n)) == 0) q = i;
            long rest = a == 0 ? 0 : a / Math.round(Math.pow(q, n));
            if (n == 2) {
                s.poly(1, 0, 0, w, 0, w, w, 0, w);
                s.text(0, w / 2, w / 2, "Fläche " + a, 0);
                s.text(1, w / 2, -w * .08, "Seite √" + a + " ≈ " + n(w), 0);
                s.fit();
            } else {
                plot(s, 0, Math.max(1, a * 1.2), 0, Math.max(1, w * 1.4));
                s.func(1, x -> Math.pow(x, 1.0 / n));
                s.dot(4, a, w, n(w));
            }
            String r = (n == 2 ? "" : sup(n)) + "√";
            return r + a + " = " + a + "^(1/" + n + ") = " + n(w) + "\n\nProbe: " + n(w) + sup(n) + " = " + n(Math.pow(w, n)) + (q > 1 && rest != 1 ? "\n\nTeilweise Wurzelziehen:\n" + r + a + " = " + r + "(" + q + sup(n) + " · " + rest + ") = " + q + " · " + r + rest : "");
        });
        t(0, 20, "Logarithmen", "log_a(b) ist die Hochzahl, mit der man a potenzieren muss, um b zu erhalten: aˣ = b  ⇔  x = log_a(b).\n\nlog(u·v) = log u + log v\nlog(u:v) = log u − log v\nlog(uⁿ) = n · log u\nlog_a(b) = lg b / lg a = ln b / ln a",
                ps(p("Basis a", .1, 20, .1, 2), p("Zahl b", .1, 1000, .5, 8)), (v, s) -> {
            double a = v[0], b = v[1];
            if (Math.abs(a - 1) < 1e-9) { s.text(4, 0, 0, "a = 1 ist nicht erlaubt", 0); s.view(-1, -1, 1, 1); return "Zur Basis 1 gibt es keinen Logarithmus (1ˣ ist immer 1)."; }
            double x = Math.log(b) / Math.log(a), m = Math.max(Math.abs(x), 1) * 1.4;
            plot(s, -.05 * Math.max(b, 4), Math.max(b, 4) * 1.2, -m, m);
            s.func(1, u -> Math.log(u) / Math.log(a));
            s.dash(5, b, 0, b, x, 0, x);
            s.dot(4, b, x, n(x));
            return "log_" + n(a) + "(" + n(b) + ") = ln " + n(b) + " / ln " + n(a) + " = " + n(Math.log(b)) + " / " + n(Math.log(a)) + " = " + n(x) + "\n\nProbe: " + n(a) + "^" + k(x) + " = " + n(Math.pow(a, x))
                    + "\n\nlg " + n(b) + " = " + n(Math.log10(b)) + "\nln " + n(b) + " = " + n(Math.log(b));
        });
        t(0, 21, "Dreisatz (Proportionalität)", "Direkt proportional: doppelte Menge – doppelter Wert, der Quotient y : x bleibt gleich.\nIndirekt proportional: doppelte Menge – halber Wert, das Produkt x · y bleibt gleich (z. B. Arbeiter und Tage).",
                ps(p("Menge x₁", .5, 1000, .5, 4), p("Wert y₁", .5, 10000, .5, 6), p("Menge x₂", .5, 1000, .5, 10)), (v, s) -> {
            double d = v[1] / v[0] * v[2], in = v[0] * v[1] / v[2], X = Math.max(v[0], v[2]) * 1.25, Y = Math.max(v[1], Math.max(d, Math.min(in, d * 3))) * 1.25;
            plot(s, -X * .04, X, -Y * .04, Y);
            s.func(1, x -> x < 0 ? Double.NaN : v[1] / v[0] * x);
            s.func(2, x -> x <= 0 ? Double.NaN : v[0] * v[1] / x);
            s.dot(0, v[0], v[1], "gegeben"); s.dot(1, v[2], d, n(d)); s.dot(2, v[2], in, n(in));
            return "Direkt (je mehr, desto mehr):\n" + n(v[0]) + "  →  " + n(v[1]) + "\n1  →  " + n(v[1]) + " : " + n(v[0]) + " = " + n(v[1] / v[0]) + "\n" + n(v[2]) + "  →  " + n(v[1] / v[0]) + " · " + n(v[2]) + " = " + n(d)
                    + "\n\nIndirekt (je mehr, desto weniger):\n" + n(v[0]) + "  →  " + n(v[1]) + "\n1  →  " + n(v[1]) + " · " + n(v[0]) + " = " + n(v[0] * v[1]) + "\n" + n(v[2]) + "  →  " + n(v[0] * v[1]) + " : " + n(v[2]) + " = " + n(in);
        });
        t(0, 23, "Zahlensysteme", "In einem Stellenwertsystem zur Basis b hat jede Stelle den b-fachen Wert der Stelle rechts daneben.\n\nUmrechnen: fortlaufend durch die Basis teilen, die Reste von unten nach oben gelesen ergeben die Ziffern.",
                ps(p("Zahl", 0, 65535, 1, 202), p("Basis", 2, 16, 1, 2)), (v, s) -> {
            int z = (int) Math.round(v[0]), b = (int) Math.round(v[1]);
            String t = Integer.toString(z, b).toUpperCase(Locale.ROOT);
            int len = t.length();
            for (int i = 0; i < len; i++) {
                boolean on = t.charAt(i) != '0';
                if (on) s.poly(1, i, 0, i + .9, 0, i + .9, 1, i, 1); else s.line(5, i, 0, i + .9, 0, i + .9, 1, i, 1, i, 0);
                s.text(0, i + .45, .5, String.valueOf(t.charAt(i)), 0);
                s.text(5, i + .45, 1.3, b + sup(len - 1 - i), 0);
            }
            s.view(-.3, -.6, Math.max(len, 5) + .3, 2);
            StringBuilder r = new StringBuilder();
            for (int x = z, i = 0; x > 0 && i < 20; x /= b, i++) r.append("\n").append(x).append(" : ").append(b).append(" = ").append(x / b).append(" Rest ").append(Integer.toString(x % b, b).toUpperCase(Locale.ROOT));
            return z + " (dezimal) = " + t + " (Basis " + b + ")\n\nbinär: " + Integer.toBinaryString(z) + "\noktal: " + Integer.toOctalString(z) + "\nhexadezimal: " + Integer.toHexString(z).toUpperCase(Locale.ROOT) + "\n\nRechenweg:" + r;
        });
        t(0, 24, "Folgen und Reihen", "Arithmetische Folge: gleiche Differenz d.  aₙ = a₁ + (n−1)·d,  Sₙ = n·(a₁ + aₙ)/2\n\nGeometrische Folge: gleicher Quotient q.  aₙ = a₁·qⁿ⁻¹,  Sₙ = a₁·(qⁿ − 1)/(q − 1)\nFür |q| < 1 hat die unendliche Reihe den Wert a₁/(1 − q).",
                ps(p("a₁", -20, 20, .5, 1), p("d bzw. q", -3, 3, .1, 1.5), p("n", 1, 30, 1, 8)), (v, s) -> {
            int n = (int) Math.round(v[2]);
            double lo = 0, hi = 0, d = v[1], as = 0, gs = 0;
            StringBuilder A = new StringBuilder(), G = new StringBuilder();
            for (int i = 1; i <= n; i++) {
                double x = v[0] + (i - 1) * d, y = v[0] * Math.pow(d, i - 1);
                as += x; gs += y;
                s.dot(1, i, x, null); s.dot(2, i, y, null);
                lo = Math.min(lo, Math.min(x, y)); hi = Math.max(hi, Math.max(x, y));
                if (i <= 8) { A.append(i > 1 ? ";  " : "").append(n(x)); G.append(i > 1 ? ";  " : "").append(n(y)); }
            }
            double h = Math.max(hi - lo, 1);
            plot(s, 0, n + 1, lo - h * .1, hi + h * .1);
            return "Gelb – arithmetisch:\n" + A + (n > 8 ? " …" : "") + "\na" + n + " = " + n(v[0] + (n - 1) * d) + "     S" + n + " = " + n(as) + "\n\nBlau – geometrisch:\n" + G + (n > 8 ? " …" : "") + "\na" + n + " = " + n(v[0] * Math.pow(d, n - 1)) + "     S" + n + " = " + n(gs)
                    + (Math.abs(d) < 1 ? "\nunendliche Reihe: " + n(v[0] / (1 - d)) : "");
        });
        t(0, 25, "Komplexe Zahlen", "z = a + b·i mit i² = −1. Darstellung als Punkt der Gaußschen Zahlenebene.\n\nBetrag |z| = √(a² + b²), Winkel φ aus tan φ = b/a.\nAddieren: Teile einzeln. Malnehmen: Beträge multiplizieren, Winkel addieren.",
                ps(p("a", -10, 10, .5, 3), p("b", -10, 10, .5, 2), p("c", -10, 10, .5, 1), p("d", -10, 10, .5, 2)), (v, s) -> {
            double a = v[0], b = v[1], c = v[2], d = v[3], x = a * c - b * d, y = a * d + b * c, q = c * c + d * d;
            double m = 1.2 * Math.max(3, Math.max(Math.max(Math.abs(x), Math.abs(y)), Math.max(Math.max(Math.abs(a), Math.abs(b)), Math.max(Math.abs(c), Math.abs(d)))));
            plot(s, -m, m, -m, m);
            s.equal = true;
            s.line(1, 0, 0, a, b); s.dot(1, a, b, "z"); s.line(2, 0, 0, c, d); s.dot(2, c, d, "w"); s.line(3, 0, 0, a + c, b + d); s.dot(3, a + c, b + d, "z+w"); s.line(4, 0, 0, x, y); s.dot(4, x, y, "z·w");
            return "z = " + cx(a, b) + "     w = " + cx(c, d) + "\n\n|z| = " + n(Math.hypot(a, b)) + ",  φ = " + n(Math.toDegrees(Math.atan2(b, a))) + "°\n|w| = " + n(Math.hypot(c, d)) + ",  φ = " + n(Math.toDegrees(Math.atan2(d, c))) + "°\n\nz + w = " + cx(a + c, b + d)
                    + "\nz − w = " + cx(a - c, b - d) + "\nz · w = " + cx(x, y) + "\nz : w = " + (q == 0 ? "nicht möglich" : cx((a * c + b * d) / q, (b * c - a * d) / q));
        });
        t(0, 31, "Binomische Formeln", "1.  (a + b)² = a² + 2ab + b²\n2.  (a − b)² = a² − 2ab + b²\n3.  (a + b)·(a − b) = a² − b²\n\nDas Bild zeigt die erste Formel als Fläche: ein Quadrat a², ein Quadrat b² und zwei Rechtecke a·b.",
                ps(p("a", .5, 20, .5, 5), p("b", .5, 20, .5, 2)), (v, s) -> {
            double a = v[0], b = v[1], c = a + b;
            s.poly(1, 0, 0, a, 0, a, a, 0, a); s.poly(3, a, a, c, a, c, c, a, c); s.poly(2, a, 0, c, 0, c, a, a, a); s.poly(2, 0, a, a, a, a, c, 0, c);
            s.text(0, a / 2, a / 2, "a² = " + n(a * a), 0); s.text(0, a + b / 2, a + b / 2, "b²", 0); s.text(0, a + b / 2, a / 2, "ab", 0); s.text(0, a / 2, a + b / 2, "ab = " + n(a * b), 0);
            s.fit();
            return "(" + n(a) + " + " + n(b) + ")² = " + n(a * a) + " + 2 · " + n(a * b) + " + " + n(b * b) + " = " + n(c * c) + "\n(" + n(a) + " − " + n(b) + ")² = " + n(a * a) + " − 2 · " + n(a * b) + " + " + n(b * b) + " = " + n((a - b) * (a - b))
                    + "\n(" + n(a) + " + " + n(b) + ")·(" + n(a) + " − " + n(b) + ") = " + n(a * a) + " − " + n(b * b) + " = " + n(a * a - b * b);
        });
        t(0, 40, "Lineare Gleichung", "a·x + b = c·x + d\n\nAlle x-Glieder auf eine Seite, alle Zahlen auf die andere, dann durch die Zahl vor x teilen. Zeichnerisch: Schnittpunkt zweier Geraden.",
                ps(p("a", -10, 10, .5, 3), p("b", -20, 20, .5, -4), p("c", -10, 10, .5, 1), p("d", -20, 20, .5, 2)), (v, s) -> {
            double m = v[0] - v[2], r = v[3] - v[1], x = r / m, y = v[0] * x + v[1];
            s.func(1, u -> v[0] * u + v[1]); s.func(2, u -> v[2] * u + v[3]);
            if (m != 0) { double w = Math.max(5, Math.abs(x) * 1.5), h = Math.max(6, Math.abs(y) * 1.5); plot(s, -w, w, -h, h); s.dot(4, x, y, "x = " + n(x)); } else plot(s, -8, 8, -12, 12);
            String l = polyText(v[0], v[1]) + " = " + polyText(v[2], v[3]);
            return l + "\n\n" + co(m, "x") + " = " + n(r) + (m == 0 ? r == 0 ? "\n\nImmer wahr: jede Zahl ist Lösung." : "\n\nWiderspruch: keine Lösung (parallele Geraden)." : "\nx = " + n(r) + " : " + k(m) + "\nx = " + n(x));
        });
        t(0, 41, "Quadratische Gleichung", "a·x² + b·x + c = 0\n\nx₁,₂ = (−b ± √(b² − 4ac)) / (2a)\n\nDiskriminante D = b² − 4ac:  D > 0 zwei Lösungen, D = 0 eine, D < 0 keine reelle.\nVieta: x₁ + x₂ = −b/a,  x₁ · x₂ = c/a",
                ps(p("a", -5, 5, .5, 1), p("b", -20, 20, .5, -1), p("c", -20, 20, .5, -6)), (v, s) -> {
            double a = v[0], b = v[1], c = v[2], D = b * b - 4 * a * c;
            double[] r = roots2(a, b, c);
            parabola(s, a, b, c, r);
            if (a == 0) return "a = 0: lineare Gleichung " + polyText(b, c) + " = 0\n" + (b == 0 ? c == 0 ? "immer wahr" : "keine Lösung" : list(r));
            return polyText(a, b, c) + " = 0\n\nD = " + k(b) + "² − 4 · " + k(a) + " · " + k(c) + " = " + n(D) + "\n" + (D < 0 ? "D < 0: keine reelle Lösung\nkomplex: x = " + n(-b / (2 * a)) + " ± " + n(Math.sqrt(-D) / Math.abs(2 * a)) + "i"
                    : "x = (" + n(-b) + " ± √" + n(D) + ") / " + k(2 * a) + "\n" + list(r)
                    + "\n\nProduktform: " + (a == 1 ? "" : a == -1 ? "−" : n(a) + "·") + (r.length == 1 ? "(x" + pm(-r[0]) + ")²" : "(x" + pm(-r[0]) + ")·(x" + pm(-r[1]) + ")"));
        });
        t(0, 42, "Kubische Gleichung", "a·x³ + b·x² + c·x + d = 0 hat immer mindestens eine reelle Lösung, höchstens drei.\n\nIst eine Lösung x₁ bekannt (z. B. durch Probieren der Teiler von d), hilft die Polynomdivision durch (x − x₁); es bleibt eine quadratische Gleichung.",
                ps(p("a", -5, 5, .5, 1), p("b", -20, 20, .5, -2), p("c", -20, 20, .5, -5), p("d", -30, 30, .5, 6)), (v, s) -> {
            double[] r = roots3(v[0], v[1], v[2], v[3]);
            DoubleUnaryOperator f = x -> ((v[0] * x + v[1]) * x + v[2]) * x + v[3];
            around(s, f, r, 3);
            for (double x : r) s.dot(4, x, 0, n(x));
            String q = "";
            if (r.length > 0 && v[0] != 0) {
                double x = r[0], b = v[1] + v[0] * x, c = v[2] + b * x;
                q = "\n\nPolynomdivision durch (x" + pm(-x) + "):\n" + polyText(round(v[0]), round(b), round(c)) + " = 0";
            }
            return polyText(v[0], v[1], v[2], v[3]) + " = 0\n\n" + list(r) + q;
        });
        t(0, 45, "Exponentialgleichung", "a · bˣ = c\n\nDurch a teilen, dann logarithmieren:  x = log(c/a) / log(b)", ps(p("a", -10, 10, .5, 3), p("b", .1, 10, .1, 2), p("c", -100, 1000, 1, 48)), (v, s) -> {
            double q = v[2] / v[0], x = Math.log(q) / Math.log(v[1]);
            boolean ok = q > 0 && !Double.isInfinite(q) && Math.abs(v[1] - 1) > 1e-9;
            double w = ok ? Math.max(3, Math.abs(x) * 1.4) : 5, h = Math.max(5, Math.abs(v[2]) * 1.4);
            plot(s, -w, w, v[2] < 0 || v[0] < 0 ? -h : -h * .1, h);
            s.func(1, u -> v[0] * Math.pow(v[1], u)); s.func(2, u -> v[2]);
            if (ok) s.dot(4, x, v[2], "x = " + n(x));
            return k(v[0]) + " · " + n(v[1]) + "ˣ = " + n(v[2]) + "\n\n" + (ok ? n(v[1]) + "ˣ = " + n(q) + "\nx = ln " + n(q) + " / ln " + n(v[1]) + "\nx = " + n(x) : "Keine eindeutige Lösung: c/a muss positiv und b darf nicht 1 sein.");
        });
        t(0, 53, "Quadratische Ungleichung", "a·x² + b·x + c > 0\n\nZuerst die Nullstellen bestimmen. Bei a > 0 ist die Parabel außerhalb der Nullstellen positiv, bei a < 0 dazwischen.",
                ps(p("a", -5, 5, .5, 1), p("b", -20, 20, .5, -1), p("c", -20, 20, .5, -6)), (v, s) -> {
            double a = v[0], b = v[1], c = v[2];
            double[] r = roots2(a, b, c);
            parabola(s, a, b, c, r);
            s.func(3, x -> (a * x + b) * x + c > 0 ? 0 : Double.NaN);
            String L;
            if (a == 0 && b == 0) L = c > 0 ? "alle reellen Zahlen" : "keine Lösung";
            else if (a == 0) L = b > 0 ? "x > " + n(r[0]) : "x < " + n(r[0]);
            else if (r.length == 0) L = a > 0 ? "alle reellen Zahlen" : "keine Lösung";
            else if (r.length == 1) L = a > 0 ? "alle x außer " + n(r[0]) : "keine Lösung";
            else L = a > 0 ? "x < " + n(r[0]) + "  oder  x > " + n(r[1]) : n(r[0]) + " < x < " + n(r[1]);
            return polyText(a, b, c) + " > 0\n\nNullstellen: " + list(r) + "\n\nLösung: " + L + "\n(grün auf der x-Achse)";
        });
        t(0, 57, "Gleichungssystem (2 Unbekannte)", "a₁·x + b₁·y = c₁\na₂·x + b₂·y = c₂\n\nDeterminantenverfahren:  D = a₁b₂ − a₂b₁,  x = (c₁b₂ − c₂b₁)/D,  y = (a₁c₂ − a₂c₁)/D\n\nZeichnerisch: Schnittpunkt zweier Geraden.",
                ps(p("a₁", -20, 20, 1, 2), p("b₁", -20, 20, 1, 1), p("c₁", -50, 50, 1, 7), p("a₂", -20, 20, 1, 1), p("b₂", -20, 20, 1, -1), p("c₂", -50, 50, 1, 2)), (v, s) -> {
            double D = v[0] * v[4] - v[3] * v[1], X = v[2] * v[4] - v[5] * v[1], Y = v[0] * v[5] - v[3] * v[2], x = X / D, y = Y / D;
            double m = D == 0 ? 10 : Math.max(5, 1.5 * Math.max(Math.abs(x), Math.abs(y)));
            plot(s, -m, m, -m, m);
            line(s, 1, v[0], v[1], v[2], m); line(s, 2, v[3], v[4], v[5], m);
            if (D != 0) s.dot(4, x, y, "(" + n(x) + " | " + n(y) + ")");
            return "I    " + xy(v[0], v[1]) + " = " + n(v[2]) + "\nII   " + xy(v[3], v[4]) + " = " + n(v[5]) + "\n\nD = " + n(D) + "\nDx = " + n(X) + "\nDy = " + n(Y) + "\n\n"
                    + (D != 0 ? "x = " + n(x) + "\ny = " + n(y) : X == 0 && Y == 0 ? "unendlich viele Lösungen (gleiche Gerade)" : "keine Lösung (parallele Geraden)");
        });
        t(0, 63, "Determinante und Gauß (3×3)", "Lineares Gleichungssystem mit drei Unbekannten: durch Addieren von Vielfachen der Zeilen entstehen Nullen unter der Diagonale (Gauß), danach wird von unten nach oben eingesetzt.\n\nIst die Determinante 0, gibt es keine oder unendlich viele Lösungen.",
                ps(p("a₁₁", -20, 20, 1, 2), p("a₁₂", -20, 20, 1, 1), p("a₁₃", -20, 20, 1, -1), p("r₁", -50, 50, 1, 8), p("a₂₁", -20, 20, 1, -3), p("a₂₂", -20, 20, 1, -1), p("a₂₃", -20, 20, 1, 2), p("r₂", -50, 50, 1, -11),
                        p("a₃₁", -20, 20, 1, -2), p("a₃₂", -20, 20, 1, 1), p("a₃₃", -20, 20, 1, 2), p("r₃", -50, 50, 1, -3)), (v, s) -> {
            double[][] m = {{v[0], v[1], v[2], v[3]}, {v[4], v[5], v[6], v[7]}, {v[8], v[9], v[10], v[11]}};
            for (int i = 0; i < 3; i++) for (int j = 0; j < 4; j++) s.text(j == 3 ? 1 : 0, j * 2 + (j == 3 ? .6 : 0), 2 - i, n(m[i][j]), 0);
            s.line(5, -.9, -.6, -.9, 2.6); s.line(5, 5.6, -.6, 5.6, 2.6); s.line(5, 7.7, -.6, 7.7, 2.6);
            s.view(-1.5, -1.2, 8.3, 3.2);
            double det = v[0] * (v[5] * v[10] - v[6] * v[9]) - v[1] * (v[4] * v[10] - v[6] * v[8]) + v[2] * (v[4] * v[9] - v[5] * v[8]);
            StringBuilder b = new StringBuilder("Determinante = " + n(det) + "\n");
            if (det == 0) return b + "\nKeine eindeutige Lösung.";
            for (int c = 0; c < 2; c++) {
                int best = c;
                for (int i = c; i < 3; i++) if (Math.abs(m[i][c]) > Math.abs(m[best][c])) best = i;
                double[] h = m[c]; m[c] = m[best]; m[best] = h;
                for (int i = c + 1; i < 3; i++) { double f = m[i][c] / m[c][c]; for (int j = c; j < 4; j++) m[i][j] = j == c ? 0 : m[i][j] - f * m[c][j]; }
                b.append("\nNach Schritt ").append(c + 1).append(":");
                for (double[] z : m) b.append("\n").append(n(round(z[0]))).append("   ").append(n(round(z[1]))).append("   ").append(n(round(z[2]))).append("   |   ").append(n(round(z[3])));
                b.append("\n");
            }
            double z = m[2][3] / m[2][2], y = (m[1][3] - m[1][2] * z) / m[1][1], x = (m[0][3] - m[0][1] * y - m[0][2] * z) / m[0][0];
            return b + "\nx = " + n(round(x)) + "\ny = " + n(round(y)) + "\nz = " + n(round(z));
        });
        t(0, 68, "Zinsen und Zinseszins", "Jahreszins: Z = K · p / 100\nTageszins: Z = K · p · t / (100 · 360)\nZinseszins nach n Jahren: Kₙ = K · (1 + p/100)ⁿ\n\nFaustregel: Verdopplung nach rund 70 / p Jahren.",
                ps(p("Kapital K", 0, 1000000, 100, 1000), p("Zins p %", 0, 20, .1, 3), p("Jahre n", 1, 60, 1, 20)), (v, s) -> {
            double q = 1 + v[1] / 100, e = v[0] * Math.pow(q, v[2]), l = v[0] * (1 + v[1] / 100 * v[2]);
            plot(s, 0, v[2] * 1.15, 0, Math.max(1, e * 1.15));
            s.func(1, x -> v[0] * Math.pow(q, x)); s.func(2, x -> v[0] * (1 + v[1] / 100 * x));
            s.dot(1, v[2], e, null); s.text(1, v[2], e * 1.06, n2(e), -1);
            return "Zinsen im 1. Jahr: " + n2(v[0] * v[1] / 100) + " €\nZinsen für 30 Tage: " + n2(v[0] * v[1] * 30 / 36000) + " €\n\nKₙ = " + n(v[0]) + " · " + n(q) + "^" + n(v[2]) + " = " + n2(e) + " €\nohne Zinseszins (blau): " + n2(l) + " €"
                    + (v[1] > 0 ? "\n\nVerdopplung nach " + n(Math.round(Math.log(2) / Math.log(q) * 10) / 10.0) + " Jahren" : "");
        });
        t(0, 69, "Sparen und Rente", "Regelmäßige Rate r am Jahresende, Zinsfaktor q = 1 + p/100:\n\nEndwert  = r · (qⁿ − 1) / (q − 1)\nBarwert = Endwert / qⁿ", ps(p("Rate r", 0, 100000, 50, 1200), p("Zins p %", 0, 20, .1, 3), p("Jahre n", 1, 60, 1, 20)), (v, s) -> {
            double q = 1 + v[1] / 100, e = q == 1 ? v[0] * v[2] : v[0] * (Math.pow(q, v[2]) - 1) / (q - 1);
            plot(s, 0, v[2] * 1.15, 0, Math.max(1, e * 1.15));
            s.func(1, x -> q == 1 ? v[0] * x : v[0] * (Math.pow(q, x) - 1) / (q - 1)); s.func(2, x -> v[0] * x);
            return "Eingezahlt (blau): " + n2(v[0] * v[2]) + " €\nEndwert (gelb): " + n2(e) + " €\ndavon Zinsen: " + n2(e - v[0] * v[2]) + " €\nBarwert: " + n2(e / Math.pow(q, v[2])) + " €";
        });
    }

    private static String n2(double x) { return String.format(Locale.GERMAN, "%,.2f", x); }

    private static double round(double x) { double r = Math.round(x * 1e9) / 1e9; return r == 0 ? 0 : r; }

    private static String cx(double a, double b) { return b == 0 ? n(a) : (a == 0 ? co(b, "i") : n(a) + pm(b, "i")); }

    private static String xy(double a, double b) { return a == 0 && b == 0 ? "0" : a == 0 ? co(b, "y") : co(a, "x") + pm(b, "y"); }

    private static void line(Scene s, int color, double a, double b, double c, double m) {
        if (b != 0) s.func(color, x -> (c - a * x) / b); else if (a != 0) s.line(color, c / a, -m, c / a, m);
    }

    private static void parabola(Scene s, double a, double b, double c, double[] r) {
        double xs = a == 0 ? 0 : -b / (2 * a), ys = (a * xs + b) * xs + c, w = Math.max(4, r.length > 1 ? (r[1] - r[0]) : 4), h = Math.max(4, a == 0 ? 12 : Math.abs(a) * w * w / 2);
        double y0 = Math.min(0, ys), y1 = Math.max(0, ys);
        if (a == 0) { y0 -= h; y1 += h; } else { y0 -= a < 0 ? h : h * .2; y1 += a > 0 ? h : h * .2; }
        plot(s, Math.min(0, xs - w), Math.max(0, xs + w), y0, y1);
        s.func(1, x -> (a * x + b) * x + c);
        for (double x : r) s.dot(4, x, 0, n(x));
    }

    /** Ausschnitt um die Nullstellen herum. */
    private static void around(Scene s, DoubleUnaryOperator f, double[] r, double min) {
        double a = -1, b = 1;
        for (double x : r) { a = Math.min(a, x); b = Math.max(b, x); }
        double w = Math.max(min, (b - a) * .35), lo = 0, hi = 0;
        a -= w * .6; b += w * .6;
        for (int i = 5; i < 96; i++) { double y = f.applyAsDouble(a + (b - a) * i / 100); if (!Double.isNaN(y) && !Double.isInfinite(y)) { lo = Math.min(lo, y); hi = Math.max(hi, y); } }
        double h = Math.max(1, hi - lo);
        plot(s, a, b, lo - h * .1, hi + h * .1);
        s.func(1, f);
    }

    // ------------------------------------------------------------------ 2 Geometrie

    /** Dreieck aus drei Seiten: A im Ursprung, c waagrecht. */
    private static void triangle(Scene s, double a, double b, double c) {
        double x = (b * b + c * c - a * a) / (2 * c), y = Math.sqrt(Math.max(0, b * b - x * x));
        s.poly(1, 0, 0, c, 0, x, y);
        s.text(0, 0, 0, "A ", -1); s.text(0, c, 0, "B", 1); s.text(0, x, y + .06 * Math.max(y, c), "C", 0);
        s.text(1, c / 2, -.06 * Math.max(c, y), "c", 0); s.text(1, (c + x) / 2 + .03 * c, y / 2 + .03 * y, "a", 1); s.text(1, x / 2 - .03 * c, y / 2 + .03 * y, "b", -1);
        s.fit();
    }

    private static double ang(double a, double b, double c) { return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, (b * b + c * c - a * a) / (2 * b * c))))); }

    private static String triText(double a, double b, double c) {
        double u = a + b + c, h = u / 2, F = Math.sqrt(Math.max(0, h * (h - a) * (h - b) * (h - c))), al = ang(a, b, c), be = ang(b, a, c), ga = 180 - al - be;
        double m = Math.max(al, Math.max(be, ga));
        return "a = " + n(a) + "   b = " + n(b) + "   c = " + n(c) + "\nα = " + n(al) + "°   β = " + n(be) + "°   γ = " + n(ga) + "°\n\nUmfang = " + n(u) + "\nFläche = " + n(F) + "\nHöhen: ha = " + n(2 * F / a) + ", hb = " + n(2 * F / b) + ", hc = " + n(2 * F / c)
                + "\nInkreis r = " + n(F / h) + "\nUmkreis R = " + n(a * b * c / (4 * F)) + "\n\n" + (Math.abs(m - 90) < 1e-7 ? "rechtwinklig" : m > 90 ? "stumpfwinklig" : "spitzwinklig")
                + (a == b && b == c ? ", gleichseitig" : a == b || b == c || a == c ? ", gleichschenklig" : "");
    }

    private static void geometry() {
        t(1, 71, "Strahlensatz", "Werden zwei Strahlen aus einem Punkt S von zwei Parallelen geschnitten, verhalten sich die Abschnitte gleich:\n\nSA : SB = SC : SD = AC : BD", ps(p("SA", .5, 50, .5, 3), p("SB", .5, 50, .5, 5), p("AC", .5, 50, .5, 2)), (v, s) -> {
            double a = v[0], b = v[1], c = v[2], d = c * b / a;
            s.line(0, 0, 0, Math.max(a, b) * 1.1, 0); s.line(0, 0, 0, Math.max(a, b) * 1.1, Math.max(c, d) * 1.1);
            s.line(1, a, 0, a, c); s.line(2, b, 0, b, d);
            s.text(0, 0, 0, "S ", -1); s.text(1, a, -.05 * b, "A", 0); s.text(2, b, -.05 * b, "B", 0); s.text(1, a, c / 2, n(c), 1); s.text(2, b, d / 2, n(d), 1);
            s.fit();
            return "BD = AC · SB / SA\nBD = " + n(c) + " · " + n(b) + " / " + n(a) + " = " + n(d) + "\n\nStreckfaktor k = " + n(b / a) + "\nFlächen verhalten sich wie k² = " + n(b * b / a / a);
        });
        t(1, 74, "Dreieck aus drei Seiten", "Dreiecksungleichung: zwei Seiten zusammen sind immer länger als die dritte. Winkelsumme 180°.\n\nKosinussatz: a² = b² + c² − 2bc·cos α\nFläche nach Heron: F = √(s(s−a)(s−b)(s−c)) mit s = halber Umfang.",
                ps(p("a", .5, 100, .5, 5), p("b", .5, 100, .5, 6), p("c", .5, 100, .5, 7)), (v, s) -> {
            if (v[0] + v[1] <= v[2] || v[0] + v[2] <= v[1] || v[1] + v[2] <= v[0]) { s.text(4, 0, 0, "Kein Dreieck möglich", 0); s.view(-1, -1, 1, 1); return "Zwei Seiten müssen zusammen länger sein als die dritte."; }
            triangle(s, v[0], v[1], v[2]);
            return triText(v[0], v[1], v[2]);
        });
        t(1, 106, "Dreieck: Seite–Winkel–Seite", "Zwei Seiten und der eingeschlossene Winkel sind gegeben.\n\nKosinussatz für die dritte Seite: a² = b² + c² − 2bc·cos α\nSinussatz: a / sin α = b / sin β = c / sin γ\nFläche = ½ · b · c · sin α", ps(p("b", .5, 100, .5, 5), p("α (Grad)", 1, 179, 1, 60), p("c", .5, 100, .5, 8)), (v, s) -> {
            double a = Math.sqrt(v[0] * v[0] + v[2] * v[2] - 2 * v[0] * v[2] * Math.cos(Math.toRadians(v[1])));
            triangle(s, a, v[0], v[2]);
            double r = Math.min(v[0], v[2]) * .25;
            s.line(4, Scene.arc(0, 0, r, 0, v[1]));
            return "a = √(" + n(v[0]) + "² + " + n(v[2]) + "² − 2·" + n(v[0]) + "·" + n(v[2]) + "·cos " + n(v[1]) + "°) = " + n(a) + "\n\n" + triText(a, v[0], v[2]);
        });
        t(1, 79, "Pythagoras, Höhen-, Kathetensatz", "Im rechtwinkligen Dreieck gilt a² + b² = c² (c liegt dem rechten Winkel gegenüber).\n\nKathetensatz: a² = c·p,  b² = c·q\nHöhensatz: h² = p·q", ps(p("a", .5, 50, .5, 3), p("b", .5, 50, .5, 4)), (v, s) -> {
            double a = v[0], b = v[1], c = Math.hypot(a, b);
            s.poly(1, 0, 0, b, 0, 0, a); s.poly(2, 0, 0, 0, a, -a, a, -a, 0); s.poly(3, 0, 0, b, 0, b, -b, 0, -b); s.poly(4, b, 0, 0, a, a, a + b, a + b, b);
            s.text(0, -a / 2, a / 2, "a²", 0); s.text(0, b / 2, -b / 2, "b²", 0); s.text(0, (a + b) / 2, (a + b) / 2, "c²", 0);
            s.fit();
            return "c² = " + n(a) + "² + " + n(b) + "² = " + n(a * a) + " + " + n(b * b) + " = " + n(c * c) + "\nc = " + n(c) + "\n\np = a²/c = " + n(a * a / c) + "\nq = b²/c = " + n(b * b / c) + "\nh = a·b/c = " + n(a * b / c) + "\n\nα = " + n(Math.toDegrees(Math.atan2(a, b)))
                    + "°   β = " + n(Math.toDegrees(Math.atan2(b, a))) + "°\nFläche = " + n(a * b / 2) + "\nUmfang = " + n(a + b + c);
        });
        t(1, 100, "Sinus, Kosinus, Tangens", "Am Einheitskreis (Radius 1) ist cos α die x- und sin α die y-Koordinate.\n\nIm rechtwinkligen Dreieck:\nsin α = Gegenkathete / Hypotenuse\ncos α = Ankathete / Hypotenuse\ntan α = Gegenkathete / Ankathete\n\nsin²α + cos²α = 1     Bogenmaß x = α · π / 180",
                ps(p("α (Grad)", -360, 720, 5, 40)), (v, s) -> {
            double w = Math.toRadians(v[0]), x = Math.cos(w), y = Math.sin(w);
            boolean pole = Math.abs(x) < 1e-9;
            plot(s, -1.5, 1.9, -1.5, 1.5);
            s.equal = true;
            s.circle(5, 0, 0, 1); s.line(0, 0, 0, x, y); s.line(1, x, 0, x, y); s.line(2, 0, 0, x, 0); s.line(4, Scene.arc(0, 0, .25, 0, v[0]));
            if (!pole && Math.abs(y / x) < 1.5) { s.line(3, 1, 0, 1, y / x); s.dash(5, 0, 0, 1, y / x); s.text(3, 1.02, y / x / 2, "tan", 1); }
            s.text(1, x, y / 2, " sin", 1); s.text(2, x / 2, -.1, "cos", 0); s.dot(0, x, y, null);
            int q = (int) Math.floor((v[0] % 360 + 360) % 360 / 90) + 1;
            return "α = " + n(v[0]) + "° = " + n(w) + " rad = " + n(v[0] / 180) + "·π\n\nsin α = " + n(round(y)) + "\ncos α = " + n(round(x)) + "\ntan α = " + (pole ? "nicht definiert" : n(round(y / x))) + "\n\n" + q + ". Quadrant";
        });
        t(1, 82, "Rechteck und Quadrat", "Fläche A = a · b\nUmfang U = 2·(a + b)\nDiagonale d = √(a² + b²)\n\nQuadrat: a = b, also A = a², U = 4a, d = a·√2", ps(p("a", .5, 100, .5, 6), p("b", .5, 100, .5, 4)), (v, s) -> {
            s.poly(1, 0, 0, v[0], 0, v[0], v[1], 0, v[1]); s.dash(4, 0, 0, v[0], v[1]);
            s.text(1, v[0] / 2, -.07 * Math.max(v[0], v[1]), "a", 0); s.text(1, v[0], v[1] / 2, " b", 1); s.text(4, v[0] / 2, v[1] / 2, " d", 1); s.fit();
            return "A = " + n(v[0]) + " · " + n(v[1]) + " = " + n(v[0] * v[1]) + "\nU = 2·(" + n(v[0]) + " + " + n(v[1]) + ") = " + n(2 * (v[0] + v[1])) + "\nd = " + n(Math.hypot(v[0], v[1]));
        });
        t(1, 83, "Parallelogramm und Raute", "Gegenüberliegende Seiten sind parallel und gleich lang.\n\nHöhe ha = b · sin α\nFläche A = a · ha = a · b · sin α\nUmfang U = 2·(a + b)\n\nRaute: a = b, die Diagonalen stehen senkrecht aufeinander und A = e·f/2.", ps(p("a", .5, 100, .5, 7), p("b", .5, 100, .5, 4), p("α (Grad)", 5, 175, 1, 60)), (v, s) -> {
            double w = Math.toRadians(v[2]), x = v[1] * Math.cos(w), y = v[1] * Math.sin(w), a = v[0], e = Math.hypot(a + x, y), f = Math.hypot(a - x, y);
            s.poly(1, 0, 0, a, 0, a + x, y, x, y); s.dash(2, 0, 0, a + x, y); s.dash(3, a, 0, x, y); s.line(4, x, 0, x, y); s.text(4, x, y / 2, " ha", 1); s.fit();
            return "ha = " + n(y) + "\nA = " + n(a) + " · " + n(y) + " = " + n(a * y) + "\nU = " + n(2 * (a + v[1])) + "\n\nDiagonalen: e = " + n(e) + ", f = " + n(f) + "\nβ = " + n(180 - v[2]) + "°" + (a == v[1] ? "\n\nRaute: e·f/2 = " + n(e * f / 2) : "");
        });
        t(1, 85, "Drachenviereck", "Eine Diagonale (e) ist Symmetrieachse, die Diagonalen stehen senkrecht aufeinander.\n\nA = e · f / 2", ps(p("e", 1, 100, .5, 8), p("f", 1, 100, .5, 5), p("Teilung %", 1, 99, 1, 30)), (v, s) -> {
            double k = v[0] * v[2] / 100, h = v[1] / 2, a = Math.hypot(k, h), b = Math.hypot(v[0] - k, h);
            s.poly(1, 0, 0, k, h, v[0], 0, k, -h); s.dash(2, 0, 0, v[0], 0); s.dash(3, k, -h, k, h); s.text(2, v[0] * .7, .05 * v[1], "e", 0); s.text(3, k, h / 2, " f", 1); s.fit();
            return "A = " + n(v[0]) + " · " + n(v[1]) + " / 2 = " + n(v[0] * v[1] / 2) + "\n\nSeiten: a = " + n(a) + ", b = " + n(b) + "\nU = 2·(a + b) = " + n(2 * (a + b));
        });
        t(1, 86, "Trapez", "Zwei Seiten (a und c) sind parallel.\n\nMittellinie m = (a + c) / 2\nFläche A = m · h", ps(p("a", .5, 100, .5, 9), p("c", .5, 100, .5, 5), p("h", .5, 100, .5, 4), p("Versatz", -50, 50, .5, 1.5)), (v, s) -> {
            double a = v[0], c = v[1], h = v[2], x = v[3], b = Math.hypot(a - x - c, h), d = Math.hypot(x, h);
            s.poly(1, 0, 0, a, 0, x + c, h, x, h); s.dash(4, x / 2, h / 2, (a + x + c) / 2, h / 2); s.text(4, (a + x + c + x) / 4, h * .58, "m", 0); s.text(1, a / 2, -.07 * Math.max(a, h), "a", 0); s.text(1, x + c / 2, h + .07 * Math.max(a, h), "c", 0); s.fit();
            return "m = (" + n(a) + " + " + n(c) + ") / 2 = " + n((a + c) / 2) + "\nA = " + n((a + c) / 2) + " · " + n(h) + " = " + n((a + c) / 2 * h) + "\n\nb = " + n(b) + ", d = " + n(d) + "\nU = " + n(a + b + c + d) + (Math.abs(b - d) < 1e-9 ? "\ngleichschenklig" : x == 0 || x + c == a ? "\nrechtwinklig" : "");
        });
        t(1, 88, "Regelmäßiges n-Eck", "n gleiche Seiten und Winkel, aufgebaut aus n gleichschenkligen Dreiecken.\n\nMittelpunktswinkel 360°/n,  Innenwinkel (n−2)·180°/n\nSeite a = 2r · sin(180°/n)\nFläche A = n/2 · r² · sin(360°/n)", ps(p("Ecken n", 3, 30, 1, 6), p("Umkreis r", .5, 100, .5, 5)), (v, s) -> {
            int n = (int) Math.round(v[0]);
            double r = v[1], a = 2 * r * Math.sin(Math.PI / n), A = n / 2.0 * r * r * Math.sin(2 * Math.PI / n);
            double[] q = new double[2 * n];
            for (int i = 0; i < n; i++) { double w = Math.PI / 2 + 2 * Math.PI * i / n; q[2 * i] = r * Math.cos(w); q[2 * i + 1] = r * Math.sin(w); }
            s.circle(5, 0, 0, r); s.poly(1, q);
            if (n <= 12) for (int i = 0; i < n; i++) s.dash(5, 0, 0, q[2 * i], q[2 * i + 1]);
            s.fit();
            return "Mittelpunktswinkel = " + n(360.0 / n) + "°\nInnenwinkel = " + n((n - 2) * 180.0 / n) + "°\nSeite a = " + n(a) + "\nUmfang = " + n(n * a) + "\nFläche = " + n(A) + "\nInkreis = " + n(r * Math.cos(Math.PI / n)) + "\nDiagonalen: " + n * (n - 3) / 2
                    + "\n\nzum Vergleich der Kreis: Umfang " + n(2 * Math.PI * r) + ", Fläche " + n(Math.PI * r * r);
        });
        t(1, 89, "Kreis, Sektor, Ring", "Umfang U = 2·π·r,  Fläche A = π·r²\n\nSektor mit Winkel α:  Bogen b = 2πr·α/360°,  Fläche = πr²·α/360°\nKreisring:  A = π·(R² − r²)", ps(p("Radius r", .5, 100, .5, 5), p("Winkel α", 0, 360, 5, 75), p("innen r₂", 0, 100, .5, 2)), (v, s) -> {
            double r = v[0], in = Math.min(v[2], r), k = v[1] / 360;
            double[] b = Scene.arc(0, 0, r, 0, v[1]), q = java.util.Arrays.copyOf(b, b.length + 2);
            s.poly(1, q); s.circle(0, 0, 0, r); if (in > 0) s.circle(2, 0, 0, in);
            s.line(1, 0, 0, r, 0); s.text(1, r / 2, -.06 * r, "r", 0); s.fit();
            return "U = 2 · π · " + n(r) + " = " + n(2 * Math.PI * r) + "\nA = π · " + n(r) + "² = " + n(Math.PI * r * r) + "\n\nSektor " + n(v[1]) + "°:\nBogen b = " + n(2 * Math.PI * r * k) + "\nFläche = " + n(Math.PI * r * r * k) + "\nSehne = " + n(2 * r * Math.sin(Math.PI * k))
                    + "\nSegmentfläche = " + n(r * r / 2 * (2 * Math.PI * k - Math.sin(2 * Math.PI * k))) + "\n\nKreisring (innen " + n(in) + "): A = " + n(Math.PI * (r * r - in * in));
        });
        t(1, 92, "Quader und Würfel", "Volumen V = a·b·c\nOberfläche O = 2·(ab + bc + ac)\nRaumdiagonale d = √(a² + b² + c²)\n\nWürfel: V = a³, O = 6a², d = a·√3", ps(p("a", .5, 100, .5, 5), p("b", .5, 100, .5, 3), p("c (Höhe)", .5, 100, .5, 4), p("drehen °", -180, 180, 5, 25)), (v, s) -> {
            double a = v[0] / 2, b = v[1] / 2, c = v[2], w = v[3];
            for (double z : new double[]{0, c}) s.line3(1, w, -a, -b, z, a, -b, z, a, b, z, -a, b, z, -a, -b, z);
            for (int i = 0; i < 4; i++) { double x = i % 3 == 0 ? -a : a, y = i < 2 ? -b : b; s.line3(1, w, x, y, 0, x, y, c); }
            s.line3(4, w, -a, -b, 0, a, b, c); s.fit();
            return "V = " + n(v[0]) + " · " + n(v[1]) + " · " + n(c) + " = " + n(v[0] * v[1] * c) + "\nO = " + n(2 * (v[0] * v[1] + v[1] * c + v[0] * c)) + "\nd = " + n(Math.sqrt(v[0] * v[0] + v[1] * v[1] + c * c));
        });
        t(1, 91, "Prisma", "Grundfläche und Deckfläche sind gleich und parallel.\n\nVolumen V = G · h\nMantel M = Umfang · h\nOberfläche O = 2G + M\n\nHier: regelmäßiges n-Eck mit der Seite a als Grundfläche.", ps(p("Ecken n", 3, 12, 1, 6), p("Seite a", .5, 50, .5, 3), p("Höhe h", .5, 100, .5, 6), p("drehen °", -180, 180, 5, 15)), (v, s) -> {
            int n = (int) Math.round(v[0]);
            double r = v[1] / 2 / Math.sin(Math.PI / n), G = n * v[1] * v[1] / 4 / Math.tan(Math.PI / n), M = n * v[1] * v[2];
            for (int i = 0; i < n; i++) {
                double p = 2 * Math.PI * i / n, q = 2 * Math.PI * (i + 1) / n, x = r * Math.cos(p), y = r * Math.sin(p), X = r * Math.cos(q), Y = r * Math.sin(q);
                s.line3(1, v[3], X, Y, 0, x, y, 0, x, y, v[2], X, Y, v[2]);
            }
            s.fit();
            return "G = " + n(G) + "\nV = " + n(G) + " · " + n(v[2]) + " = " + n(G * v[2]) + "\nM = " + n(M) + "\nO = " + n(2 * G + M);
        });
        t(1, 92, "Pyramide", "V = G · h / 3\nOberfläche = Grundfläche + Mantel\n\nHier: rechteckige Grundfläche a × b, Spitze über der Mitte. Seitenhöhen ha = √(h² + b²/4), hb = √(h² + a²/4).", ps(p("a", .5, 100, .5, 5), p("b", .5, 100, .5, 5), p("Höhe h", .5, 100, .5, 6), p("drehen °", -180, 180, 5, 25)), (v, s) -> {
            double a = v[0] / 2, b = v[1] / 2, h = v[2], w = v[3], ha = Math.hypot(h, b), hb = Math.hypot(h, a), M = v[0] * ha + v[1] * hb, G = v[0] * v[1];
            s.line3(1, w, -a, -b, 0, a, -b, 0, a, b, 0, -a, b, 0, -a, -b, 0);
            for (int i = 0; i < 4; i++) s.line3(1, w, i % 3 == 0 ? -a : a, i < 2 ? -b : b, 0, 0, 0, h);
            s.line3(4, w, 0, 0, 0, 0, 0, h); s.text3(4, w, 0, 0, h / 2, " h", 1); s.fit();
            return "G = " + n(G) + "\nV = " + n(G) + " · " + n(h) + " / 3 = " + n(G * h / 3) + "\n\nha = " + n(ha) + ", hb = " + n(hb) + "\nMantel = a·ha + b·hb = " + n(M) + "\nO = " + n(G + M) + "\nSeitenkante = " + n(Math.sqrt(h * h + a * a + b * b));
        });
        t(1, 95, "Zylinder und Hohlzylinder", "V = π·r²·h\nMantel M = 2·π·r·h\nOberfläche O = 2·π·r·(r + h)\n\nHohlzylinder: V = π·h·(R² − r²)", ps(p("Radius r", .5, 100, .5, 3), p("Höhe h", .5, 100, .5, 6), p("innen r₂", 0, 100, .5, 0)), (v, s) -> {
            double r = v[0], h = v[1], in = Math.min(v[2], r);
            s.ring3(1, r, 0); s.ring3(1, r, h); s.line(1, -r, 0, -r, h * .94); s.line(1, r, 0, r, h * .94);
            if (in > 0) { s.ring3(2, in, 0); s.ring3(2, in, h); }
            s.dash(4, 0, 0, r, 0); s.text(4, r / 2, .08 * h, "r", 0); s.fit();
            return "V = π · " + n(r) + "² · " + n(h) + " = " + n(Math.PI * r * r * h) + "\nM = " + n(2 * Math.PI * r * h) + "\nO = " + n(2 * Math.PI * r * (r + h)) + (in > 0 ? "\n\nHohlzylinder: V = " + n(Math.PI * h * (r * r - in * in)) : "");
        });
        t(1, 96, "Kegel und Kegelstumpf", "V = π·r²·h / 3\nMantellinie s = √(r² + h²),  Mantel M = π·r·s\nO = π·r·(r + s)\n\nKegelstumpf (oben Radius r₂): V = π·h/3·(r² + r·r₂ + r₂²),  M = π·s·(r + r₂)", ps(p("Radius r", .5, 100, .5, 3), p("Höhe h", .5, 100, .5, 6), p("oben r₂", 0, 100, .5, 0)), (v, s) -> {
            double r = v[0], h = v[1], o = v[2], m = Math.hypot(r - o, h), V = Math.PI * h / 3 * (r * r + r * o + o * o), M = Math.PI * m * (r + o);
            s.ring3(1, r, 0); if (o > 0) s.ring3(1, o, h);
            s.line(1, -r, 0, -o, h * .94); s.line(1, r, 0, o, h * .94); s.dash(4, 0, 0, 0, h * .94); s.text(4, 0, h / 2, " h", 1); s.text(1, (r + o) / 2, h / 2, "  s", 1); s.fit();
            return (o > 0 ? "Kegelstumpf\n" : "") + "V = " + n(V) + "\ns = " + n(m) + "\nM = " + n(M) + "\nO = " + n(M + Math.PI * (r * r + o * o)) + (o == 0 ? "\nÖffnungswinkel = " + n(2 * Math.toDegrees(Math.atan2(r, h))) + "°" : "");
        });
        t(1, 99, "Kugel", "V = 4/3 · π · r³\nO = 4 · π · r²\n\nKugelabschnitt (Kappe) mit Höhe h:  V = π·h²·(3r − h)/3,  Mantel M = 2·π·r·h", ps(p("Radius r", .5, 1000, .5, 5), p("Kappe h", 0, 2000, .5, 2)), (v, s) -> {
            double r = v[0], h = Math.min(v[1], 2 * r), z = r - h, q = Math.sqrt(Math.max(0, r * r - z * z));
            s.circle(1, 0, 0, r); s.ring3(5, r, 0);
            if (q > 0) { double w = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, z / r)))); s.poly(2, Scene.arc(0, 0, r, w, 180 - w)); }
            s.line(4, 0, 0, r, 0); s.text(4, r / 2, .06 * r, "r", 0); s.fit();
            return "V = 4/3 · π · " + n(r) + "³ = " + n(4 * Math.PI / 3 * r * r * r) + "\nO = 4 · π · " + n(r) + "² = " + n(4 * Math.PI * r * r) + "\n\nKappe mit h = " + n(h) + ":\nV = " + n(Math.PI * h * h * (3 * r - h) / 3) + "\nM = " + n(2 * Math.PI * r * h) + "\nSchnittkreis-Radius = " + n(q);
        });
    }

    // ------------------------------------------------------------------ 3 Funktionen

    private static void functions() {
        Topic own = t(2, 110, "Eigene Funktion f(x)", "Den Term mit OK auf „f(x)“ eingeben, z. B.  x^2 - 3x + 1   sin(x)/x   wurzel(x)   2^x   |x-2|   ln(x)\n\nWinkel im Bogenmaß. Kommazahlen gehen mit Komma oder Punkt.", ps(p("x von", -100, 99, 1, -5), p("x bis", -99, 100, 1, 5), p("Stelle x", -100, 100, .5, 1)), null);
        own.term = true;
        t(2, 113, "Lineare Funktion", "f(x) = m·x + t\n\nm ist die Steigung (Δy/Δx), t der Achsenabschnitt auf der y-Achse. Steigungswinkel: tan α = m.\nSenkrechte Geraden: m₁ · m₂ = −1", ps(p("m", -10, 10, .25, .5), p("t", -20, 20, .5, 1)), (v, s) -> {
            double m = v[0], t = v[1], h = Math.max(6, Math.abs(t) * 1.4);
            plot(s, -h, h, -h, h);
            s.func(1, x -> m * x + t); s.dot(4, 0, t, "t"); s.line(3, 0, t, 1, t, 1, t + m); s.text(3, 1, t + m / 2, " m", 1);
            return "f(x) = " + polyText(m, t) + "\n\nNullstelle: " + (m == 0 ? t == 0 ? "überall" : "keine" : "x = " + n(-t / m)) + "\nSchnittpunkt mit der y-Achse: (0 | " + n(t) + ")\nSteigungswinkel: " + n(Math.toDegrees(Math.atan(m))) + "°\n" + (m > 0 ? "steigend" : m < 0 ? "fallend" : "konstant")
                    + (m != 0 ? "\nSenkrechte durch (0 | " + n(t) + "): y = " + polyText(-1 / m, t) : "");
        });
        t(2, 115, "Gerade durch zwei Punkte", "Steigung m = (y₂ − y₁) / (x₂ − x₁)\nAchsenabschnitt t = y₁ − m · x₁", ps(p("x₁", -20, 20, .5, -2), p("y₁", -20, 20, .5, 1), p("x₂", -20, 20, .5, 4), p("y₂", -20, 20, .5, 4)), (v, s) -> {
            double m = (v[3] - v[1]) / (v[2] - v[0]), t = v[1] - m * v[0], h = 1.4 * Math.max(3, Math.max(Math.max(Math.abs(v[0]), Math.abs(v[1])), Math.max(Math.abs(v[2]), Math.abs(v[3]))));
            plot(s, -h, h, -h, h);
            String d = "\n\nAbstand der Punkte: " + n(Math.hypot(v[2] - v[0], v[3] - v[1])) + "\nMitte: (" + n((v[0] + v[2]) / 2) + " | " + n((v[1] + v[3]) / 2) + ")";
            if (v[0] == v[2]) { s.line(1, v[0], -h, v[0], h); s.dot(4, v[0], v[1], "P₁"); s.dot(4, v[2], v[3], "P₂"); return "Senkrechte Gerade x = " + n(v[0]) + " – keine Funktion." + d; }
            s.func(1, x -> m * x + t); s.dot(4, v[0], v[1], "P₁"); s.dot(4, v[2], v[3], "P₂");
            return "m = (" + n(v[3]) + " − " + k(v[1]) + ") / (" + n(v[2]) + " − " + k(v[0]) + ") = " + n(m) + "\nt = " + n(v[1]) + " − " + k(m) + " · " + k(v[0]) + " = " + n(t) + "\n\ny = " + polyText(m, t) + d;
        });
        t(2, 118, "Quadratische Funktion (Parabel)", "f(x) = a·x² + b·x + c\n\nScheitelform f(x) = a·(x − xₛ)² + yₛ mit xₛ = −b/(2a).\na > 0: nach oben offen, a < 0: nach unten; |a| > 1 schmaler, |a| < 1 breiter als die Normalparabel.", ps(p("a", -5, 5, .25, 1), p("b", -20, 20, .5, -2), p("c", -20, 20, .5, -3)), (v, s) -> {
            double a = v[0], b = v[1], c = v[2];
            double[] r = roots2(a, b, c);
            parabola(s, a, b, c, r);
            if (a == 0) return "a = 0: Gerade f(x) = " + polyText(b, c);
            double x = -b / (2 * a) + 0.0, y = (a * x + b) * x + c;
            s.dot(3, x, y, "S");
            return "f(x) = " + polyText(a, b, c) + "\n\nScheitel S (" + n(x) + " | " + n(y) + "), " + (a > 0 ? "Tiefpunkt" : "Hochpunkt") + "\nScheitelform: f(x) = " + (a == 1 ? "" : a == -1 ? "−" : n(a) + "·") + (x == 0 ? "x²" : "(x" + pm(-x) + ")²") + (y == 0 ? "" : pm(y)) + "\nNullstellen: " + (r.length == 0 ? "keine" : list(r))
                    + "\ny-Achse: (0 | " + n(c) + ")\nSymmetrieachse: x = " + n(x) + "\nWertemenge: y " + (a > 0 ? "≥ " : "≤ ") + n(y);
        });
        t(2, 121, "Parabel und Gerade", "Schnittpunkte durch Gleichsetzen: a·x² + b·x + c = m·x + t. Zwei Lösungen: Sekante, eine: Tangente, keine: Passante.", ps(p("a", -5, 5, .25, 1), p("b", -10, 10, .5, 0), p("c", -10, 10, .5, -2), p("m", -10, 10, .5, 1), p("t", -10, 10, .5, 0)), (v, s) -> {
            double[] r = roots2(v[0], v[1] - v[3], v[2] - v[4]);
            parabola(s, v[0], v[1], v[2], new double[0]);
            for (double x : r) { s.x0 = Math.min(s.x0, x - 1); s.x1 = Math.max(s.x1, x + 1); double y = v[3] * x + v[4]; s.y0 = Math.min(s.y0, y - 1); s.y1 = Math.max(s.y1, y + 1); }
            s.func(2, x -> v[3] * x + v[4]);
            StringBuilder b = new StringBuilder(polyText(v[0], v[1], v[2]) + " = " + polyText(v[3], v[4]) + "\n" + polyText(v[0], v[1] - v[3], v[2] - v[4]) + " = 0\n\n");
            if (v[0] == 0 && v[1] == v[3]) return b + (v[2] == v[4] ? "gleiche Gerade" : "parallele Geraden, kein Schnittpunkt");
            for (double x : r) { double y = v[3] * x + v[4]; s.dot(4, x, y, null); b.append("(").append(n(x)).append(" | ").append(n(y)).append(")\n"); }
            return b + (r.length == 2 ? "Sekante" : r.length == 1 ? v[0] == 0 ? "ein Schnittpunkt" : "Tangente" : "Passante, kein Schnittpunkt");
        });
        t(2, 126, "Verschieben, Strecken, Spiegeln", "g(x) = a · f(b·(x − c)) + d\n\na: Streckung in y-Richtung (negativ: Spiegelung an der x-Achse)\nb: Stauchung in x-Richtung (negativ: Spiegelung an der y-Achse)\nc: Verschiebung nach rechts, d: nach oben\n\nGrundfunktion: 1 x², 2 x³, 3 √x, 4 1/x, 5 |x|, 6 sin x, 7 eˣ",
                ps(p("Grundfkt.", 1, 7, 1, 1), p("a", -5, 5, .25, 1), p("b", -5, 5, .25, 1), p("c", -10, 10, .5, 2), p("d", -10, 10, .5, 1)), (v, s) -> {
            int q = (int) Math.round(v[0]);
            DoubleUnaryOperator f = x -> q == 1 ? x * x : q == 2 ? x * x * x : q == 3 ? Math.sqrt(x) : q == 4 ? 1 / x : q == 5 ? Math.abs(x) : q == 6 ? Math.sin(x) : Math.exp(x);
            plot(s, -8, 8, -8, 8);
            s.func(5, f); s.func(1, x -> v[1] * f.applyAsDouble(v[2] * (x - v[3])) + v[4]);
            String u = v[2] == 1 ? v[3] == 0 ? "x" : "x" + pm(-v[3]) : n(v[2]) + (v[3] == 0 ? "x" : "·(x" + pm(-v[3]) + ")");
            String[] g = {"(" + u + ")²", "(" + u + ")³", "√(" + u + ")", "1/(" + u + ")", "|" + u + "|", "sin(" + u + ")", "e^(" + u + ")"};
            return "f(x) = " + new String[]{"x²", "x³", "√x", "1/x", "|x|", "sin x", "eˣ"}[q - 1] + "   (grau)\ng(x) = " + (v[1] == 1 ? "" : v[1] == -1 ? "−" : n(v[1]) + "·") + g[q - 1] + (v[4] == 0 ? "" : pm(v[4])) + "   (gelb)";
        });
        t(2, 128, "Potenzfunktion", "f(x) = a · xⁿ\n\nn gerade: achsensymmetrisch zur y-Achse; n ungerade: punktsymmetrisch zum Ursprung.\nn negativ: Hyperbel mit den Achsen als Asymptoten.", ps(p("a", -5, 5, .25, 1), p("n", -6, 6, 1, 3)), (v, s) -> {
            int n = (int) Math.round(v[1]);
            plot(s, -4, 4, -6, 6);
            s.func(1, x -> x == 0 && n < 0 ? Double.NaN : v[0] * Math.pow(x, n));
            s.dot(4, 1, v[0], "(1 | " + n(v[0]) + ")");
            return "f(x) = " + (v[0] == 1 ? "" : v[0] == -1 ? "−" : n(v[0]) + "·") + "x" + sup(n) + "\n\n" + (n % 2 == 0 ? "achsensymmetrisch zur y-Achse" : "punktsymmetrisch zum Ursprung") + "\nDefinitionsmenge: " + (n < 0 ? "alle x außer 0" : "alle reellen Zahlen") + "\n" + (n < 0 ? "Asymptoten: x-Achse und y-Achse" : n == 0 ? "konstant" : "Nullstelle x = 0")
                    + "\nf(−2) = " + n(v[0] * Math.pow(-2, n)) + ",  f(2) = " + n(v[0] * Math.pow(2, n)) + "\nAbleitung: f′(x) = " + (n == 0 ? "0" : n(v[0] * n) + "·x" + sup(n - 1));
        });
        t(2, 131, "Wurzelfunktion", "f(x) = a · ⁿ√x = a · x^(1/n)\n\nNur für x ≥ 0 definiert; Umkehrfunktion von xⁿ (an der Winkelhalbierenden gespiegelt).", ps(p("a", -5, 5, .25, 1), p("n", 2, 6, 1, 2)), (v, s) -> {
            double n = Math.round(v[1]);
            plot(s, -1, 9, v[0] < 0 ? -6 : -1, v[0] < 0 ? 1 : 6);
            s.func(1, x -> x < 0 ? Double.NaN : v[0] * Math.pow(x, 1 / n)); s.func(2, x -> x < 0 ? Double.NaN : Math.pow(x, n)); s.func(5, x -> x);
            return "f(x) = " + (v[0] == 1 ? "" : v[0] == -1 ? "−" : n(v[0]) + "·") + (n == 2 ? "" : sup((long) n)) + "√x\n\nf(1) = " + n(v[0]) + "\nf(4) = " + n(v[0] * Math.pow(4, 1 / n)) + "\nf(9) = " + n(v[0] * Math.pow(9, 1 / n)) + "\n\nBlau: Umkehrung x" + sup((long) n) + " (für a = 1)";
        });
        t(2, 133, "Exponentialfunktion, Wachstum", "f(x) = a · bˣ\n\na ist der Anfangswert, b der Wachstumsfaktor: b > 1 Wachstum, 0 < b < 1 Zerfall. Wachstumsrate p = (b − 1)·100 %.\nVerdopplungs- bzw. Halbwertszeit: ln 2 / |ln b|", ps(p("a", -20, 20, .5, 2), p("b", .1, 5, .05, 1.5)), (v, s) -> {
            double b = v[1], h = Math.max(4, Math.abs(v[0]) * 4);
            plot(s, -5, 5, v[0] < 0 ? -h : -h * .1, v[0] < 0 ? h * .1 : h);
            s.func(1, x -> v[0] * Math.pow(b, x)); s.dot(4, 0, v[0], "a");
            boolean one = Math.abs(b - 1) < 1e-9;
            return "f(x) = " + n(v[0]) + " · " + n(b) + "ˣ = " + n(v[0]) + " · e^(" + n(Math.log(b)) + "·x)\n\nRate: " + n((b - 1) * 100) + " % je Schritt\n" + (one ? "konstant" : (b > 1 ? "Verdopplungszeit: " : "Halbwertszeit: ") + n(Math.log(2) / Math.abs(Math.log(b)))) + "\nAsymptote: x-Achse"
                    + "\n\nf(1) = " + n(v[0] * b) + "\nf(5) = " + n(v[0] * Math.pow(b, 5)) + "\nf(10) = " + n(v[0] * Math.pow(b, 10));
        });
        t(2, 134, "Logarithmusfunktion", "f(x) = log_b(x), Umkehrfunktion von bˣ. Definiert für x > 0, Nullstelle immer bei x = 1, senkrechte Asymptote ist die y-Achse.", ps(p("Basis b", .1, 20, .1, 2)), (v, s) -> {
            double b = v[0];
            plot(s, -4, 9, -5, 6);
            if (Math.abs(b - 1) < 1e-9) return "Die Basis 1 ist nicht erlaubt.";
            s.func(1, x -> x <= 0 ? Double.NaN : Math.log(x) / Math.log(b)); s.func(2, x -> Math.pow(b, x)); s.func(5, x -> x); s.dot(4, 1, 0, null);
            return "f(x) = log_" + n(b) + "(x)\n\nf(1) = 0\nf(" + n(b) + ") = 1\nf(10) = " + n(Math.log(10) / Math.log(b)) + "\nf(100) = " + n(Math.log(100) / Math.log(b)) + "\n" + (b > 1 ? "steigend" : "fallend") + "\n\nBlau: Umkehrfunktion " + n(b) + "ˣ";
        });
        t(2, 135, "Sinus- und Kosinusfunktion", "f(x) = a · sin(b·(x − c)) + d   (x im Bogenmaß)\n\n|a| Amplitude, Periode p = 2π/|b|, c Verschiebung nach rechts, d Mittellinie.\nKosinus ist der um π/2 nach links verschobene Sinus.", ps(p("a", -5, 5, .25, 2), p("b", -5, 5, .25, 1), p("c", -6, 6, .25, 0), p("d", -5, 5, .5, 0)), (v, s) -> {
            double h = Math.abs(v[0]) + Math.abs(v[3]) + 1;
            plot(s, -7, 7, -h, h);
            s.func(1, x -> v[0] * Math.sin(v[1] * (x - v[2])) + v[3]); s.func(2, x -> v[0] * Math.cos(v[1] * (x - v[2])) + v[3]); s.func(5, x -> v[3]);
            return "f(x) = " + n(v[0]) + "·sin(" + n(v[1]) + (v[2] == 0 ? "x)" : "·(x" + pm(-v[2]) + "))") + (v[3] == 0 ? "" : pm(v[3])) + "   (gelb)\nmit Kosinus: blau\n\nAmplitude: " + n(Math.abs(v[0])) + "\nPeriode: " + (v[1] == 0 ? "–" : n(2 * Math.PI / Math.abs(v[1]))) + "\nWertemenge: [" + n(v[3] - Math.abs(v[0])) + "; " + n(v[3] + Math.abs(v[0])) + "]";
        });
        t(2, 137, "Tangensfunktion", "f(x) = a · tan(b·x) mit tan x = sin x / cos x\n\nPeriode π/|b|, senkrechte Asymptoten dort, wo der Kosinus 0 ist.", ps(p("a", -5, 5, .25, 1), p("b", -4, 4, .25, 1)), (v, s) -> {
            plot(s, -7, 7, -6, 6);
            s.func(1, x -> v[0] * Math.tan(v[1] * x));
            if (v[1] != 0) for (int i = -20; i <= 20; i++) { double x = (i + .5) * Math.PI / v[1]; if (Math.abs(x) < 7) s.dash(5, x, -6, x, 6); }
            return "f(x) = " + n(v[0]) + "·tan(" + n(v[1]) + "·x)\n\nPeriode: " + (v[1] == 0 ? "–" : n(Math.PI / Math.abs(v[1])) + "\nAsymptoten: x = " + n(Math.PI / 2 / Math.abs(v[1])) + " + k · " + n(Math.PI / Math.abs(v[1])) + "\nNullstellen: x = k · " + n(Math.PI / Math.abs(v[1])));
        });
        t(2, 138, "Betragsfunktion", "|x| ist der Abstand von 0:  |x| = x für x ≥ 0,  |x| = −x für x < 0.\n\nf(x) = a · |x − b| + c hat einen Knick bei (b | c).", ps(p("a", -5, 5, .25, 1), p("b", -10, 10, .5, 1), p("c", -10, 10, .5, -2)), (v, s) -> {
            double h = Math.max(6, 1.3 * Math.max(Math.abs(v[1]), Math.abs(v[2])));
            plot(s, -h, h, -h, h);
            s.func(1, x -> v[0] * Math.abs(x - v[1]) + v[2]); s.dot(3, v[1], v[2], "(" + n(v[1]) + " | " + n(v[2]) + ")");
            double q = -v[2] / v[0];
            return "f(x) = " + (v[0] == 1 ? "" : v[0] == -1 ? "−" : n(v[0]) + "·") + "|x" + (v[1] == 0 ? "" : pm(-v[1])) + "|" + (v[2] == 0 ? "" : pm(v[2])) + "\n\nNullstellen: " + (v[0] == 0 ? v[2] == 0 ? "überall" : "keine" : q < 0 ? "keine" : q == 0 ? "x = " + n(v[1]) : "x₁ = " + n(v[1] - q) + "   x₂ = " + n(v[1] + q));
        });
        t(2, 123, "Ganzrationale Funktion 3. Grades", "f(x) = a·x³ + b·x² + c·x + d\n\nErste Ableitung f′(x) = 3ax² + 2bx + c: Nullstellen mit Vorzeichenwechsel sind Hoch- oder Tiefpunkte.\nZweite Ableitung f″(x) = 6ax + 2b: Nullstelle ist der Wendepunkt.", ps(p("a", -5, 5, .25, 1), p("b", -20, 20, .5, 0), p("c", -20, 20, .5, -3), p("d", -20, 20, .5, 0)), (v, s) -> {
            double a = v[0], b = v[1], c = v[2], d = v[3];
            DoubleUnaryOperator f = x -> ((a * x + b) * x + c) * x + d;
            double[] r = roots3(a, b, c, d), e = roots2(3 * a, 2 * b, c);
            double[] all = java.util.Arrays.copyOf(r, r.length + e.length);
            System.arraycopy(e, 0, all, r.length, e.length);
            around(s, f, all, 2);
            StringBuilder t = new StringBuilder("f(x) = " + polyText(a, b, c, d) + "\nf′(x) = " + polyText(3 * a, 2 * b, c) + "\nf″(x) = " + polyText(6 * a, 2 * b) + "\n\nNullstellen: " + (r.length == 0 ? "keine" : list(r)));
            for (double x : r) s.dot(4, x, 0, null);
            for (double x : e) {
                double k = 6 * a * x + 2 * b;
                if (Math.abs(k) < 1e-9) continue;
                s.dot(3, x, f.applyAsDouble(x), k > 0 ? "T" : "H");
                t.append("\n").append(k > 0 ? "Tiefpunkt" : "Hochpunkt").append(" (").append(n(x)).append(" | ").append(n(f.applyAsDouble(x))).append(")");
            }
            if (a != 0) { double x = -b / (3 * a) + 0.0; s.dot(2, x, f.applyAsDouble(x), "W"); t.append("\nWendepunkt (").append(n(x)).append(" | ").append(n(f.applyAsDouble(x))).append(")"); }
            return t.toString();
        });
    }

    /** Thema „Eigene Funktion“: Wertetabelle, Nullstellen und Ausschnitt. */
    public static String own(String term, double[] v, Scene s) {
        DoubleUnaryOperator f;
        try { f = Expr.parse(term); } catch (IllegalArgumentException e) { s.text(4, 0, 0, e.getMessage(), 0); s.view(-1, -1, 1, 1); return "f(x) = " + term + "\n\n" + e.getMessage(); }
        double a = Math.min(v[0], v[1]), b = Math.max(v[0], v[1]);
        if (a == b) b = a + 1;
        double[] y = new double[401];
        List<Double> ok = new ArrayList<>();
        for (int i = 0; i <= 400; i++) { y[i] = f.applyAsDouble(a + (b - a) * i / 400); if (!Double.isNaN(y[i]) && !Double.isInfinite(y[i])) ok.add(y[i]); }
        java.util.Collections.sort(ok);
        double lo = -1, hi = 1;
        if (!ok.isEmpty()) { // Ausreißer an Polstellen nicht den Maßstab bestimmen lassen
            double q1 = ok.get(ok.size() / 10), q9 = ok.get(ok.size() * 9 / 10), w = Math.max(q9 - q1, 1e-3) * 1.5;
            lo = Math.max(ok.get(0), q1 - w); hi = Math.min(ok.get(ok.size() - 1), q9 + w);
        }
        double h = Math.max(hi - lo, 1e-3);
        if (lo > 0 && lo < h) lo = 0;
        if (hi < 0 && -hi < h) hi = 0;
        plot(s, a, b, lo - h * .08, hi + h * .08);
        s.func(1, f);
        StringBuilder t = new StringBuilder("f(x) = " + term + "\n\n"), z = new StringBuilder();
        double x = v[2], fx = f.applyAsDouble(x), e = 1e-5 * Math.max(1, Math.abs(x)), ab = (f.applyAsDouble(x + e) - f.applyAsDouble(x - e)) / (2 * e);
        t.append("f(").append(n(x)).append(") = ").append(n(fx)).append("\nSteigung dort ≈ ").append(n(Math.round(ab * 1e4) / 1e4));
        if (!Double.isNaN(fx) && !Double.isInfinite(fx)) s.dot(4, x, fx, n(fx));
        int found = 0;
        for (int i = 0; i < 400 && found < 12; i++) {
            double l = a + (b - a) * i / 400, r = a + (b - a) * (i + 1) / 400;
            double root = Double.NaN;
            if (y[i] == 0) root = l;
            else if (y[i] * y[i + 1] < 0) {
                double yl = y[i];
                for (int k = 0; k < 60; k++) { double m = (l + r) / 2, ym = f.applyAsDouble(m); if (yl * ym <= 0) r = m; else { l = m; yl = ym; } }
                if (Math.abs(f.applyAsDouble(r)) < 1e-6 * Math.max(1, h)) root = r; // sonst Polstelle
            } else if (i == 399 && y[400] == 0) root = b;
            if (Double.isNaN(root)) continue;
            s.dot(3, round(root), 0, null);
            z.append(found++ > 0 ? ";  " : "").append(n(round(root)));
        }
        t.append("\n\nNullstellen im Bereich: ").append(found == 0 ? "keine gefunden" : z).append("\n\nWertetabelle:");
        for (int i = 0; i <= 10; i++) { double u = round(a + (b - a) * i / 10); t.append("\nx = ").append(n(u)).append("   →   ").append(n(f.applyAsDouble(u))); }
        return t.toString();
    }
}
