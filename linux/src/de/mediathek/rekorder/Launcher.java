package de.mediathek.rekorder;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.KeyboardFocusManager;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Apps-Menü: eigenständiges Programm, läuft ab der Anmeldung unsichtbar im Hintergrund
 * („mediathek-apps --hintergrund“ im Autostart) und erscheint mit der APPS-Taste der Fernbedienung
 * (per udev auf F12 gelegt, XFCE-Kürzel F12 ruft „mediathek-apps“ auf, das nur „show“ an Port 47823 schickt).
 * Einträge: ~/.config/mediathek-rekorder/apps.txt, Zeilen „Name = Befehl“; „*Name = …“ startet mit TVB_MAUS=1 (Mausmodus).
 */
final class Launcher {
    static final int PORT = 47823;
    private static final String TITLE = "Apps-Menü";
    private static final String DEFAULTS = String.join("\n",
            "# APPS-Menü der Fernbedienung: Name = Befehl",
            "# Programme, die nicht installiert sind, werden ausgeblendet. Der Mediathek Rekorder steht immer oben.",
            "# * vor dem Namen: Mausmodus (Pfeiltasten bewegen den Mauszeiger, OK klickt), z. B. *Links = tv-browser http://…",
            "VLC = vlc",
            "Kodi = kodi",
            "Firefox = firefox",
            "Chromium = chromium",
            "Dateimanager = thunar",
            "Terminal = xfce4-terminal",
            "");

    private static JFrame frame;
    private static Ui.TvList<String> list;
    private static Ui.Label head;
    private static final List<Runnable> acts = new ArrayList<>();
    private static long shownAt;

    private Launcher() {}

    static void main(String[] args) throws Exception {
        boolean background = false;
        for (String a : args) if (a.equals("--hintergrund") || a.equals("--background")) background = true;
        Prefs.load();
        ServerSocket ss;
        try {
            ss = new ServerSocket(PORT, 4, InetAddress.getLoopbackAddress());
        } catch (Exception e) { // läuft schon
            if (!background) Control.send(PORT, "show");
            return;
        }
        boolean show = !background;
        watchRemote();
        SwingUtilities.invokeLater(() -> {
            build();
            if (show) Launcher.show();
        });
        while (true) {
            try (Socket s = ss.accept()) {
                s.setSoTimeout(2000);
                String cmd = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8)).readLine();
                cmd = cmd == null ? "" : cmd.trim();
                if (cmd.equals("show")) SwingUtilities.invokeLater(Launcher::toggle);
                else if (cmd.equals("quit")) System.exit(0);
            } catch (Exception ignored) { }
        }
    }

    // ------------------------------------------------------------------ Fire-TV-Fernbedienung

    /**
     * Die APPS-Taste der Fire-TV-Fernbedienung sendet einen herstellereigenen Bericht (ID 0xEF, Code 0xA3), den der Linux-Kernel verwirft.
     * Deshalb direkt die Rohdaten (/dev/hidrawN, per udev-Regel für den Benutzer freigegeben) lesen:
     * Bericht 0xEF (Amazon) mit Code 0xA3 = APPS gedrückt -> Menü zeigen/schließen. Fernbedienung schläft/wacht -> neu öffnen.
     */
    private static void watchRemote() {
        Thread t = new Thread(() -> {
            while (true) {
                File dev = findRemote();
                if (dev != null) {
                    try (java.io.FileInputStream in = new java.io.FileInputStream(dev)) {
                        byte[] b = new byte[64];
                        boolean down = false;
                        int n;
                        while ((n = in.read(b)) > 0) {
                            boolean apps;
                            if ((b[0] & 0xff) == 0xef && n >= 2) { // Amazon-Bericht: bis zu 3 Tastencodes à 8 Bit
                                apps = false;
                                for (int i = 1; i < Math.min(n, 4); i++) if ((b[i] & 0xff) == 0xa3) apps = true;
                            } else if (b[0] == 2 && n >= 5) { // Consumer-Bericht: zwei 16-Bit-Codes
                                int c1 = (b[1] & 0xff) | (b[2] & 0xff) << 8, c2 = (b[3] & 0xff) | (b[4] & 0xff) << 8;
                                apps = c1 == 0xa3 || c2 == 0xa3;
                            } else continue;
                            if (apps && !down) SwingUtilities.invokeLater(Launcher::toggle);
                            down = apps;
                        }
                    } catch (Exception ignored) { }
                }
                try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
            }
        }, "fire-remote");
        t.setDaemon(true);
        t.start();
    }

    private static File findRemote() {
        File[] hs = new File("/sys/class/hidraw").listFiles();
        if (hs == null) return null;
        for (File h : hs) {
            try {
                String ev = new String(Files.readAllBytes(new File(h, "device/uevent").toPath()), StandardCharsets.UTF_8);
                File dev = new File("/dev", h.getName());
                if (ev.contains("HID_ID=0005:00000171:00000420") && dev.canRead()) return dev;
            } catch (Exception ignored) { }
        }
        return null;
    }

    // ------------------------------------------------------------------ Fenster

    private static void build() {
        Dimension sz = Toolkit.getDefaultToolkit().getScreenSize();
        Ui.S = Math.max(1f, Math.min(4f, sz.height / 540f));
        frame = new JFrame(TITLE);
        frame.setUndecorated(true);
        frame.setAlwaysOnTop(true);
        frame.setType(java.awt.Window.Type.UTILITY);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        JComponent box = new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Ui.aa(g);
                g.setColor(new Color(0x1C2733));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(new Color(0x3A4A5A));
                g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
            }
        };
        box.setLayout(new BorderLayout());
        box.setBorder(javax.swing.BorderFactory.createEmptyBorder(Ui.dp(16), Ui.dp(20), Ui.dp(16), Ui.dp(20)));
        head = new Ui.Label("Apps", 20, Ui.TEXT, true);
        head.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, Ui.dp(10), 0));
        box.add(head, BorderLayout.NORTH);
        list = new Ui.TvList<>(40, 2, (Graphics2D g, String s, int i, int w, int h, boolean sel, boolean foc) ->
                Ui.draw(g, s, 17, false, Ui.TEXT, Ui.dp(14), (h - Ui.lineHeight(17)) / 2 + Ui.dp(2), w - Ui.dp(24)));
        list.onOk = i -> {
            if (i >= 0 && i < acts.size()) acts.get(i).run();
        };
        box.add(list, BorderLayout.CENTER);
        frame.setContentPane(box);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(Launcher::key);
        frame.addWindowListener(new WindowAdapter() {
            // Klick/Fokus woanders hin: Menü schließen (kurz nach dem Öffnen nicht, das ist nur das Aktivieren)
            @Override public void windowDeactivated(WindowEvent e) {
                if (System.currentTimeMillis() - shownAt > 1500) hide();
            }
        });
    }

    private static boolean key(KeyEvent e) {
        if (frame == null || !frame.isVisible() || e.getID() == KeyEvent.KEY_TYPED) return false;
        int k = e.getKeyCode();
        if (k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_BACK_SPACE || k == KeyEvent.VK_F12 || k == KeyEvent.VK_F10) {
            if (e.getID() == KeyEvent.KEY_PRESSED) hide();
            return true;
        }
        if (!list.isFocusOwner()) list.requestFocusInWindow();
        list.tvKey(e);
        return true;
    }

    private static void toggle() {
        if (frame.isVisible() && System.currentTimeMillis() - shownAt > 400) hide();
        else show();
    }

    private static void show() {
        mainItems();
        shownAt = System.currentTimeMillis();
        frame.setVisible(true);
        frame.toFront();
        frame.requestFocus();
        list.requestFocusInWindow();
        // XFCE lässt neue Fenster nicht immer nach vorn (Schutz gegen Fokus-Klau): ausdrücklich aktivieren
        new Timer(150, x -> {
            ((Timer) x.getSource()).stop();
            run(false, "xdotool", "search", "--name", "^" + TITLE + "$", "windowactivate");
            list.requestFocusInWindow();
        }).start();
    }

    private static void hide() {
        if (frame.isVisible()) frame.setVisible(false);
    }

    private static void setItems(String title, List<String> names) {
        head.setText(title);
        list.setItems(names, 0);
        int rows = Math.min(names.size(), 10);
        Dimension sz = Toolkit.getDefaultToolkit().getScreenSize();
        int w = Ui.dp(460), h = Ui.dp(32) + head.getPreferredSize().height + rows * (list.rowH + list.gap);
        frame.setBounds((sz.width - w) / 2, (sz.height - h) / 2, w, h);
        frame.validate();
        frame.repaint();
    }

    // ------------------------------------------------------------------ Einträge

    private static void mainItems() {
        List<String> names = new ArrayList<>();
        acts.clear();
        names.add("Mediathek Rekorder");
        acts.add(() -> {
            hide();
            if (!Control.send(Control.PORT, "front")) run(true, "mediathek-rekorder");
        });
        for (String[] a : entries()) {
            // „*Name = …“: Mausmodus (TVB_MAUS=1, z. B. tv-browser: Pfeiltasten bewegen den Mauszeiger)
            boolean maus = a[0].startsWith("*");
            names.add(maus ? a[0].substring(1).trim() : a[0]);
            acts.add(() -> {
                hide();
                Control.send(Control.PORT, "hide"); // Rekorder-Vollbild aus dem Weg
                if (maus) run(true, "env", "TVB_MAUS=1", "sh", "-c", a[1]);
                else run(true, "sh", "-c", a[1]);
            });
        }
        names.add("Neu starten …");
        acts.add(() -> confirm("Box neu starten?", "Ja, neu starten", "reboot"));
        names.add("Ausschalten …");
        acts.add(() -> confirm("Box ausschalten?", "Ja, ausschalten", "poweroff"));
        setItems("Apps", names);
    }

    private static void confirm(String title, String yes, String what) {
        List<String> names = List.of("Abbrechen", yes);
        acts.clear();
        acts.add(Launcher::mainItems);
        acts.add(() -> {
            hide();
            Control.send(Control.PORT, "quit");
            run(false, "systemctl", what);
        });
        setItems(title, names);
    }

    private static List<String[]> entries() {
        File f = new File(Prefs.dir(), "apps.txt");
        String text;
        try {
            if (!f.isFile()) Files.write(f.toPath(), DEFAULTS.getBytes(StandardCharsets.UTF_8));
            text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            text = DEFAULTS;
        }
        List<String[]> l = new ArrayList<>();
        for (String line : text.split("\n")) {
            line = line.trim();
            int eq = line.indexOf('=');
            if (line.isEmpty() || line.startsWith("#") || eq < 1) continue;
            String name = line.substring(0, eq).trim(), cmd = line.substring(eq + 1).trim();
            if (!cmd.isEmpty() && installed(cmd.split("\\s+")[0])) l.add(new String[]{name, cmd});
        }
        return l;
    }

    private static boolean installed(String prog) {
        if (prog.contains("/")) return new File(prog).canExecute();
        for (String d : System.getenv().getOrDefault("PATH", "/usr/bin:/bin").split(":"))
            if (new File(d, prog).canExecute()) return true;
        return false;
    }

    /** Programm starten; detached = eigene Sitzung, läuft weiter, auch wenn das Menü beendet wird. */
    private static void run(boolean detached, String... cmd) {
        try {
            List<String> a = new ArrayList<>();
            if (detached) { a.add("setsid"); a.add("-f"); }
            a.addAll(List.of(cmd));
            new ProcessBuilder(a).directory(new File(Prefs.home())).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (Exception e) {
            System.err.println("Start fehlgeschlagen: " + String.join(" ", cmd) + ": " + e.getMessage());
        }
    }
}
