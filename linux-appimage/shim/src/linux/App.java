package linux;

import android.app.*;
import android.app.Dialog;
import android.content.*;
import android.content.res.*;
import android.graphics.drawable.*;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/** Rahmen: ein Fenster, darin der Stapel aus Seiten (Activity) und Dialogen; Tasten, Zeichnen, Dienste. */
public final class App {
    public static int W = 1920, H = 1080;
    public static float density = 2;
    static Frame frame;
    private static Panel view;
    private static BufferedImage back;
    private static Graphics2D backG;
    private static boolean windowed;
    private static final List<Activity> STACK = new ArrayList<>();
    private static final Map<Class<?>, Service> SERVICES = new HashMap<>();
    private static final Handler H1 = new Handler();
    static final List<MpvPlayer> players = new ArrayList<>();
    private static android.content.Context app;

    public static void later(Runnable r, long ms) { new Handler().postDelayed(r, ms); }

    // ---------------------------------------------------------------- Start

    static void main(String[] args) throws Exception {
        for (String s : args) {
            if (s.equals("--fenster")) windowed = true;
            if (s.equals("--hilfe") || s.equals("--help") || s.equals("-h")) {
                System.out.println("Mediathek Rekorder " + System.getProperty("app.version") + "\n  --fenster   im Fenster statt Vollbild (F11 schaltet um)\nEinstellungen: " + dir("") + "\nPlayer-Optionen: " + new File(dir(""), "linux.properties"));
                return;
            }
        }
        if (!windowed) windowed = Boolean.parseBoolean(setting("fenster", "false"));
        if (!single()) return;
        java.security.Security.addProvider(new KeyStoreProvider());
        Runtime.getRuntime().addShutdownHook(new Thread(PrefsFile::flush));
        EventQueue.invokeAndWait(() -> { open(windowed); context(); start(new Intent(context(), home())); });
        java.util.Timer t = new java.util.Timer("wach", true);
        t.schedule(new TimerTask() { @Override public void run() { if (awake) { spawnQuiet("xdg-screensaver", "reset"); spawnQuiet("xset", "s", "reset"); } } }, 30000, 50000);
    }
    private static Class<?> home() { try { return Class.forName("de.mediathek.rekorder.HomeActivity"); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } }

    /** Läuft die App schon, wird sie nur nach vorn geholt. */
    private static boolean single() throws IOException {
        Path s = runtime().resolve("steuerung");
        try (java.nio.channels.SocketChannel c = java.nio.channels.SocketChannel.open(StandardProtocolFamily.UNIX)) {
            c.connect(UnixDomainSocketAddress.of(s));
            c.write(java.nio.ByteBuffer.wrap("vorn\n".getBytes()));
            System.out.println("Mediathek Rekorder läuft schon.");
            return false;
        } catch (IOException e) { Files.deleteIfExists(s); }
        java.nio.channels.ServerSocketChannel v = java.nio.channels.ServerSocketChannel.open(StandardProtocolFamily.UNIX);
        v.bind(UnixDomainSocketAddress.of(s));
        Thread t = new Thread(() -> {
            while (true) try (java.nio.channels.SocketChannel c = v.accept()) {
                H1.post(() -> { if (STACK.isEmpty()) { open(windowed); start(new Intent(context(), home())); } else { frame.setState(Frame.NORMAL); frame.toFront(); view.requestFocus(); } });
            } catch (IOException e) { return; }
        }, "steuerung");
        t.setDaemon(true);
        t.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { try { Files.deleteIfExists(s); } catch (IOException ignored) { } }));
        return true;
    }

    // ---------------------------------------------------------------- Ordner und Einstellungen

    public static File dir(String n) {
        String c = System.getenv("XDG_CONFIG_HOME");
        File d = new File(c == null || c.isEmpty() ? System.getProperty("user.home") + "/.config" : c, "mediathek-rekorder-tv" + (n.isEmpty() ? "" : "/" + n));
        if (!d.isDirectory()) {
            d.mkdirs();
            try { Files.setPosixFilePermissions(d.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")); } catch (IOException | UnsupportedOperationException ignored) { }
        }
        return d;
    }
    public static File cache() {
        String c = System.getenv("XDG_CACHE_HOME");
        File d = new File(c == null || c.isEmpty() ? System.getProperty("user.home") + "/.cache" : c, "mediathek-rekorder-tv");
        d.mkdirs();
        return d;
    }
    static File log(String n) { File f = new File(cache(), n); if (f.length() > 2_000_000) f.delete(); return f; }
    static Path runtime() {
        String r = System.getenv("XDG_RUNTIME_DIR");
        Path p = r != null && Files.isWritable(Paths.get(r)) ? Paths.get(r, "mediathek-rekorder-tv") : dir("run").toPath();
        try { Files.createDirectories(p); } catch (IOException ignored) { }
        return p;
    }
    private static Properties conf;
    /** Wert aus linux.properties (Player-Feineinstellungen). */
    static synchronized String setting(String k, String def) {
        if (conf == null) {
            conf = new Properties();
            File f = new File(dir(""), "linux.properties");
            try {
                if (!f.exists()) Files.write(f.toPath(), ("# Nur bei Bedarf ändern (Zeile ohne # aktivieren):\n# hwdec=auto-safe        Hardware-Dekodierung: auto-safe, v4l2m2m-copy, drm, vaapi, no\n# vo=gpu,xv,x11          Bildausgabe von mpv\n"
                        + "# gpu-context=x11egl\n# mpv-optionen=--audio-device=alsa/hdmi:CARD=vc4hdmi0\n# fenster=true           im Fenster statt Vollbild starten\n").getBytes(StandardCharsets.UTF_8));
                try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) { conf.load(r); }
            } catch (IOException ignored) { }
        }
        return conf.getProperty(k, def).trim();
    }
    public static android.content.Context context() { if (app == null) app = new android.content.Context(new Configuration()); return app; }

    // ---------------------------------------------------------------- Farbschema

    private static boolean kodi() {
        try { java.lang.reflect.Field f = Class.forName("de.mediathek.rekorder.Ui").getDeclaredField("kodi"); f.setAccessible(true); return f.getBoolean(null); } catch (ReflectiveOperationException e) { return true; }
    }
    /** Eigene Farben der App (Klasse Ui) benutzen, damit Dialoge zum gewählten Farbschema passen. */
    private static int uiColor(String n, int def) {
        try { java.lang.reflect.Field f = Class.forName("de.mediathek.rekorder.Ui").getDeclaredField(n); f.setAccessible(true); return f.getInt(null); } catch (ReflectiveOperationException e) { return def; }
    }
    public static void theme(int id) { }
    public static int accent() { return uiColor("ACCENT", kodi() ? 0xFF12B2E7 : 0xFFFFB300); }
    public static int onAccent() { return uiColor("ON_ACCENT", 0xFFFFFFFF); }
    public static int panel() { return uiColor("BG", 0xFF1A3249); }
    public static ColorStateList buttonText() { return new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{onAccent(), 0xFFF2F5F8}); }
    public static Drawable listSelector(android.content.Context c) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable g = new GradientDrawable();
        g.setColor(accent());
        g.setCornerRadius((kodi() ? 2 : 8) * density);
        s.addState(new int[]{android.R.attr.state_focused}, g);
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    // ---------------------------------------------------------------- Fenster

    private static long opened;
    private static void open(boolean win) {
        windowed = win;
        GraphicsConfiguration gc = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
        try { gc = MouseInfo.getPointerInfo().getDevice().getDefaultConfiguration(); } catch (RuntimeException ignored) { }
        Rectangle s = gc.getBounds();
        Frame f = new Frame("Mediathek Rekorder", gc);
        f.setLayout(null);
        f.setBackground(Color.BLACK);
        f.setUndecorated(!win);
        try { f.setIconImage(javax.imageio.ImageIO.read(App.class.getResourceAsStream("/icon.png"))); } catch (IOException | IllegalArgumentException ignored) { }
        Panel v = new Panel(null) {
            @Override public void update(Graphics g) { paint(g); }
            @Override public void paint(Graphics g) { if (back != null) g.drawImage(back, 0, 0, null); }
        };
        v.setBackground(Color.BLACK);
        v.setFocusTraversalKeysEnabled(false);
        f.setFocusTraversalKeysEnabled(false);
        v.addKeyListener(KEYS);
        v.addMouseListener(MOUSE);
        v.addMouseMotionListener(MOUSE);
        v.addMouseWheelListener(MOUSE);
        f.add(v);
        f.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { closeAll(); }
            @Override public void windowActivated(WindowEvent e) { v.requestFocus(); }
            @Override public void windowDeactivated(WindowEvent e) { releaseKeys(); }
        });
        Frame old = frame;
        frame = f;
        view = v;
        opened = System.currentTimeMillis();
        if (win) {
            int w = Math.min(1280, s.width * 9 / 10), h = w * 9 / 16;
            f.setBounds(s.x + (s.width - w) / 2, s.y + (s.height - h) / 2, w, h);
            f.setVisible(true);
        } else {
            f.setBounds(s);
            f.setVisible(true);
            GraphicsDevice d = gc.getDevice();
            if (d.isFullScreenSupported()) d.setFullScreenWindow(f);
        }
        fit();
        f.addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { if (frame == f) { H1.removeCallbacks(FIT); H1.postDelayed(FIT, System.currentTimeMillis() - opened < 1500 ? 50 : 250); } } });
        if (old != null) { old.dispose(); }
        v.requestFocus();
        cursor(false);
    }
    private static final Runnable FIT = App::fit;

    /** Fenstergröße übernehmen; die Oberfläche ist wie am Fernseher 960×540 dp groß. */
    private static void fit() {
        Insets i = frame.getInsets();
        int w = Math.max(320, frame.getWidth() - i.left - i.right), h = Math.max(180, frame.getHeight() - i.top - i.bottom);
        view.setBounds(i.left, i.top, w, h);
        if (back != null && w == W && h == H) return;
        boolean had = back != null;
        W = w; H = h;
        density = Math.min(w / 960f, h / 540f);
        back = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        if (backG != null) backG.dispose();
        backG = back.createGraphics();
        android.graphics.Canvas.hints(backG);
        app = null;
        dirty(0, 0, W, H);
        if (had) for (Activity a : new ArrayList<>(STACK)) recreate(a);
    }

    private static void toggle() {
        for (MpvPlayer p : players) if (p.hasPicture()) { toast("Vollbild/Fenster bitte ohne laufendes Video umschalten", 2500); return; }
        frame.setVisible(false);
        try { frame.getGraphicsConfiguration().getDevice().setFullScreenWindow(null); } catch (RuntimeException ignored) { }
        open(!windowed);
        dirty(0, 0, W, H);
    }

    private static final Cursor NONE = Toolkit.getDefaultToolkit().createCustomCursor(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), new Point(0, 0), "aus");
    private static final Runnable HIDE = () -> cursor(false);
    private static void cursor(boolean on) { if (frame != null) frame.setCursor(on ? Cursor.getDefaultCursor() : NONE); H1.removeCallbacks(HIDE); if (on) H1.postDelayed(HIDE, 3000); }

    static int originX() { return view.getX(); }
    static int originY() { return view.getY(); }

    /** X11-Nummer eines AWT-Fensters (für mpv --wid). */
    static long xid(Component c) throws Exception {
        Object acc = Class.forName("sun.awt.AWTAccessor").getMethod("getComponentAccessor").invoke(null);
        java.lang.reflect.Method m = Class.forName("sun.awt.AWTAccessor$ComponentAccessor").getMethod("getPeer", Component.class);
        Object peer = m.invoke(acc, c);
        return (Long) Class.forName("sun.awt.X11.XBaseWindow").getMethod("getWindow").invoke(peer);
    }

    // ---------------------------------------------------------------- Anordnen und Zeichnen

    private static Rectangle dirty;
    private static boolean layout, queued, inLayout;
    private static final Set<View> again = new LinkedHashSet<>();
    private static int rounds;
    private static long lastFrame;

    public static boolean laying() { return inLayout; }
    public static void again(View v) { again.add(v); }
    public static void layoutSoon() { layout = true; if (!inLayout) queue(); }
    public static void dirty(int x, int y, int w, int h) {
        Rectangle r = new Rectangle(x, y, w, h).intersection(new Rectangle(0, 0, W, H));
        if (r.isEmpty()) return;
        dirty = dirty == null ? r : dirty.union(r);
        if (!inLayout) queue();
    }
    private static void queue() {
        if (queued) return;
        queued = true;
        long wait = 14 - (System.nanoTime() / 1_000_000 - lastFrame);
        if (wait <= 0) EventQueue.invokeLater(App::tick); else H1.postDelayed(App::tick, wait);
    }
    private static void tick() {
        queued = false;
        lastFrame = System.nanoTime() / 1_000_000;
        layoutNow();
        if (dirty != null && view != null) render();
        if (!again.isEmpty() && ++rounds < 4) { List<View> l = new ArrayList<>(again); again.clear(); for (View v : l) v.requestLayout(); }
        else { again.clear(); rounds = 0; }
    }
    public static void layoutNow() {
        if (!layout || inLayout) return;
        layout = false;
        inLayout = true;
        try { for (Window w : windows()) w.place(W, H); } finally { inLayout = false; }
        for (MpvPlayer p : new ArrayList<>(players)) p.place();
        if (dirty != null) queue();
    }

    /** Sichtbare Fenster von unten nach oben: oberste Seite und ihre Dialoge. */
    private static List<Window> windows() {
        List<Window> l = new ArrayList<>();
        if (STACK.isEmpty()) return l;
        Activity a = STACK.get(STACK.size() - 1);
        l.add(a.getWindow());
        for (Dialog d : a.dialogs) l.add(d.getWindow());
        return l;
    }
    private static Window top() { List<Window> l = windows(); return l.isEmpty() ? null : l.get(l.size() - 1); }

    private static void render() {
        Rectangle r = dirty;
        dirty = null;
        Graphics2D g = backG;
        g.setClip(r);
        g.setComposite(AlphaComposite.Src);
        g.setPaint(Color.BLACK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setComposite(AlphaComposite.SrcOver);
        java.awt.geom.AffineTransform t0 = g.getTransform();
        android.graphics.Canvas c = new android.graphics.Canvas(g);
        for (Window w : windows()) {
            if (w.dialog && !(w.width == -1 && w.height == -1)) { g.setPaint(new Color(0, 0, 0, 150)); g.fillRect(r.x, r.y, r.width, r.height); }
            g.translate(w.x, w.y);
            if (w.dialog) g.clipRect(0, 0, w.decor.getWidth(), w.decor.getHeight());
            w.decor.draw(c);
            g.setTransform(t0);
            g.setClip(r);
        }
        if (toast != null) drawToast(g);
        for (MpvPlayer p : players) { Rectangle a = p.area(); if (a != null && a.intersects(r)) p.overlay(back); }
        Graphics s = view.getGraphics();
        if (s != null) {
            s.drawImage(back, r.x, r.y, r.x + r.width, r.y + r.height, r.x, r.y, r.x + r.width, r.y + r.height, null);
            s.dispose();
            Toolkit.getDefaultToolkit().sync();
        }
    }

    // ---------------------------------------------------------------- Hinweise

    private static TextBlock toast;
    private static final Runnable UNTOAST = () -> { toast = null; dirty(0, H * 2 / 3, W, H / 3); };
    public static void toast(String s, int ms) {
        if (!EventQueue.isDispatchThread()) { H1.post(() -> toast(s, ms)); return; }
        toast = new TextBlock(s, Fonts.get(16 * density, 0), W * 0.6f, 6, null, false, 1, 0);
        dirty(0, H * 2 / 3, W, H / 3);
        H1.removeCallbacks(UNTOAST);
        H1.postDelayed(UNTOAST, ms);
    }
    private static void drawToast(Graphics2D g) {
        float w = toast.maxWidth(), h = toast.height(), p = 14 * density, x = (W - w) / 2, y = H - 60 * density - h;
        g.setPaint(new Color(0xF0263238, true));
        g.fill(new java.awt.geom.RoundRectangle2D.Float(x - p * 1.5f, y - p * 0.7f, w + 3 * p, h + 1.4f * p, 2 * p, 2 * p));
        toast.draw(new android.graphics.Canvas(g), x, y, w, 1, 0xFFFFFFFF, null);
    }

    // ---------------------------------------------------------------- Seiten

    private static void run(Runnable r) { try { r.run(); } catch (Throwable t) { crash(t); } }

    public static void crash(Throwable t) {
        t.printStackTrace();
        try (PrintWriter w = new PrintWriter(new FileWriter(log("fehler.log"), true))) { w.println(new Date()); t.printStackTrace(w); } catch (IOException ignored) { }
        String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        toast("Interner Fehler: " + m, 4000);
    }

    public static void start(Intent i) {
        if (!EventQueue.isDispatchThread()) { H1.post(() -> start(i)); return; }
        Class<?> k = i.target();
        if (k == null) { external(i); return; }
        if (k.getSimpleName().equals("WebActivity")) { browse(i.getStringExtra("url")); return; }
        if (k == home()) for (Activity a : STACK) if (a.getClass() == k && !a.finishing) { // singleTask
            for (Activity b : new ArrayList<>(STACK)) if (STACK.indexOf(b) > STACK.indexOf(a)) finish(b);
            run(() -> a.call(6, i));
            return;
        }
        try {
            java.lang.reflect.Constructor<?> c = k.getDeclaredConstructor();
            c.setAccessible(true);
            Activity n = (Activity) c.newInstance(), old = STACK.isEmpty() ? null : STACK.get(STACK.size() - 1);
            releaseKeys();
            if (old != null) pause(old);
            n.init(i);
            STACK.add(n);
            create(n, null);
            if (old != null && n != null && STACK.contains(n)) stop(old);
        } catch (ReflectiveOperationException e) { crash(e); }
    }
    private static void create(Activity n, android.os.Bundle b) {
        n.getWindow().shown = true;
        run(() -> n.call(0, b));
        if (n.finishing) return;
        attach(n.getWindow());
        begin(n);
    }
    private static void attach(Window w) {
        w.shown = true;
        w.decor.requestLayout();
        w.decor.invalidate();
        if (w.decor.focused() == null) w.decor.requestFocus(View.FOCUS_DOWN);
        dirty(0, 0, W, H);
    }
    private static void begin(Activity a) {
        a.getWindow().shown = true;
        theme(a.themeId());
        if (!a.started) { a.started = true; run(() -> a.call(1, null)); }
        if (a.finishing) return;
        if (!a.resumed) { a.resumed = true; run(() -> a.call(2, null)); }
        layoutSoon();
        dirty(0, 0, W, H);
        keepAwake();
    }
    private static void pause(Activity a) { View f = a.getCurrentFocus(); if (f != null) f.unpress(); if (a.resumed) { a.resumed = false; run(() -> a.call(3, null)); } }
    private static void stop(Activity a) { a.getWindow().shown = false; if (a.started) { a.started = false; run(() -> a.call(4, null)); } }

    public static void finish(Activity a) {
        if (!EventQueue.isDispatchThread()) { H1.post(() -> finish(a)); return; }
        if (a.finishing) return;
        a.finishing = true;
        H1.post(() -> {
            if (!STACK.contains(a)) return;
            boolean wasTop = STACK.get(STACK.size() - 1) == a;
            if (wasTop) releaseKeys();
            pause(a);
            for (Dialog d : new ArrayList<>(a.dialogs)) d.dismiss();
            STACK.remove(a);
            if (wasTop && !STACK.isEmpty() && !STACK.get(STACK.size() - 1).finishing) begin(STACK.get(STACK.size() - 1));
            stop(a);
            a.destroyed = true;
            run(() -> a.call(5, null));
            dirty(0, 0, W, H);
            if (STACK.isEmpty()) idle();
        });
    }

    public static void recreate(Activity a) {
        H1.post(() -> {
            int at = STACK.indexOf(a);
            if (at < 0 || a.finishing) return;
            boolean top = at == STACK.size() - 1;
            android.os.Bundle b = new android.os.Bundle();
            run(() -> a.call(7, b));
            pause(a);
            for (Dialog d : new ArrayList<>(a.dialogs)) d.dismiss();
            stop(a);
            a.destroyed = true;
            run(() -> a.call(5, null));
            try {
                java.lang.reflect.Constructor<?> c = a.getClass().getDeclaredConstructor();
                c.setAccessible(true);
                Activity n = (Activity) c.newInstance();
                n.init(a.getIntent());
                STACK.set(at, n);
                create(n, b);
                if (!top) { pause(n); stop(n); }
            } catch (ReflectiveOperationException e) { crash(e); }
        });
    }

    private static void closeAll() { for (int i = STACK.size() - 1; i >= 0; i--) finish(STACK.get(i)); }

    /** Keine Seite mehr offen: Fenster weg; beenden, sobald keine Aufnahme mehr läuft. */
    private static void idle() {
        frame.setVisible(false);
        try { frame.getGraphicsConfiguration().getDevice().setFullScreenWindow(null); } catch (RuntimeException ignored) { }
        if (recording()) spawnQuiet("notify-send", "Mediathek Rekorder", "Die Aufnahme läuft im Hintergrund weiter.");
        later(App::quit, 3500);
    }
    private static boolean recording() { for (Class<?> c : SERVICES.keySet()) if (c.getSimpleName().equals("RecordService")) return true; return false; }
    private static void quit() {
        if (!STACK.isEmpty()) return;
        if (recording()) { later(App::quit, 5000); return; }
        PrefsFile.flush();
        System.exit(0);
    }

    // ---------------------------------------------------------------- Dialoge

    public static void show(Dialog d) {
        Activity a = null;
        for (Activity x : STACK) if (x == d.getContext()) a = x;
        if (a == null && !STACK.isEmpty()) a = STACK.get(STACK.size() - 1);
        if (a == null) return;
        Window old = top();
        if (old != null && old.decor.focused() != null) old.decor.focused().unpress();
        a.dialogs.add(d);
        attach(d.getWindow());
        layoutSoon();
    }
    public static void hide(Dialog d) {
        View f = d.getWindow().decor.focused();
        if (f != null) f.unpress();
        d.getWindow().shown = false;
        for (Activity a : STACK) a.dialogs.remove(d);
        layoutSoon();
        dirty(0, 0, W, H);
    }

    // ---------------------------------------------------------------- Dienste

    private static int startId;
    public static void service(Intent i) {
        if (!EventQueue.isDispatchThread()) { H1.post(() -> service(i)); return; }
        run(() -> {
            try {
                Service s = SERVICES.get(i.target());
                if (s == null) {
                    java.lang.reflect.Constructor<?> c = i.target().getDeclaredConstructor();
                    c.setAccessible(true);
                    s = (Service) c.newInstance();
                    SERVICES.put(i.target(), s);
                    s.onCreate();
                }
                s.lastId = ++startId;
                s.onStartCommand(i, 0, s.lastId);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
    }
    public static boolean stopService(Class<?> c) { Service s = SERVICES.remove(c); if (s != null) run(s::onDestroy); return s != null; }
    public static void stopLater(Service s, int id) { H1.post(() -> { if ((id < 0 || id == s.lastId) && SERVICES.get(s.getClass()) == s) stopService(s.getClass()); }); }

    // ---------------------------------------------------------------- System

    private static volatile boolean awake;
    public static void keepAwake() { boolean b = false; for (Window w : windows()) if ((w.flags & 128) != 0) b = true; awake = b; }

    static void spawn(List<String> c) {
        try {
            ProcessBuilder b = new ProcessBuilder(c);
            Map<String, String> e = b.environment();
            for (String k : new String[]{"LD_LIBRARY_PATH", "APPDIR", "APPIMAGE", "ARGV0", "OWD"}) e.remove(k);
            b.directory(new File(System.getProperty("user.home"))).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException x) { throw new ActivityNotFoundException(x.getMessage()); }
    }
    private static void spawnQuiet(String... c) { try { spawn(Arrays.asList(c)); } catch (RuntimeException ignored) { } }
    static String output(String... c) {
        try {
            Process p = new ProcessBuilder(c).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return p.waitFor() == 0 ? s : "";
        } catch (IOException | InterruptedException e) { return ""; }
    }
    public static void browse(String url) {
        if (url == null || !url.matches("(?i)https?://.*")) return;
        try { spawn(Arrays.asList("xdg-open", url)); toast("Wird im Browser geöffnet …", 2500); }
        catch (RuntimeException e) { toast("Kein Browser gefunden", 3000); }
    }
    public static void screenOff() {
        if (new File("/dev/cec0").exists()) spawnQuiet("cec-ctl", "-d0", "--to", "0", "--standby");
        spawnQuiet("xset", "dpms", "force", "off");
        if (System.getenv("WAYLAND_DISPLAY") != null) spawnQuiet("wlopm", "--off", "*");
    }
    /** Andere Programme: VLC, Browser, installierte Anwendungen. */
    private static void external(Intent i) {
        String p = i.getPackage(), a = i.getAction();
        if ("org.videolan.vlc".equals(p)) {
            String t = i.getStringExtra("title");
            List<String> c = new ArrayList<>(Arrays.asList("vlc", "--fullscreen", "--play-and-exit"));
            if (t != null) c.add("--meta-title=" + t);
            c.add(String.valueOf(i.getData()));
            spawn(c);
            return;
        }
        if (i.getComponent() != null || p != null) {
            Desktop d = Desktop.find(i.getComponent() != null ? i.getComponent().getPackageName() : p);
            if (d == null) throw new ActivityNotFoundException("nicht installiert");
            d.launch(i.getData() == null ? null : i.getData().toString());
            return;
        }
        if (Intent.ACTION_VIEW.equals(a) && i.getData() != null) { browse(i.getData().toString()); return; }
        throw new ActivityNotFoundException(String.valueOf(a));
    }

    // ---------------------------------------------------------------- Tasten

    private static final Map<Integer, Integer> DOWN = new HashMap<>();
    private static final Map<Integer, Runnable> UPS = new HashMap<>();
    private static final Map<Integer, Window> DOWN_WIN = new HashMap<>();

    private static void releaseKeys() { DOWN.clear(); DOWN_WIN.clear(); for (Runnable r : UPS.values()) H1.removeCallbacks(r); UPS.clear(); }

    private static boolean typing() {
        Window w = top();
        View f = w == null ? null : w.decor.focused();
        return f instanceof android.widget.EditText || Osk.isOpen();
    }

    /** Tastatur, Fernbedienung (HID/CEC) → Tasten wie am Google TV. */
    private static int map(java.awt.event.KeyEvent e) {
        int k = e.getKeyCode();
        switch (k) {
            case java.awt.event.KeyEvent.VK_UP: case java.awt.event.KeyEvent.VK_KP_UP: return KeyEvent.KEYCODE_DPAD_UP;
            case java.awt.event.KeyEvent.VK_DOWN: case java.awt.event.KeyEvent.VK_KP_DOWN: return KeyEvent.KEYCODE_DPAD_DOWN;
            case java.awt.event.KeyEvent.VK_LEFT: case java.awt.event.KeyEvent.VK_KP_LEFT: return KeyEvent.KEYCODE_DPAD_LEFT;
            case java.awt.event.KeyEvent.VK_RIGHT: case java.awt.event.KeyEvent.VK_KP_RIGHT: return KeyEvent.KEYCODE_DPAD_RIGHT;
            case java.awt.event.KeyEvent.VK_ENTER: return KeyEvent.KEYCODE_DPAD_CENTER;
            case java.awt.event.KeyEvent.VK_ESCAPE: return KeyEvent.KEYCODE_BACK;
            case java.awt.event.KeyEvent.VK_BACK_SPACE: return typing() ? KeyEvent.KEYCODE_DEL : KeyEvent.KEYCODE_BACK;
            case java.awt.event.KeyEvent.VK_DELETE: return KeyEvent.KEYCODE_FORWARD_DEL;
            case java.awt.event.KeyEvent.VK_HOME: return KeyEvent.KEYCODE_MOVE_HOME;
            case java.awt.event.KeyEvent.VK_END: return KeyEvent.KEYCODE_MOVE_END;
            case java.awt.event.KeyEvent.VK_PAGE_UP: return KeyEvent.KEYCODE_CHANNEL_UP;
            case java.awt.event.KeyEvent.VK_PAGE_DOWN: return KeyEvent.KEYCODE_CHANNEL_DOWN;
            case java.awt.event.KeyEvent.VK_CONTEXT_MENU: case java.awt.event.KeyEvent.VK_F2: return KeyEvent.KEYCODE_MENU;
            case java.awt.event.KeyEvent.VK_F3: return KeyEvent.KEYCODE_SEARCH;
            case java.awt.event.KeyEvent.VK_F5: return KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
            case java.awt.event.KeyEvent.VK_F6: return KeyEvent.KEYCODE_INFO;
            case java.awt.event.KeyEvent.VK_F7: return KeyEvent.KEYCODE_MEDIA_REWIND;
            case java.awt.event.KeyEvent.VK_F8: return KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
            case java.awt.event.KeyEvent.VK_F9: case java.awt.event.KeyEvent.VK_STOP: return KeyEvent.KEYCODE_MEDIA_STOP;
            case java.awt.event.KeyEvent.VK_TAB: return KeyEvent.KEYCODE_TAB;
            default:
        }
        // Sondertasten kennt Java nicht; X11 liefert ihre Nummer (Kernel-Code + 8)
        switch (raw(e)) {
            case 166: case 182: return KeyEvent.KEYCODE_BACK;                 // Zurück, Exit
            case 172: case 208: case 215: return KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
            case 209: return KeyEvent.KEYCODE_MEDIA_PAUSE;
            case 171: return KeyEvent.KEYCODE_MEDIA_NEXT;
            case 173: return KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            case 174: return KeyEvent.KEYCODE_MEDIA_STOP;
            case 176: return KeyEvent.KEYCODE_MEDIA_REWIND;
            case 216: return KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
            case 147: return KeyEvent.KEYCODE_MENU;
            case 225: return KeyEvent.KEYCODE_SEARCH;
            default:
        }
        if (k >= java.awt.event.KeyEvent.VK_0 && k <= java.awt.event.KeyEvent.VK_9) return KeyEvent.KEYCODE_0 + k - java.awt.event.KeyEvent.VK_0;
        if (k >= java.awt.event.KeyEvent.VK_NUMPAD0 && k <= java.awt.event.KeyEvent.VK_NUMPAD9) return KeyEvent.KEYCODE_0 + k - java.awt.event.KeyEvent.VK_NUMPAD0;
        if (k == java.awt.event.KeyEvent.VK_SPACE) return KeyEvent.KEYCODE_SPACE;
        if (k >= java.awt.event.KeyEvent.VK_A && k <= java.awt.event.KeyEvent.VK_Z) return KeyEvent.KEYCODE_A + k - java.awt.event.KeyEvent.VK_A;
        return 0;
    }
    private static java.lang.reflect.Field raw;
    private static int raw(java.awt.event.KeyEvent e) {
        if (e.getKeyCode() != 0) return 0;
        try {
            if (raw == null) { raw = java.awt.event.KeyEvent.class.getDeclaredField("rawCode"); raw.setAccessible(true); }
            return (int) raw.getLong(e);
        } catch (ReflectiveOperationException | RuntimeException x) { return 0; }
    }

    private static final KeyListener KEYS = new KeyAdapter() {
        @Override public void keyTyped(java.awt.event.KeyEvent e) {
            char c = e.getKeyChar();
            if (!typing() || c < 32 || c == 127 || c == java.awt.event.KeyEvent.CHAR_UNDEFINED || e.isControlDown() && !e.isAltGraphDown() && !e.isAltDown()) return;
            KeyEvent k = new KeyEvent(KeyEvent.ACTION_DOWN, 0);
            k.typed = c;
            dispatch(k);
        }
        @Override public void keyPressed(java.awt.event.KeyEvent e) {
            if (e.getKeyCode() == java.awt.event.KeyEvent.VK_F11) { toggle(); return; }
            if (e.isControlDown() && e.getKeyCode() == java.awt.event.KeyEvent.VK_Q) { closeAll(); return; }
            if (e.isControlDown() && e.getKeyCode() == java.awt.event.KeyEvent.VK_V && typing()) { paste(); return; }
            if (e.isAltDown() || e.isControlDown() || e.isMetaDown()) return;
            int k = map(e);
            if (k == 0) return;
            // Zeichen für ein Eingabefeld kommen über keyTyped
            if (typing() && (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9 || k >= KeyEvent.KEYCODE_A && k <= KeyEvent.KEYCODE_Z || k == KeyEvent.KEYCODE_SPACE)) return;
            Runnable up = UPS.remove(k);
            if (up != null) H1.removeCallbacks(up); // nur Tastenwiederholung
            int n = DOWN.merge(k, 0, (a, b) -> a + 1);
            if (n == 0) DOWN_WIN.put(k, top());
            long t = android.os.SystemClock.uptimeMillis();
            dispatch(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, k, n, e.isShiftDown() ? 1 : 0));
        }
        @Override public void keyReleased(java.awt.event.KeyEvent e) {
            int k = map(e);
            if (k == 0 || !DOWN.containsKey(k)) { if (k != KeyEvent.KEYCODE_DEL && k != KeyEvent.KEYCODE_BACK) return; k = DOWN.containsKey(KeyEvent.KEYCODE_DEL) ? KeyEvent.KEYCODE_DEL : KeyEvent.KEYCODE_BACK; if (!DOWN.containsKey(k)) return; }
            final int c = k;
            Runnable r = () -> {
                UPS.remove(c);
                if (DOWN.remove(c) == null) return;
                long t = android.os.SystemClock.uptimeMillis();
                KeyEvent u = new KeyEvent(t, t, KeyEvent.ACTION_UP, c, 0, 0);
                u.tracking = DOWN_WIN.remove(c) == top();
                dispatch(u);
            };
            Runnable old = UPS.put(c, r);
            if (old != null) H1.removeCallbacks(old);
            H1.postDelayed(r, 12); // X11 meldet beim Halten ständig „losgelassen“
        }
    };
    private static void paste() {
        try {
            String s = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(java.awt.datatransfer.DataFlavor.stringFlavor);
            for (char c : s.toCharArray()) if (c >= 32) { KeyEvent k = new KeyEvent(KeyEvent.ACTION_DOWN, 0); k.typed = c; dispatch(k); }
        } catch (Exception ignored) { }
    }

    private static void dispatch(KeyEvent e) {
        run(() -> {
            layoutNow();
            cursor(false);
            Window w = top();
            if (w == null || w.decor.dispatchKeyEvent(e) || e.getAction() != KeyEvent.ACTION_DOWN || w != top()) return;
            int d;
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP: d = View.FOCUS_UP; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: d = View.FOCUS_DOWN; break;
                case KeyEvent.KEYCODE_DPAD_LEFT: d = View.FOCUS_LEFT; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: d = View.FOCUS_RIGHT; break;
                case KeyEvent.KEYCODE_TAB: d = e.isShiftPressed() ? View.FOCUS_BACKWARD : View.FOCUS_FORWARD; break;
                default: return;
            }
            View f = w.decor.focused();
            if (f == null) { w.decor.requestFocus(d); return; }
            View n = f.focusSearch(d);
            if (n == null || n == f) return;
            android.graphics.Rect r = new android.graphics.Rect();
            f.getFocusedRect(r);
            w.decor.offsetDescendantRectToMyCoords(f, r);
            n.requestFocus(d, r);
        });
    }

    // ---------------------------------------------------------------- Maus

    static final class Mouse extends MouseAdapter {
        private Point last;
        private void show(MouseEvent e) { Point p = e.getLocationOnScreen(); if (last != null && !p.equals(last)) cursor(true); last = p; }
        @Override public void mouseMoved(MouseEvent e) { show(e); }
        @Override public void mouseDragged(MouseEvent e) { show(e); }
        @Override public void mousePressed(MouseEvent e) {
            view.requestFocus();
            Point p = SwingPoint(e);
            run(() -> {
                Window w = top();
                if (w == null) return;
                int x = p.x - w.x, y = p.y - w.y;
                if (w.dialog && (x < 0 || y < 0 || x >= w.decor.getWidth() || y >= w.decor.getHeight())) { back(); return; }
                if (!w.decor.mouse(x, y, e.getButton() == MouseEvent.BUTTON3) && e.getButton() == MouseEvent.BUTTON1 && playing()) key(KeyEvent.KEYCODE_DPAD_UP);
                else if (e.getButton() == MouseEvent.BUTTON3 && playing()) key(KeyEvent.KEYCODE_MENU);
            });
        }
        @Override public void mouseWheelMoved(MouseWheelEvent e) {
            Point p = SwingPoint(e);
            run(() -> { Window w = top(); if (w != null) w.decor.wheel(p.x - w.x, p.y - w.y, e.getWheelRotation()); });
        }
        private static Point SwingPoint(MouseEvent e) { Component c = e.getComponent(); return c == view ? e.getPoint() : new Point(e.getX() + c.getX() - view.getX(), e.getY() + c.getY() - view.getY()); }
        private static boolean playing() { return !STACK.isEmpty() && STACK.get(STACK.size() - 1).getClass().getSimpleName().equals("PlayerActivity"); }
        private static void back() { key(KeyEvent.KEYCODE_BACK); }
        private static void key(int k) { KeyEvent u = new KeyEvent(KeyEvent.ACTION_UP, k); u.tracking = true; dispatch(new KeyEvent(KeyEvent.ACTION_DOWN, k)); dispatch(u); }
    }
    static final Mouse MOUSE = new Mouse();
}
