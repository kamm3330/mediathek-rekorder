package de.mediathek.rekorder.saver;

import java.util.Locale;

/** Alle Regler. Reines Java (auch am PC testbar), Werte als int. */
final class Params {
    // Reihenfolge = Reihenfolge im Menü
    static final int SCHEMA = 0, HELL = 1, SATT = 2, TON = 3, RING = 4, SCHRITT = 5, DUNKEL = 6,
            R0 = 7, R1 = 8, G0 = 9, G1 = 10, B0 = 11, B1 = 12,
            TEMPO = 13, MENGE = 14, ANZAHL = 15, PIXEL = 16, RAND = 17, RAHMEN = 18, RAHMENHELL = 19,
            SUCHE = 20, STAND = 21, COUNT = 22;

    static final String[] KEY = {"farbschema", "helligkeit", "saettigung", "farbton", "ring", "farbschritt", "dunkel",
            "rot_von", "rot_bis", "gruen_von", "gruen_bis", "blau_von", "blau_bis",
            "tempo", "menge", "anzahl", "pixel", "randabstand", "rahmen", "rahmen_hell", "suche", "standzeit"};
    static final String[] LABEL = {"Farbschema", "Helligkeit", "Sättigung", "Farbton drehen", "Farbwechsel je Ring",
            "Farbschritt (Ringbreite)", "Dunkelste Stufe",
            "Rot von", "Rot bis", "Grün von", "Grün bis", "Blau von", "Blau bis",
            "Tempo", "Menge der Rechtecke", "Feste Anzahl (statt Menge)", "Pixelgröße", "Randabstand neuer Vierecke", "Rahmenbreite", "Rahmenhelligkeit",
            "Suchversuche (Bild voll)", "Standzeit fertiges Bild"};

    static final String[] SCHEMEN = {"Original", "Eigene (Rot/Grün/Blau)", "Regenbogen", "Warm / Feuer", "Kalt / Ozean",
            "Gold", "Wald", "Violett", "Pastell", "Neon", "Graustufen"};
    static final int EIGENE = 1;
    static final int[] TEMPI = {1000, 2000, 5000, 10000, 15000, 20000, 30000, 50000, 75000, 100000, 200000, 400000};
    /**
     * Teiler F (in Hundertsteln) aus plot.py: max = Breite * Höhe / (F * 6000). 0 = Zufall zz(2,5) wie im Original.
     * Kleiner Teiler = mehr Rechtecke, daher absteigend: Regler nach rechts = mehr.
     */
    static final int[] TEILER = {0, 5000, 3000, 2000, 1500, 1000, 800, 600, 500, 400, 350, 300, 250, 200, 175, 150, 125, 100,
            80, 60, 50, 40, 30, 20, 15, 10};
    /** Bildschirmfläche in Pixeln, für die Anzeige der Anzahl */
    static int area = 1920 * 1080;

    static int count(int area, float teiler) { return Math.max(1, (int) (area / (teiler * 6000))); }

    /** Farbschritt in Hundertstel; 100 = Original */
    static final int[] SCHRITTE = {10, 20, 30, 50, 75, 100, 150, 200, 300, 400, 600, 800, 1200, 2000};
    static final int[] SUCHEN = {50, 100, 200, 500, 1000, 2000, 5000};

    static final int[] MIN = {0, 20, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0};
    static final int[] MAX = {SCHEMEN.length - 1, 250, 250, 355, 180, SCHRITTE.length - 1, 150,
            255, 255, 255, 255, 255, 255, TEMPI.length - 1, TEILER.length - 1, 500, 8, 100, 20, 255, SUCHEN.length - 1, 120};
    static final int[] STEP = {1, 5, 5, 5, 5, 1, 1, 5, 5, 5, 5, 5, 5, 1, 1, 5, 1, 5, 1, 5, 1, 1};
    static final int[] DEF = {0, 100, 100, 0, 0, 5, 3, 20, 200, 20, 200, 20, 200, 5, 0, 0, 1, 50, 4, 255, 2, 8};

    final int[] v = DEF.clone();

    Params copy() {
        Params p = new Params();
        System.arraycopy(v, 0, p.v, 0, COUNT);
        return p;
    }

    void set(int i, int value) { v[i] = Math.max(MIN[i], Math.min(MAX[i], value)); }

    /** Ändert die Gestalt des Bildes -> neu zeichnen nötig (alles andere färbt nur um) */
    static boolean needsRestart(int i) {
        return i == MENGE || i == ANZAHL || i == PIXEL || i == RAND || i == RAHMEN;
    }

    static boolean isColor(int i) { return i <= B1 || i == RAHMENHELL; }

    String text(int i) {
        int x = v[i];
        switch (i) {
            case SCHEMA: return SCHEMEN[x];
            case HELL: case SATT: return x + " %";
            case TON: case RING: return x + "°";
            case SCHRITT: return String.format(Locale.GERMANY, "%.2f", SCHRITTE[x] / 100f);
            case TEMPO: return String.format(Locale.GERMANY, "%,d Pixel/s", TEMPI[x]);
            case MENGE:
                if (x == 0) return "Zufall " + count(area, 4) + "–" + count(area, 2);
                return String.format(Locale.GERMANY, "%d (Teiler %.2f)", count(area, TEILER[x] / 100f), TEILER[x] / 100f);
            case ANZAHL: return x == 0 ? "aus" : String.valueOf(x);
            case SUCHE: return String.valueOf(SUCHEN[x]);
            case RAND: return x + " Pixel";
            case STAND: return x + " s";
            default: return String.valueOf(x);
        }
    }

    String dump() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < COUNT; i++) sb.append(KEY[i]).append('=').append(v[i]).append("   # ").append(text(i)).append('\n');
        return sb.toString();
    }

    /** Kurzform für Sets: schluessel=wert;… */
    String pack() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < COUNT; i++) sb.append(KEY[i]).append('=').append(v[i]).append(';');
        return sb.toString();
    }

    /** Liest pack() oder dump(); fehlende Schlüssel bekommen den Standardwert, unbekannte werden übergangen. */
    static Params parse(String s) {
        Params p = new Params();
        for (String part : s.split("[;\n]")) {
            int e = part.indexOf('=');
            if (e < 0) continue;
            String val = part.substring(e + 1);
            int c = val.indexOf('#');
            if (c >= 0) val = val.substring(0, c);
            for (int i = 0; i < COUNT; i++) {
                if (!KEY[i].equals(part.substring(0, e).trim())) continue;
                try { p.set(i, Integer.parseInt(val.trim())); } catch (NumberFormatException ignored) { }
            }
        }
        return p;
    }
}
