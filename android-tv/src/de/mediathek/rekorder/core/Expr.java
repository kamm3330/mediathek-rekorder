package de.mediathek.rekorder.core;

import java.util.Locale;
import java.util.function.DoubleUnaryOperator;

/** Funktionsterm in x, z. B. „2x^2 - 3sin(x) + 1“ (auch mit Komma, ·, ², Wurzel, |x|). */
public final class Expr {
    private final String s;
    private int i;

    private Expr(String s) { this.s = s; }

    /** Wirft IllegalArgumentException mit einer verständlichen Meldung. */
    public static DoubleUnaryOperator parse(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("^\\s*(f\\s*\\(\\s*x\\s*\\)|y)\\s*=", "").replaceAll("\\s+", "").replace(',', '.').replace('·', '*').replace('×', '*')
                .replace('÷', '/').replace(':', '/').replace('−', '-').replace('–', '-').replace("²", "^2").replace("³", "^3").replace("√", "wurzel").replace("π", "pi").replace("**", "^");
        if (t.isEmpty()) throw new IllegalArgumentException("Bitte einen Term eingeben");
        Expr e = new Expr(t);
        DoubleUnaryOperator r = e.sum();
        if (e.i < t.length()) throw new IllegalArgumentException("Unerwartetes Zeichen „" + t.charAt(e.i) + "“");
        return r;
    }

    private char c() { return i < s.length() ? s.charAt(i) : 0; }

    private boolean eat(char x) {
        if (c() != x) return false;
        i++;
        return true;
    }

    private DoubleUnaryOperator sum() {
        DoubleUnaryOperator a = product();
        while (true) {
            final DoubleUnaryOperator l = a;
            if (eat('+')) { DoubleUnaryOperator r = product(); a = x -> l.applyAsDouble(x) + r.applyAsDouble(x); }
            else if (eat('-')) { DoubleUnaryOperator r = product(); a = x -> l.applyAsDouble(x) - r.applyAsDouble(x); }
            else return a;
        }
    }

    private DoubleUnaryOperator product() {
        DoubleUnaryOperator a = sign();
        while (true) {
            final DoubleUnaryOperator l = a;
            if (eat('*')) { DoubleUnaryOperator r = sign(); a = x -> l.applyAsDouble(x) * r.applyAsDouble(x); }
            else if (eat('/')) { DoubleUnaryOperator r = sign(); a = x -> l.applyAsDouble(x) / r.applyAsDouble(x); }
            else if (c() == '(' || Character.isLetterOrDigit(c())) { DoubleUnaryOperator r = power(); a = x -> l.applyAsDouble(x) * r.applyAsDouble(x); } // 2x, 3(x+1)
            else return a;
        }
    }

    private DoubleUnaryOperator sign() {
        if (eat('-')) { DoubleUnaryOperator r = sign(); return x -> -r.applyAsDouble(x); }
        if (eat('+')) return sign();
        return power();
    }

    private DoubleUnaryOperator power() {
        DoubleUnaryOperator b = atom();
        if (!eat('^')) return b;
        DoubleUnaryOperator e = sign(); // rechtsbündig: 2^3^2 = 2^(3^2)
        return x -> Math.pow(b.applyAsDouble(x), e.applyAsDouble(x));
    }

    private DoubleUnaryOperator atom() {
        if (eat('(')) {
            DoubleUnaryOperator r = sum();
            if (!eat(')')) throw new IllegalArgumentException("Klammer „)“ fehlt");
            return r;
        }
        if (eat('|')) {
            DoubleUnaryOperator r = sum();
            if (!eat('|')) throw new IllegalArgumentException("Zweiter Betragsstrich fehlt");
            return x -> Math.abs(r.applyAsDouble(x));
        }
        int a = i;
        while (Character.isDigit(c()) || c() == '.') i++;
        if (i > a) {
            try {
                double v = Double.parseDouble(s.substring(a, i));
                return x -> v;
            } catch (NumberFormatException e) { throw new IllegalArgumentException("Ungültige Zahl „" + s.substring(a, i) + "“"); }
        }
        String[] f = {"arcsin", "arccos", "arctan", "asin", "acos", "atan", "wurzel", "sqrt", "sin", "cos", "tan", "exp", "abs", "sgn", "ln", "lg", "log"};
        for (String n : f) {
            if (!s.startsWith(n, i)) continue;
            i += n.length();
            DoubleUnaryOperator r = c() == '(' ? atom() : power(); // sin x, wurzel x
            switch (n) {
                case "arcsin": case "asin": return x -> Math.asin(r.applyAsDouble(x));
                case "arccos": case "acos": return x -> Math.acos(r.applyAsDouble(x));
                case "arctan": case "atan": return x -> Math.atan(r.applyAsDouble(x));
                case "wurzel": case "sqrt": return x -> Math.sqrt(r.applyAsDouble(x));
                case "sin": return x -> Math.sin(r.applyAsDouble(x));
                case "cos": return x -> Math.cos(r.applyAsDouble(x));
                case "tan": return x -> Math.tan(r.applyAsDouble(x));
                case "exp": return x -> Math.exp(r.applyAsDouble(x));
                case "abs": return x -> Math.abs(r.applyAsDouble(x));
                case "sgn": return x -> Math.signum(r.applyAsDouble(x));
                case "ln": return x -> Math.log(r.applyAsDouble(x));
                default: return x -> Math.log10(r.applyAsDouble(x));
            }
        }
        if (s.startsWith("pi", i)) { i += 2; return x -> Math.PI; }
        if (eat('e')) return x -> Math.E;
        if (eat('x')) return x -> x;
        if (c() == 0) throw new IllegalArgumentException("Der Term ist unvollständig");
        throw new IllegalArgumentException("„" + c() + "“ ist hier nicht erlaubt");
    }
}
