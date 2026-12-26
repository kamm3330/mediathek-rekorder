package de.mediathek.rekorder.game;

import java.util.Random;

/** Grundlage der Echtzeitspiele (ohne Android, am PC testbar). Die Oberfläche ruft step() 60-mal je Sekunde auf. */
public abstract class Arcade {
    public static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3, OK = 4, TURN = 5, DROP = 6;
    /** Schwierigkeit 0–2, von der Oberfläche gesetzt. */
    public int skill = 1;
    public int score;
    public boolean over;
    /** Laufende Spielzeit in Sekunden. */
    public double time;
    public Random rnd = new Random();

    /** held: gehaltene Tasten nach UP … OK. */
    public abstract void step(double dt, boolean[] held);
    /** Taste gedrückt (ohne Wiederholungen). */
    public abstract void press(int key);
    public abstract String save();

    /** Zahlen und Texte hintereinander, durch Leerzeichen getrennt. */
    static final class Out {
        private final StringBuilder b = new StringBuilder();
        Out add(double... v) {
            for (double x : v) {
                if (b.length() > 0) b.append(' ');
                if (x == Math.rint(x) && Math.abs(x) < 1e9) b.append((long) x); else b.append((float) x);
            }
            return this;
        }
        Out add(int[] v) { for (int x : v) add(x); return this; }
        Out add(boolean v) { return add(v ? 1 : 0); }
        @Override public String toString() { return b.toString(); }
    }

    static final class In {
        private final String[] p;
        private int i;
        In(String s) { p = s.split(" "); }
        double num() { return Double.parseDouble(p[i++]); }
        int integer() { return (int) num(); }
        boolean bool() { return integer() != 0; }
        void into(int[] a) { for (int k = 0; k < a.length; k++) a[k] = integer(); }
        /** Anzahl einer folgenden Liste. */
        int count(int max) {
            int n = integer();
            if (n < 0 || n > max) throw new IllegalArgumentException();
            return n;
        }
        void done() { if (i != p.length) throw new IllegalArgumentException(); }
    }
}
