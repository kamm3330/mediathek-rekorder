package de.mediathek.rekorder;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;

/** Hauptfenster: Seitenstapel (wie Activities), Dialoge darüber, Meldungen unten, Tastensteuerung. */
final class App {
    /** Eine Seite; show() entspricht onResume, close() onDestroy. */
    abstract static class Page extends Lin {
        boolean alive = true;
        Component lastFocus;

        Page() {
            super(true);
            setOpaque(true);
            setBackground(Ui.BG);
            pad(36, 20, 36, 16);
        }

        /** Was beim ersten Anzeigen den Fokus bekommt. */
        abstract Component firstFocus();

        void shown() { }

        void hidden() { }

        void closed() { }

        /** Zurück-Taste; true = selbst behandelt. */
        boolean back() { return false; }

        /** Taste, die kein Bedienelement verbraucht hat (nur gedrückt). */
        boolean key(KeyEvent e) { return false; }

        Ui.Label title(String t) { return add(new Ui.Label(t, 26, Ui.TEXT, true), -1, -2, 0, 0, 0, 0, 10); }
    }

    static JFrame frame;
    private static JLayeredPane layers;
    private static JPanel content;
    private static final List<Page> pages = new ArrayList<>();
    private static final List<Dialogs.Overlay> overlays = new ArrayList<>();
    private static Toast toast;
    private static StatusBar status;
    private static boolean fullscreen;
    /** Fenster ist für den Player / ein anderes Programm minimiert. */
    private static boolean hidden;

    private App() {}

    static void start(boolean full) {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); } catch (Exception ignored) { }
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        Dimension sz = Toolkit.getDefaultToolkit().getScreenSize();
        // Maßstab nach Bildschirmhöhe: 1080 -> 2 (wie Android TV), kleinere Bildschirme entsprechend
        Ui.S = Math.max(1f, Math.min(4f, sz.height / 540f));
        frame = new JFrame("Mediathek Rekorder");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { quit(); }
            @Override public void windowActivated(WindowEvent e) { restoreFocus(); }
        });
        try { frame.setIconImage(Ui.image("icon-512.png")); } catch (Exception ignored) { }
        frame.getContentPane().setBackground(Ui.BG);
        layers = new JLayeredPane();
        content = new JPanel(new BorderLayout());
        content.setBackground(Ui.BG);
        layers.add(content, JLayeredPane.DEFAULT_LAYER);
        status = new StatusBar();
        status.setVisible(StatusBar.enabled());
        content.add(status, BorderLayout.SOUTH);
        toast = new Toast();
        toast.setVisible(false);
        layers.add(toast, JLayeredPane.DRAG_LAYER);
        layers.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { relayout(); }
        });
        frame.setContentPane(layers);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(App::dispatch);
        // Fokussiertes Element in blätternden Bereichen sichtbar halten
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("focusOwner", ev -> {
            if (ev.getNewValue() instanceof JComponent) {
                JComponent c = (JComponent) ev.getNewValue();
                c.scrollRectToVisible(new Rectangle(0, -Ui.dp(8), c.getWidth(), c.getHeight() + Ui.dp(16)));
            }
        });
        fullscreen = full;
        if (full) {
            frame.setUndecorated(true);
            frame.setBounds(0, 0, sz.width, sz.height);
            frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
        } else {
            frame.setSize(Math.min(screen.width, Math.round(960 * Ui.S * 0.8f)), Math.min(screen.height, Math.round(540 * Ui.S * 0.8f)));
            frame.setLocationRelativeTo(null);
            Ui.S *= 0.8f;
        }
        frame.setVisible(true);
        if (full) frame.getGraphicsConfiguration().getDevice().setFullScreenWindow(frame);
    }

    private static void relayout() {
        int w = layers.getWidth(), h = layers.getHeight();
        content.setBounds(0, 0, w, h);
        for (Dialogs.Overlay o : overlays) o.setBounds(0, 0, w, h);
        toast.place(w, h);
        layers.revalidate();
    }

    static void quit() {
        Dialogs.confirm("Mediathek Rekorder beenden?", Recorder.busy() ? "Laufende Aufnahmen werden angehalten und beim nächsten Start fortgesetzt." : "",
                "Beenden", () -> {
                    Recorder.shutdown();
                    Player.stop();
                    System.exit(0);
                });
    }

    // ------------------------------------------------------------------ Seiten

    static Page current() { return pages.isEmpty() ? null : pages.get(pages.size() - 1); }

    static void push(Page p) {
        Page cur = current();
        if (cur != null) {
            cur.lastFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            cur.hidden();
        }
        pages.add(p);
        showPage(p, true);
    }

    /** Seite schließen und zur vorigen zurück. */
    static void pop(Page p) {
        if (pages.size() <= 1 || !pages.contains(p)) return;
        boolean top = current() == p;
        pages.remove(p);
        p.alive = false;
        p.hidden();
        p.closed();
        if (top) showPage(current(), false);
    }

    /** Alle Dialoge und Seiten schließen, zurück zur Startseite. */
    static void home() {
        while (!overlays.isEmpty()) {
            int n = overlays.size();
            overlays.get(n - 1).cancel();
            if (overlays.size() == n) break;
        }
        while (pages.size() > 1) pop(current());
    }

    private static void showPage(Page p, boolean first) {
        Page old = (Page) ((BorderLayout) content.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        if (old != null) content.remove(old);
        content.add(p, BorderLayout.CENTER);
        content.revalidate();
        content.repaint();
        p.shown();
        Component f = !first && p.lastFocus != null && p.lastFocus.isShowing() ? p.lastFocus : p.firstFocus();
        SwingUtilities.invokeLater(() -> {
            if (overlays.isEmpty()) {
                Component g = f != null && f.isShowing() ? f : null;
                if (g != null) g.requestFocusInWindow(); else Ui.moveFocus(p, null, 0);
            }
        });
    }

    /** Nach Rückkehr aus dem Player: Fenster nach vorn und Fokus wiederherstellen. */
    static void restoreFocus() {
        Component f = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        Container root = root();
        if (root == null) return;
        if (f == null || !SwingUtilities.isDescendingFrom(f, root)) {
            Page p = current();
            Component c = overlays.isEmpty() && p != null && p.lastFocus != null && p.lastFocus.isShowing() ? p.lastFocus : null;
            if (c != null) c.requestFocusInWindow(); else Ui.moveFocus(root, null, 0);
        }
    }

    static void toFront() {
        restore();
        frame.toFront();
        frame.requestFocus();
        Ui.after(300, App::restoreFocus);
    }

    /**
     * Für Player und andere Programme Platz machen: Vollbild abgeben und minimieren. Sonst holt sich das
     * Vollbildfenster von Java bei Neuzeichnen/Fokuswechsel den Fokus zurück (Mauszeiger flackert, Tasten weg).
     */
    static void hideForExternal() {
        if (hidden) return;
        hidden = true;
        if (fullscreen) frame.getGraphicsConfiguration().getDevice().setFullScreenWindow(null);
        frame.setExtendedState(JFrame.ICONIFIED);
    }

    /** Nach {@link #hideForExternal()} wieder anzeigen. */
    static void restore() {
        if (!hidden) return;
        hidden = false;
        frame.setExtendedState(fullscreen ? JFrame.MAXIMIZED_BOTH : JFrame.NORMAL);
        frame.setVisible(true);
        if (fullscreen) frame.getGraphicsConfiguration().getDevice().setFullScreenWindow(frame);
        frame.toFront();
        frame.requestFocus();
        Ui.after(300, App::restoreFocus);
    }

    // ------------------------------------------------------------------ Dialoge

    static void showOverlay(Dialogs.Overlay o) {
        Page p = current();
        if (overlays.isEmpty() && p != null) p.lastFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        else if (!overlays.isEmpty()) overlays.get(overlays.size() - 1).lastFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        overlays.add(o);
        layers.add(o, Integer.valueOf(JLayeredPane.MODAL_LAYER + overlays.size()));
        o.setBounds(0, 0, layers.getWidth(), layers.getHeight());
        layers.revalidate();
        o.validate();
        layers.repaint();
        SwingUtilities.invokeLater(o::focusFirst);
    }

    static void closeOverlay(Dialogs.Overlay o) {
        if (!overlays.remove(o)) return;
        layers.remove(o);
        layers.repaint();
        Component back = overlays.isEmpty() ? (current() != null ? current().lastFocus : null) : overlays.get(overlays.size() - 1).lastFocus;
        SwingUtilities.invokeLater(() -> {
            if (back != null && back.isShowing()) back.requestFocusInWindow();
            else Ui.moveFocus(root(), null, 0);
        });
    }

    static Container root() { return !overlays.isEmpty() ? overlays.get(overlays.size() - 1) : current(); }

    static void toast(String text) { toast.show(text); }

    /** Statusleiste (Temperatur, Last, Top-Prozesse) ein/aus; wird gespeichert. */
    static void setStatusBar(boolean on) {
        Prefs.set("statusBar", on);
        status.setVisible(on);
        content.revalidate();
        content.repaint();
    }

    // ------------------------------------------------------------------ Tasten

    private static boolean isBack(KeyEvent e, Component f) {
        int k = e.getKeyCode();
        if (k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_STOP) return true;
        boolean typing = f instanceof Ui.Field || (!overlays.isEmpty() && overlays.get(overlays.size() - 1).textInput);
        return k == KeyEvent.VK_BACK_SPACE && !typing;
    }

    private static boolean dispatch(KeyEvent e) {
        if (e.getID() == KeyEvent.KEY_TYPED) return false;
        Component f = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        Container root = root();
        if (root == null) return false;
        boolean pressed = e.getID() == KeyEvent.KEY_PRESSED;
        int k = e.getKeyCode();
        if (pressed && k == KeyEvent.VK_F11) { toggleFullscreen(); return true; }
        if (pressed && k == KeyEvent.VK_F9) { setStatusBar(!StatusBar.enabled()); return true; }
        if (pressed && k == KeyEvent.VK_F4 && e.isAltDown()) { quit(); return true; }
        // Fire-TV-Fernbedienung (per udev umgelegt): Home = F10, Suche = F3, Guide = F6
        if (k == KeyEvent.VK_F10 || k == KeyEvent.VK_F3 || k == KeyEvent.VK_F6) {
            if (pressed) {
                home();
                SearchPage sp = pages.isEmpty() || !(pages.get(0) instanceof SearchPage) ? null : (SearchPage) pages.get(0);
                if (sp != null && k == KeyEvent.VK_F3) SwingUtilities.invokeLater(sp::openSearch);
                if (k == KeyEvent.VK_F6) SwingUtilities.invokeLater(() -> push(new MdkPage("epg", false)));
            }
            return true;
        }
        if (isBack(e, f)) {
            if (!pressed) return true;
            if (!overlays.isEmpty()) overlays.get(overlays.size() - 1).cancel();
            else {
                Page p = current();
                if (p != null && !p.back()) {
                    if (pages.size() > 1) pop(p);
                    else quit();
                }
            }
            return true;
        }
        if (f == null || !SwingUtilities.isDescendingFrom(f, root)) {
            if (pressed && (k == KeyEvent.VK_UP || k == KeyEvent.VK_DOWN || k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT
                    || Ui.isOk(e))) {
                Page p = current();
                Component c = overlays.isEmpty() && p != null && p.lastFocus != null && p.lastFocus.isShowing() ? p.lastFocus : null;
                if (c != null) c.requestFocusInWindow(); else Ui.moveFocus(root, null, 0);
                return true;
            }
            return false;
        }
        if (f instanceof Ui.Tv && ((Ui.Tv) f).tvKey(e)) return true;
        if (pressed) {
            if (overlays.isEmpty() && current() != null && current().key(e)) return true;
            if (!overlays.isEmpty() && overlays.get(overlays.size() - 1).key(e)) return true;
        }
        if (k == KeyEvent.VK_UP || k == KeyEvent.VK_DOWN || k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT) {
            if (f instanceof Ui.Field && (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT)
                    && !((Ui.Field) f).atEdge(k == KeyEvent.VK_RIGHT)) return false;
            if (pressed) Ui.moveFocus(root, f, k);
            return true;
        }
        if (f instanceof Ui.Field) return false; // Tippen
        if (k == KeyEvent.VK_TAB) {
            if (pressed) Ui.moveFocus(root, f, e.isShiftDown() ? KeyEvent.VK_UP : KeyEvent.VK_DOWN);
            return true;
        }
        return false;
    }

    private static void toggleFullscreen() {
        fullscreen = !fullscreen;
        java.awt.GraphicsDevice d = frame.getGraphicsConfiguration().getDevice();
        if (fullscreen) d.setFullScreenWindow(frame);
        else {
            d.setFullScreenWindow(null);
            frame.setExtendedState(JFrame.NORMAL);
        }
    }

    // ------------------------------------------------------------------ Meldung unten (wie Androids Toast)

    private static final class Toast extends JComponent {
        private String text = "";
        private javax.swing.Timer timer;

        void show(String t) {
            text = t;
            setVisible(true);
            place(getParent().getWidth(), getParent().getHeight());
            repaint();
            if (timer != null) timer.stop();
            timer = new javax.swing.Timer(Math.max(2500, t.length() * 60), e -> setVisible(false));
            timer.setRepeats(false);
            timer.start();
        }

        void place(int w, int h) {
            FontMetrics fm = getFontMetrics(Ui.font(17, false));
            int tw = Math.min(w - Ui.dp(80), fm.stringWidth(text) + Ui.dp(48));
            int th = fm.getHeight() + Ui.dp(24);
            setBounds((w - tw) / 2, h - th - Ui.dp(40), tw, th);
        }

        @Override protected void paintComponent(Graphics g) {
            Ui.aa(g);
            Ui.round(g, new Color(0xEE2A3846, true), 0, 0, getWidth(), getHeight(), 22);
            g.setFont(Ui.font(17, false));
            g.setColor(Ui.TEXT);
            FontMetrics fm = g.getFontMetrics();
            String s = Ui.ellipsize(text, fm, getWidth() - Ui.dp(48));
            g.drawString(s, (getWidth() - fm.stringWidth(s)) / 2, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
        }
    }
}
