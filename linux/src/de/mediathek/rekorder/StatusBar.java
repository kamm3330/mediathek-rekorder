package de.mediathek.rekorder;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Statusleiste unten: Temperaturen, CPU-Last, Takt, Speicher und die Prozesse mit der höchsten CPU-Last (wie „top“).
 * Liest nur /proc und /sys, alle 3 Sekunden in einem eigenen Thread niedriger Priorität.
 */
final class StatusBar extends JComponent {
    private static final int EVERY_MS = 3000;
    private static final int CORES = Runtime.getRuntime().availableProcessors();

    /** Fertige Anzeige: Teile {Text, Farbe}. */
    private volatile List<Object[]> left = new ArrayList<>();
    private volatile String right = "";
    private long lastTotal, lastIdle;
    private Map<Integer, long[]> lastProc = new HashMap<>(); // pid -> {cpu-Ticks}

    StatusBar() {
        setOpaque(true);
        setBackground(new Color(0x0A0F14));
        Thread t = new Thread(this::loop, "statusbar");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static boolean enabled() { return Prefs.bool("statusBar", true); }

    @Override public Dimension getPreferredSize() { return new Dimension(100, Ui.dp(24)); }

    private void loop() {
        while (true) {
            try {
                if (isShowing()) update();
            } catch (Throwable ignored) { }
            try { Thread.sleep(EVERY_MS); } catch (InterruptedException e) { return; }
        }
    }

    private static String read(String path) {
        try {
            return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static Color tempColor(double c) { return c >= 80 ? Ui.BAD : c >= 70 ? Ui.ACCENT : Ui.OK; }

    private void update() {
        List<Object[]> l = new ArrayList<>();
        // Temperaturen
        File[] zones = new File("/sys/class/thermal").listFiles((d, n) -> n.startsWith("thermal_zone"));
        if (zones != null) {
            java.util.Arrays.sort(zones);
            int shown = 0;
            for (File z : zones) {
                String type = read(z + "/type"), t = read(z + "/temp");
                if (t.isEmpty() || shown >= 3) continue;
                double c;
                try { c = Integer.parseInt(t) / 1000.0; } catch (NumberFormatException e) { continue; }
                if (c <= 0) continue;
                String name = type.startsWith("cpu") || type.contains("x86_pkg") || type.contains("soc") ? "CPU"
                        : type.startsWith("ddr") ? "DDR" : type.startsWith("gpu") ? "GPU" : type.replaceAll("[-_]thermal$", "");
                l.add(new Object[]{name + " ", Ui.MUTED});
                l.add(new Object[]{String.format(Locale.GERMAN, "%.1f °C", c), tempColor(c)});
                l.add(new Object[]{"   ", Ui.MUTED});
                shown++;
            }
        }
        // CPU-Last gesamt
        String stat = read("/proc/stat");
        long total = 0, idle = 0;
        if (stat.startsWith("cpu ")) {
            String[] f = stat.substring(0, stat.indexOf('\n') < 0 ? stat.length() : stat.indexOf('\n')).trim().split("\\s+");
            for (int i = 1; i < f.length && i <= 8; i++) total += Long.parseLong(f[i]);
            idle = Long.parseLong(f[4]) + (f.length > 5 ? Long.parseLong(f[5]) : 0);
        }
        long dTotal = total - lastTotal, dIdle = idle - lastIdle;
        if (lastTotal > 0 && dTotal > 0) {
            int pct = (int) Math.round(100.0 * (dTotal - dIdle) / dTotal);
            l.add(new Object[]{"Last ", Ui.MUTED});
            l.add(new Object[]{pct + " %", pct >= 90 ? Ui.BAD : pct >= 70 ? Ui.ACCENT : Ui.TEXT});
            l.add(new Object[]{"   ", Ui.MUTED});
        }
        // Takt je Kern (verschiedene Werte zusammengefasst, z. B. 1,7/1,4 GHz)
        List<String> freqs = new ArrayList<>();
        for (int i = 0; i < CORES; i++) {
            String f = read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (f.isEmpty()) continue;
            String g = String.format(Locale.GERMAN, "%.1f", Long.parseLong(f) / 1e6);
            if (!freqs.contains(g)) freqs.add(g);
        }
        if (!freqs.isEmpty()) l.add(new Object[]{String.join("/", freqs) + " GHz   ", Ui.TEXT});
        // Speicher
        long memTotal = 0, memAvail = 0;
        for (String line : read("/proc/meminfo").split("\n")) {
            if (line.startsWith("MemTotal:")) memTotal = kb(line);
            else if (line.startsWith("MemAvailable:")) memAvail = kb(line);
        }
        if (memTotal > 0) {
            long used = memTotal - memAvail;
            int pct = (int) (100 * used / memTotal);
            l.add(new Object[]{"RAM ", Ui.MUTED});
            l.add(new Object[]{String.format(Locale.GERMAN, "%.1f/%.1f GB", used / 1048576.0, memTotal / 1048576.0),
                    pct >= 90 ? Ui.BAD : pct >= 75 ? Ui.ACCENT : Ui.TEXT});
            l.add(new Object[]{"   ", Ui.MUTED});
        }
        String load = read("/proc/loadavg");
        if (!load.isEmpty()) {
            String[] f = load.split("\\s+");
            l.add(new Object[]{"Load ", Ui.MUTED});
            l.add(new Object[]{f[0].replace('.', ',') + " " + f[1].replace('.', ',') + " " + f[2].replace('.', ','), Ui.TEXT});
        }
        // Prozesse mit der höchsten CPU-Last (Prozent eines Kerns, wie top)
        Map<Integer, long[]> now = new HashMap<>();
        List<Object[]> top = new ArrayList<>(); // {name, pct}
        File[] procs = new File("/proc").listFiles((d, n) -> !n.isEmpty() && Character.isDigit(n.charAt(0)));
        if (procs != null && dTotal > 0 && lastTotal > 0) {
            for (File p : procs) {
                String s = read(p + "/stat");
                int a = s.indexOf('('), b = s.lastIndexOf(')');
                if (a < 0 || b < a) continue;
                String[] f = s.substring(b + 2).split(" ");
                if (f.length < 13) continue;
                long ticks = Long.parseLong(f[11]) + Long.parseLong(f[12]);
                int pid = Integer.parseInt(p.getName());
                now.put(pid, new long[]{ticks});
                long[] before = lastProc.get(pid);
                if (before == null) continue;
                double pct = 100.0 * CORES * (ticks - before[0]) / dTotal;
                if (pct >= 1) top.add(new Object[]{name(pid, s.substring(a + 1, b)), pct});
            }
        } else if (procs != null) {
            for (File p : procs) {
                String s = read(p + "/stat");
                int b = s.lastIndexOf(')');
                if (b < 0) continue;
                String[] f = s.substring(b + 2).split(" ");
                if (f.length < 13) continue;
                now.put(Integer.parseInt(p.getName()), new long[]{Long.parseLong(f[11]) + Long.parseLong(f[12])});
            }
        }
        lastProc = now;
        names.keySet().retainAll(now.keySet());
        lastTotal = total;
        lastIdle = idle;
        top.sort((x, y) -> Double.compare((Double) y[1], (Double) x[1]));
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < Math.min(4, top.size()); i++) {
            if (r.length() > 0) r.append("  ·  ");
            r.append(top.get(i)[0]).append(' ').append(Math.round((Double) top.get(i)[1])).append(" %");
        }
        left = l;
        right = r.length() == 0 ? "" : "Top: " + r;
        Ui.later(this::repaint);
    }

    private final Map<Integer, String> names = new HashMap<>();

    /** Lesbarer Name; Java-Programme nach ihrer .jar (das eigene Programm heißt „Rekorder“). */
    private String name(int pid, String comm) {
        if (!comm.equals("java")) return comm;
        return names.computeIfAbsent(pid, p -> {
            String c = read("/proc/" + p + "/cmdline").replace('\0', ' ');
            if (c.contains("mediathek-rekorder")) return "Rekorder";
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("([\\w.-]+)\\.jar").matcher(c);
            return m.find() ? m.group(1) : "java";
        });
    }

    private static long kb(String line) {
        String[] f = line.trim().split("\\s+");
        try { return Long.parseLong(f[1]); } catch (Exception e) { return 0; }
    }

    @Override protected void paintComponent(Graphics g) {
        Ui.aa(g);
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(new Color(0x24303C));
        g.fillRect(0, 0, getWidth(), Math.max(1, Ui.dp(1)));
        g.setFont(Ui.font(12, false));
        FontMetrics fm = g.getFontMetrics();
        int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent() + Ui.dp(1);
        int x = Ui.dp(36);
        for (Object[] p : left) {
            g.setColor((Color) p[1]);
            g.drawString((String) p[0], x, y);
            x += fm.stringWidth((String) p[0]);
        }
        String r = right;
        int room = getWidth() - Ui.dp(36) - x - Ui.dp(24);
        if (!r.isEmpty() && room > Ui.dp(60)) {
            String s = Ui.ellipsize(r, fm, room);
            g.setColor(Ui.MUTED);
            g.drawString(s, getWidth() - Ui.dp(36) - fm.stringWidth(s), y);
        }
    }
}
