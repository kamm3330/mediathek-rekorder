package linux;

import android.graphics.*;
import android.graphics.drawable.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
/** Installierte Programme (.desktop-Dateien). */
public final class Desktop {
    public String id, name, exec, iconName;
    public boolean visible, browser, terminal;

    private static List<File> dataDirs() {
        List<File> l = new ArrayList<>();
        String h = System.getenv("XDG_DATA_HOME"), d = System.getenv("XDG_DATA_DIRS"), home = System.getProperty("user.home");
        l.add(new File(h == null || h.isEmpty() ? home + "/.local/share" : h));
        l.add(new File(home, ".local/share/flatpak/exports/share"));
        for (String s : (d == null || d.isEmpty() ? "/usr/local/share:/usr/share" : d).split(":")) if (!s.isEmpty() && !s.startsWith(System.getProperty("app.dir", "\0"))) l.add(new File(s));
        l.add(new File("/var/lib/flatpak/exports/share"));
        l.add(new File("/var/lib/snapd/desktop"));
        return l;
    }
    public static List<Desktop> all() {
        Map<String, Desktop> m = new LinkedHashMap<>();
        for (File d : dataDirs()) {
            File[] f = new File(d, "applications").listFiles((x, n) -> n.endsWith(".desktop"));
            if (f != null) for (File x : f) if (!m.containsKey(x.getName())) { Desktop e = read(x); if (e != null) m.put(x.getName(), e); }
        }
        return new ArrayList<>(m.values());
    }
    private static Desktop read(File f) {
        try {
            Map<String, String> v = new HashMap<>();
            boolean in = false;
            for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                if (l.startsWith("[")) { in = l.trim().equals("[Desktop Entry]"); continue; }
                int i = l.indexOf('=');
                if (in && i > 0) v.putIfAbsent(l.substring(0, i).trim(), l.substring(i + 1).trim());
            }
            if (!"Application".equals(v.get("Type")) || v.get("Exec") == null) return null;
            Desktop d = new Desktop();
            d.id = f.getName().replaceAll("\\.desktop$", "");
            d.name = v.getOrDefault("Name[de]", v.getOrDefault("Name", d.id));
            d.exec = v.get("Exec");
            d.iconName = v.getOrDefault("Icon", "");
            d.terminal = "true".equals(v.get("Terminal"));
            boolean hid = "true".equals(v.get("NoDisplay")) || "true".equals(v.get("Hidden"));
            String now = System.getenv("XDG_CURRENT_DESKTOP"), only = v.get("OnlyShowIn");
            if (only != null && (now == null || Arrays.stream(now.split(":")).noneMatch(x -> Arrays.asList(only.split(";")).contains(x)))) hid = true;
            d.visible = !hid && !d.terminal && !d.id.contains("mediathek-rekorder");
            d.browser = !"true".equals(v.get("Hidden")) && v.getOrDefault("MimeType", "").contains("x-scheme-handler/https");
            return d;
        } catch (Exception e) { return null; }
    }
    public static Desktop find(String id) { for (Desktop d : all()) if (d.id.equals(id)) return d; return null; }
    public static Desktop defaultBrowser() { String s = App.output("xdg-settings", "get", "default-web-browser").trim().replaceAll("\\.desktop$", ""); return s.isEmpty() ? null : find(s); }

    public void launch(String url) {
        List<String> c = new ArrayList<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"|(\\S+)").matcher(exec);
        boolean put = false;
        while (m.find()) {
            String s = m.group(1) != null ? m.group(1).replaceAll("\\\\(.)", "$1") : m.group(2);
            if (s.matches("%[uUfF]")) { if (url != null) { c.add(url); put = true; } continue; }
            if (s.matches("%[a-zA-Z]") || s.equals("@@u") || s.equals("@@")) continue;
            c.add(s.replace("%%", "%"));
        }
        if (url != null && !put) c.add(url);
        App.spawn(c);
    }

    public Drawable icon() {
        Drawable d = load();
        if (d != null) return d;
        Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(java.awt.Color.HSBtoRGB((name.hashCode() & 255) / 255f, 0.45f, 0.55f));
        c.drawRoundRect(8, 8, 120, 120, 20, 20, p);
        p.setColor(0xFFFFFFFF); p.setTextSize(64); p.setTextAlign(Paint.Align.CENTER);
        c.drawText(name.substring(0, Math.min(1, name.length())).toUpperCase(), 64, 86, p);
        return new BitmapDrawable(null, b);
    }
    private Drawable load() {
        List<File> t = new ArrayList<>();
        if (iconName.startsWith("/")) t.add(new File(iconName));
        else if (!iconName.isEmpty()) for (File d : dataDirs()) {
            for (String s : new String[]{"256x256", "192x192", "128x128", "512x512", "96x96", "64x64", "scalable", "48x48"})
                t.add(new File(d, "icons/hicolor/" + s + "/apps/" + iconName + (s.equals("scalable") ? ".svg" : ".png")));
            t.add(new File(d, "pixmaps/" + iconName + ".png"));
            t.add(new File(d, "pixmaps/" + iconName + ".svg"));
            t.add(new File(d, "pixmaps/" + iconName));
            t.add(new File(d, "icons/Papirus/64x64/apps/" + iconName + ".svg"));
            t.add(new File(d, "icons/Adwaita/scalable/apps/" + iconName + ".svg"));
            t.add(new File(d, "icons/breeze/apps/48/" + iconName + ".svg"));
        }
        for (File f : t) {
            if (!f.isFile()) continue;
            try {
                Bitmap b = f.getName().endsWith(".svg") ? svg(f) : BitmapFactory.decodeFile(f.getPath());
                if (b != null) return new BitmapDrawable(null, b);
            } catch (Exception | LinkageError ignored) { }
        }
        return null;
    }
    private static Bitmap svg(File f) throws Exception {
        com.github.weisj.jsvg.SVGDocument s = new com.github.weisj.jsvg.parser.SVGLoader().load(f.toURI().toURL());
        if (s == null) return null;
        Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        s.render((java.awt.Component) null, c.g, new com.github.weisj.jsvg.attributes.ViewBox(0, 0, 128, 128));
        return b;
    }
}
