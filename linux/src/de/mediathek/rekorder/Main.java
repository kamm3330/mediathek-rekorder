package de.mediathek.rekorder;

import javax.swing.SwingUtilities;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;

/** Startpunkt. Aufruf: mediathek-rekorder [--fenster] */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        System.setProperty("awt.useSystemAAFontSettings", "lcd");
        System.setProperty("swing.aatext", "true");
        boolean window = false;
        for (String a : args) {
            if (a.equals("--apps")) { Launcher.main(args); return; }
            if (a.equals("--fenster") || a.equals("--window")) window = true;
            if (a.equals("--version")) { System.out.println("Mediathek Rekorder " + version()); return; }
        }
        Prefs.load();
        // Nur eine Instanz (sonst arbeiten zwei Rekorder dieselbe Auftragsliste ab)
        File lockFile = new File(Prefs.dir(), "lock");
        FileLock lock = new RandomAccessFile(lockFile, "rw").getChannel().tryLock();
        if (lock == null) {
            Control.send(Control.PORT, "front");
            System.err.println("Mediathek Rekorder läuft bereits.");
            System.exit(1);
        }
        Jobs.load();
        Prefs.applyE2();
        boolean full = !window && Prefs.bool("fullscreen", true);
        SwingUtilities.invokeLater(() -> {
            App.start(full);
            App.push(new SearchPage());
            Recorder.kick();
            Control.listen();
        });
    }

    static String version() {
        String v = Main.class.getPackage().getImplementationVersion();
        return v == null ? "dev" : v;
    }
}
