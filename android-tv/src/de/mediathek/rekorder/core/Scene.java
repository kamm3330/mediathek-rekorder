package de.mediathek.rekorder.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/** Zeichnung in mathematischen Koordinaten (y nach oben), unabhängig von Android. */
public final class Scene {
    public static final int LINE = 0, FILL = 1, CIRCLE = 2, TEXT = 3, FUNC = 4, DOT = 5;
    /** Farben: 0 Text, 1 Hauptfarbe, 2 Blau, 3 Grün, 4 Rot, 5 gedämpft. */
    public static final class Op {
        public int kind, color;
        public double[] p;
        public boolean dash;
        public String text;
        /** Text: −1 links vom Punkt, 0 mittig, 1 rechts davon. */
        public int side;
        public DoubleUnaryOperator f;
    }

    public final List<Op> ops = new ArrayList<>();
    public double x0 = -10, y0 = -10, x1 = 10, y1 = 10;
    /** Koordinatensystem zeichnen; equal = gleicher Maßstab auf beiden Achsen. */
    public boolean axes, equal = true;

    public Scene view(double x0, double y0, double x1, double y1) {
        this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
        return this;
    }

    /** Ausschnitt an alle Punkte anpassen. */
    public void fit() {
        double a = 1e300, b = 1e300, c = -1e300, d = -1e300;
        for (Op o : ops) {
            if (o.kind == FUNC) continue;
            double r = o.kind == CIRCLE ? o.p[2] : 0;
            int n = o.kind == CIRCLE ? 2 : o.p.length;
            for (int i = 0; i + 1 < n; i += 2) {
                a = Math.min(a, o.p[i] - r); c = Math.max(c, o.p[i] + r);
                b = Math.min(b, o.p[i + 1] - r); d = Math.max(d, o.p[i + 1] + r);
            }
        }
        if (a > c) return;
        double m = Math.max(Math.max(c - a, d - b) * .1, 1e-6);
        view(a - m, b - m, c + m, d + m);
    }

    private Op add(int kind, int color, double... p) {
        Op o = new Op();
        o.kind = kind; o.color = color; o.p = p;
        ops.add(o);
        return o;
    }

    public void line(int color, double... p) { add(LINE, color, p); }

    public void dash(int color, double... p) { add(LINE, color, p).dash = true; }

    /** Gefüllte Fläche mit Rand. */
    public void poly(int color, double... p) {
        add(FILL, color, p);
        double[] q = java.util.Arrays.copyOf(p, p.length + 2);
        q[p.length] = p[0]; q[p.length + 1] = p[1];
        add(LINE, color, q);
    }

    public void circle(int color, double x, double y, double r) { add(CIRCLE, color, x, y, r); }

    public void dot(int color, double x, double y, String t) {
        add(DOT, color, x, y);
        if (t != null) text(color, x, y, t, 1);
    }

    public void text(int color, double x, double y, String t, int side) {
        Op o = add(TEXT, color, x, y);
        o.text = t; o.side = side;
    }

    public void func(int color, DoubleUnaryOperator f) { add(FUNC, color).f = f; }

    /** Kreisbogen bzw. -sektor als Streckenzug (Grad). */
    public static double[] arc(double x, double y, double r, double from, double to) {
        int n = Math.max(4, (int) Math.ceil(Math.abs(to - from) / 4));
        double[] p = new double[2 * n + 2];
        for (int i = 0; i <= n; i++) {
            double w = Math.toRadians(from + (to - from) * i / n);
            p[2 * i] = x + r * Math.cos(w);
            p[2 * i + 1] = y + r * Math.sin(w);
        }
        return p;
    }

    /** Raumpunkt (z nach oben) nach Drehung um die Hochachse, von schräg oben gesehen. */
    public static double[] p3(double x, double y, double z, double turn) {
        double t = Math.toRadians(turn), u = x * Math.cos(t) - y * Math.sin(t), v = x * Math.sin(t) + y * Math.cos(t);
        return new double[]{u, z * .94 + v * .34};
    }

    /** Raumkurve/-strecke: je drei Werte ein Punkt. */
    public void line3(int color, double turn, double... p) {
        double[] q = new double[p.length / 3 * 2];
        for (int i = 0; i < p.length / 3; i++) System.arraycopy(p3(p[3 * i], p[3 * i + 1], p[3 * i + 2], turn), 0, q, 2 * i, 2);
        line(color, q);
    }

    public void ring3(int color, double r, double z) {
        double[] q = new double[2 * 61];
        for (int i = 0; i <= 60; i++) System.arraycopy(p3(r * Math.cos(i * Math.PI / 30), r * Math.sin(i * Math.PI / 30), z, 0), 0, q, 2 * i, 2);
        line(color, q);
    }

    public void text3(int color, double turn, double x, double y, double z, String t, int side) {
        double[] q = p3(x, y, z, turn);
        text(color, q[0], q[1], t, side);
    }
}
