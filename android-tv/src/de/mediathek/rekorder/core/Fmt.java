package de.mediathek.rekorder.core;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Fmt {
    private Fmt() {}

    public static String bytes(long b) {
        if (b >= 1000000000L) return String.format(Locale.GERMAN, "%.2f GB", b / 1e9);
        if (b >= 1000000L) return String.format(Locale.GERMAN, "%.0f MB", b / 1e6);
        return String.format(Locale.GERMAN, "%.0f kB", b / 1e3);
    }

    public static String date(long sec) {
        return sec <= 0 ? "" : new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(new Date(sec * 1000));
    }

    public static String duration(long sec) {
        if (sec <= 0) return "";
        long m = Math.max(1, Math.round(sec / 60.0));
        return m < 60 ? m + " Min" : String.format(Locale.GERMAN, "%d:%02d Std", m / 60, m % 60);
    }

    public static String eta(long sec) {
        if (sec < 60) return sec + " s";
        if (sec < 3600) return sec / 60 + " Min";
        return String.format(Locale.GERMAN, "%d:%02d Std", sec / 3600, sec / 60 % 60);
    }

    /** Dateiname, der auf Linux, Windows und im SFTP gültig ist. */
    public static String fileName(String s) {
        s = s.replaceAll("[\\\\/:|]", " - ").replaceAll("[*?\"<>\\p{Cntrl}]", "")
                .replaceAll("\\s+", " ").replaceAll("( - )+", " - ").trim();
        while (s.startsWith(".")) s = s.substring(1).trim();
        while (s.endsWith(".") || s.endsWith("-")) s = s.substring(0, s.length() - 1).trim();
        while (s.getBytes(StandardCharsets.UTF_8).length > 180) {
            s = s.substring(0, s.offsetByCodePoints(s.length(), -1)).trim();
        }
        return s.isEmpty() ? "Film" : s;
    }
}
