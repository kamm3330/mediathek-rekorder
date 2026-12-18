package de.mediathek.rekorder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Start nach der Anmeldung über ~/.config/autostart (XFCE, GNOME, KDE …). */
final class Autostart {
    private Autostart() {}

    private static File file() {
        String x = System.getenv("XDG_CONFIG_HOME");
        File base = x != null && !x.isEmpty() ? new File(x) : new File(Prefs.home(), ".config");
        return new File(base, "autostart/mediathek-rekorder.desktop");
    }

    static boolean enabled() {
        File f = file();
        if (!f.isFile()) return false;
        try {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            return !s.contains("Hidden=true") && !s.contains("X-GNOME-Autostart-enabled=false");
        } catch (Exception e) {
            return false;
        }
    }

    static void set(boolean on) throws Exception {
        File f = file();
        if (!on) {
            if (f.exists() && !f.delete()) throw new IllegalStateException("Kann " + f + " nicht löschen");
            return;
        }
        f.getParentFile().mkdirs();
        String s = "[Desktop Entry]\nType=Application\nName=Mediathek Rekorder\nComment=Mediathek-Filme suchen, aufnehmen und abspielen\n"
                + "Exec=mediathek-rekorder\nIcon=mediathek-rekorder\nTerminal=false\nX-GNOME-Autostart-enabled=true\n";
        Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8));
    }
}
