package de.mediathek.rekorder;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bausteine für die Fernbedienungs-Oberfläche: groß, kontrastreich, Fokus deutlich sichtbar. */
final class Ui {
    static final Color BG = new Color(0x0E141B), PANEL = new Color(0x1B2530), TEXT = new Color(0xF2F5F8),
            MUTED = new Color(0xA9B8C6), ACCENT = new Color(0xFFB300), OK = new Color(0x5FD38D), BAD = new Color(0xFF7B72),
            BTN = new Color(0x2A3846), DARK = new Color(0x111111), HINT = new Color(0x8191A0), FIELD_FOCUS = new Color(0x24435A),
            SEL = new Color(0x2E4356);

    /** Pixel je dp; 1080 Bildpunkte hoch = 2 (wie Android TV „xhdpi“). */
    static float S = 2f;

    private Ui() {}

    static int dp(float v) { return Math.round(v * S); }

    private static final Map<String, Font> fonts = new HashMap<>();

    static Font font(float sp, boolean bold) {
        String k = sp + "/" + bold;
        return fonts.computeIfAbsent(k, x -> new Font("DejaVu Sans", bold ? Font.BOLD : Font.PLAIN, Math.round(sp * S)));
    }

    static void aa(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    static void round(Graphics g, Color c, int x, int y, int w, int h, float r) {
        g.setColor(c);
        g.fillRoundRect(x, y, w, h, dp(r * 2), dp(r * 2));
    }

    /** Text auf Breite kürzen (…). */
    static String ellipsize(String s, FontMetrics fm, int w) {
        if (s == null) return "";
        if (fm.stringWidth(s) <= w) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int m = (lo + hi + 1) / 2;
            if (fm.stringWidth(s.substring(0, m) + "…") <= w) lo = m; else hi = m - 1;
        }
        return s.substring(0, lo) + "…";
    }

    /** Text am Anfang kürzen (…Ende). */
    static String ellipsizeStart(String s, FontMetrics fm, int w) {
        if (fm.stringWidth(s) <= w) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int m = (lo + hi) / 2;
            if (fm.stringWidth("…" + s.substring(m)) <= w) hi = m; else lo = m + 1;
        }
        return "…" + s.substring(lo);
    }

    /** Zeilenumbruch nach Wörtern; maxLines <= 0 = beliebig. */
    static List<String> wrap(String text, FontMetrics fm, int w, int maxLines) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String para : text.split("\n", -1)) {
            if (para.isEmpty()) { out.add(""); continue; }
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String t = line.length() == 0 ? word : line + " " + word;
                if (fm.stringWidth(t) <= w || line.length() == 0) {
                    // Sehr lange Wörter hart umbrechen
                    while (fm.stringWidth(t) > w && t.length() > 1) {
                        int n = t.length();
                        while (n > 1 && fm.stringWidth(t.substring(0, n)) > w) n--;
                        out.add(t.substring(0, n));
                        t = t.substring(n);
                    }
                    line = new StringBuilder(t);
                } else {
                    out.add(line.toString());
                    line = new StringBuilder(word);
                }
            }
            out.add(line.toString());
        }
        if (maxLines > 0 && out.size() > maxLines) {
            List<String> cut = new ArrayList<>(out.subList(0, maxLines));
            String last = cut.get(maxLines - 1);
            cut.set(maxLines - 1, ellipsize(last + " …", fm, w).replaceAll(" …$|…$", "") + "…");
            return cut;
        }
        return out;
    }

    private static final Map<String, Image> images = new HashMap<>();

    static Image image(String name) {
        return images.computeIfAbsent(name, n -> {
            try (InputStream in = Ui.class.getResourceAsStream("/res/" + n)) {
                return in == null ? null : ImageIO.read(in);
            } catch (Exception e) {
                return null;
            }
        });
    }

    static void later(Runnable r) { SwingUtilities.invokeLater(r); }

    static void after(int ms, Runnable r) {
        Timer t = new Timer(ms, e -> r.run());
        t.setRepeats(false);
        t.start();
    }

    static boolean isOk(KeyEvent e) {
        int k = e.getKeyCode();
        return k == KeyEvent.VK_ENTER || k == KeyEvent.VK_ACCEPT;
    }

    // ================================================================== Bausteine

    /** Alles, was mit der Fernbedienung angesteuert werden kann. */
    interface Tv {
        /** Taste (gedrückt oder losgelassen); true = verbraucht. */
        boolean tvKey(KeyEvent e);
    }

    /** Text (auch mehrzeilig, umgebrochen). */
    static class Label extends JComponent {
        private String text = "";
        Color color;
        final Font font;
        int maxLines = 1;
        boolean right, startEllipsis;
        float lineSpacing = 1.15f;
        /** Breite für den Umbruch, solange noch keine bekannt ist (Dialoge). */
        int wrapW;

        Label(String t, float sp, Color c, boolean bold) {
            text = t == null ? "" : t;
            color = c;
            font = font(sp, bold);
        }

        Label lines(int n) { maxLines = n; return this; }

        void setText(String t) {
            text = t == null ? "" : t;
            revalidate();
            repaint();
        }

        String getText() { return text; }

        void setColor(Color c) { color = c; repaint(); }

        int lineH(FontMetrics fm) { return Math.round(fm.getHeight() * (maxLines == 1 ? 1 : lineSpacing)); }

        @Override public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(font);
            if (maxLines == 1) return new Dimension(fm.stringWidth(text), fm.getHeight());
            int w = wrapW > 0 ? wrapW : getWidth() > 0 ? getWidth() : (getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : dp(400));
            int n = Math.max(1, wrap(text, fm, w, maxLines).size());
            return new Dimension(w, n * lineH(fm));
        }

        @Override public Dimension getMinimumSize() { return new Dimension(0, getFontMetrics(font).getHeight()); }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            g.setFont(font);
            g.setColor(color);
            FontMetrics fm = g.getFontMetrics();
            if (maxLines == 1) {
                String s = startEllipsis ? ellipsizeStart(text, fm, getWidth()) : ellipsize(text, fm, getWidth());
                int x = right ? getWidth() - fm.stringWidth(s) : 0;
                g.drawString(s, x, (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
                return;
            }
            int y = fm.getAscent();
            int lh = lineH(fm);
            for (String l : wrap(text, fm, getWidth(), maxLines)) {
                if (y - fm.getAscent() > getHeight()) break;
                g.drawString(l, 0, y);
                y += lh;
            }
        }
    }

    /** Langer Text mit eigenem Bildlauf (nicht fokussierbar, PgUp/PgDn über die Seite). */
    static class TextBox extends JComponent {
        private String text = "";
        private final Font font;
        private Color color;
        private int scroll;
        private List<Object[]> colored; // {String, Color}

        TextBox(float sp, Color c) {
            font = font(sp, false);
            color = c;
            addMouseWheelListener(e -> scrollBy(e.getWheelRotation() * 3));
        }

        void setText(String t) { text = t == null ? "" : t; colored = null; scroll = 0; repaint(); }

        String getText() { return text; }

        /** Farbige Zeile anhängen (Testprotokoll). */
        void append(String line, Color c) {
            if (colored == null) {
                colored = new ArrayList<>();
                if (!text.isEmpty()) colored.add(new Object[]{text, color});
            }
            colored.add(new Object[]{line, c});
            text = text.isEmpty() ? line : text + "\n" + line;
            scrollToEnd = true;
            repaint();
        }

        private boolean scrollToEnd;

        void scrollBy(int lines) { scroll = Math.max(0, scroll + lines); repaint(); }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int lh = Math.round(fm.getHeight() * 1.2f);
            List<Object[]> lines = new ArrayList<>();
            if (colored == null) for (String l : wrap(text, fm, getWidth(), 0)) lines.add(new Object[]{l, color});
            else for (Object[] p : colored) for (String l : wrap((String) p[0], fm, getWidth(), 0)) lines.add(new Object[]{l, p[1]});
            int visible = Math.max(1, getHeight() / lh);
            int max = Math.max(0, lines.size() - visible);
            if (scrollToEnd) { scroll = max; scrollToEnd = false; }
            scroll = Math.min(scroll, max);
            int y = fm.getAscent();
            for (int i = scroll; i < lines.size() && i < scroll + visible; i++) {
                g.setColor((Color) lines.get(i)[1]);
                g.drawString((String) lines.get(i)[0], 0, y);
                y += lh;
            }
        }
    }

    /** Knopf: dunkel, mit Fokus gelb. */
    static class Button extends JComponent implements Tv {
        private String text;
        private Runnable action;
        final Font font;
        boolean multiLine, leftAlign;
        private boolean pressed;

        Button(String t, Runnable r) { this(t, 16, r); }

        Button(String t, float sp, Runnable r) {
            text = t;
            action = r;
            font = font(sp, false);
            setFocusable(true);
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { pressed = false; repaint(); }
            });
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (!isEnabled()) return;
                    requestFocusInWindow();
                    if (action != null) action.run();
                }
            });
        }

        void setText(String t) { text = t; revalidate(); repaint(); }

        String getText() { return text; }

        void setAction(Runnable r) { action = r; }

        @Override public void setEnabled(boolean b) { super.setEnabled(b); setFocusable(b); repaint(); }

        @Override public boolean tvKey(KeyEvent e) {
            if (!isOk(e)) return false;
            // Auslösen beim Loslassen, aber nur, wenn hier auch gedrückt wurde (sonst löst das Loslassen
            // von OK aus dem vorigen Dialog/der vorigen Seite hier aus)
            if (e.getID() == KeyEvent.KEY_PRESSED) pressed = true;
            else if (e.getID() == KeyEvent.KEY_RELEASED && pressed) {
                pressed = false;
                if (isEnabled() && action != null) action.run();
            }
            return true;
        }

        @Override public Dimension getPreferredSize() {
            FontMetrics fm = getFontMetrics(font);
            String[] ls = text.split("\n");
            int w = 0;
            for (String l : ls) w = Math.max(w, fm.stringWidth(l));
            int lines = multiLine ? ls.length : 1;
            return new Dimension(w + dp(26), Math.max(dp(44), lines * fm.getHeight() + dp(14)));
        }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            boolean f = isFocusOwner();
            round(g, f ? ACCENT : BTN, 0, 0, getWidth(), getHeight(), 8);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            g.setColor(!isEnabled() ? new Color(0x6B7885) : f ? DARK : TEXT);
            String[] ls = multiLine ? text.split("\n") : new String[]{text.replace('\n', ' ')};
            int total = ls.length * fm.getHeight();
            int y = (getHeight() - total) / 2 + fm.getAscent();
            for (String l : ls) {
                String s = ellipsize(l, fm, getWidth() - dp(24));
                int x = leftAlign ? dp(16) : (getWidth() - fm.stringWidth(s)) / 2;
                g.drawString(s, x, y);
                y += fm.getHeight();
            }
        }
    }

    /** Quadratischer Bild-Knopf (Sender-Logo); bei Fokus gelber Rahmen. */
    static class LogoButton extends Button {
        private final Image img;

        LogoButton(String image, String name, Runnable r) {
            super(name, r);
            img = image(image);
            setToolTipText(name);
        }

        @Override public Dimension getPreferredSize() { return new Dimension(dp(42), dp(42)); }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            if (isFocusOwner()) round(g, ACCENT, 0, 0, getWidth(), getHeight(), 10);
            int p = dp(3);
            if (img != null) g.drawImage(img, p, p, getWidth() - 2 * p, getHeight() - 2 * p, null);
        }
    }

    /** Eingabefeld; ▲▼ wechseln immer das Feld, OK öffnet die Bildschirmtastatur (außer onEnter ist gesetzt). */
    static class Field extends JPasswordField implements Tv {
        final String hint;
        Runnable onEnter;
        private boolean hidden;
        String title;

        Field(String hint, boolean password) {
            this.hint = hint;
            title = hint;
            setHidden(password);
            setFont(font(18, false));
            setForeground(TEXT);
            setCaretColor(ACCENT);
            setSelectionColor(SEL);
            setSelectedTextColor(TEXT);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(dp(8), dp(14), dp(8), dp(14)));
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        void setHidden(boolean h) {
            hidden = h;
            setEchoChar(h ? '•' : (char) 0);
            repaint();
        }

        boolean isHidden() { return hidden; }

        String value() { return new String(getPassword()); }

        void setValue(String s) {
            setText(s == null ? "" : s);
            setCaretPosition(getDocument().getLength());
        }

        @Override public boolean tvKey(KeyEvent e) {
            if (isOk(e)) {
                if (e.getID() != KeyEvent.KEY_PRESSED) return true;
                if (onEnter != null) onEnter.run();
                else Keyboard.edit(this);
                return true;
            }
            return false; // Tippen und Cursor macht das Feld selbst
        }

        /** Darf ◄/► den Fokus verlassen (Cursor am Rand)? */
        boolean atEdge(boolean right) {
            int p = getCaretPosition();
            return right ? p >= getDocument().getLength() : p == 0;
        }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            boolean f = isFocusOwner();
            round(g, f ? FIELD_FOCUS : PANEL, 0, 0, getWidth(), getHeight(), 8);
            if (f) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setColor(ACCENT);
                g2.setStroke(new BasicStroke(dp(2)));
                g2.drawRoundRect(dp(1), dp(1), getWidth() - dp(2), getHeight() - dp(2), dp(16), dp(16));
            }
            super.paintComponent(g);
            if (getDocument().getLength() == 0) {
                g.setFont(getFont());
                g.setColor(HINT);
                Insets in = getInsets();
                FontMetrics fm = g.getFontMetrics();
                g.drawString(ellipsize(hint, fm, getWidth() - in.left - in.right), in.left,
                        (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            }
        }

        @Override public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(Math.max(d.width, dp(120)), Math.max(d.height, dp(44)));
        }
    }

    /** Liste, deren Zeilen selbst gezeichnet werden. ▲▼ wählen, OK (kurz/lang), optional ►-Spalte zum Abspielen. */
    static class TvList<T> extends JComponent implements Tv {
        interface Painter<T> { void paint(Graphics2D g, T item, int index, int w, int h, boolean selected, boolean focused); }
        interface Pos { void at(int i); }

        final List<T> items = new ArrayList<>();
        private final Painter<T> painter;
        final int rowH, gap;
        int selected = -1, first;
        Pos onOk, onLong, onSelect, onPlay;
        Runnable nearEnd;
        /** Zweite Spalte (►): OK spielt dann ab. */
        boolean playColumn;
        boolean column;
        String empty = "";
        private Timer longTimer;
        private boolean okDown, longFired;

        TvList(int rowHdp, int gapDp, Painter<T> p) {
            painter = p;
            rowH = dp(rowHdp);
            gap = dp(gapDp);
            setFocusable(true);
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { column = false; okDown = false; stopLong(); repaint(); }
            });
            addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    int i = first + e.getY() / (rowH + gap);
                    if (i < items.size()) {
                        column = playColumn && e.getX() > getWidth() - dp(70);
                        select(i);
                        if (e.getButton() == MouseEvent.BUTTON3 && onLong != null) onLong.at(i);
                        else if (e.getClickCount() == 2 || column) ok(i);
                    }
                }
            });
            addMouseWheelListener((MouseWheelEvent e) -> {
                first = Math.max(0, Math.min(Math.max(0, items.size() - visibleRows()), first + e.getWheelRotation() * 2));
                if (nearEnd != null && first + visibleRows() >= items.size() - 8) nearEnd.run();
                repaint();
            });
        }

        int visibleRows() { return Math.max(1, (getHeight() + gap) / (rowH + gap)); }

        boolean playActive() { return column && isFocusOwner(); }

        T sel() { return selected >= 0 && selected < items.size() ? items.get(selected) : null; }

        void setItems(List<? extends T> l, int sel) {
            items.clear();
            items.addAll(l);
            first = 0;
            selected = -1;
            if (!items.isEmpty()) select(Math.max(0, Math.min(sel, items.size() - 1)));
            else if (onSelect != null) onSelect.at(-1);
            repaint();
        }

        /** Daten geändert, Auswahl möglichst behalten. */
        void changed() {
            if (selected >= items.size()) selected = items.size() - 1;
            if (selected < 0 && !items.isEmpty()) selected = 0;
            ensureVisible();
            if (onSelect != null) onSelect.at(selected);
            repaint();
        }

        void select(int i) {
            if (items.isEmpty()) { selected = -1; repaint(); return; }
            i = Math.max(0, Math.min(items.size() - 1, i));
            selected = i;
            ensureVisible();
            if (onSelect != null) onSelect.at(i);
            if (nearEnd != null && i >= items.size() - 8) nearEnd.run();
            repaint();
        }

        private void ensureVisible() {
            int v = visibleRows();
            if (selected < first) first = selected;
            if (selected >= first + v) first = selected - v + 1;
            first = Math.max(0, Math.min(first, Math.max(0, items.size() - v)));
            if (selected >= 0 && selected < first) first = selected;
        }

        private void ok(int i) {
            if (i < 0 || i >= items.size()) return;
            if (playColumn && column && onPlay != null) onPlay.at(i);
            else if (onOk != null) onOk.at(i);
        }

        private void stopLong() { if (longTimer != null) { longTimer.stop(); longTimer = null; } }

        @Override public boolean tvKey(KeyEvent e) {
            int k = e.getKeyCode();
            if (isOk(e)) {
                if (e.getID() == KeyEvent.KEY_PRESSED) {
                    if (okDown) return true; // Tastenwiederholung
                    okDown = true;
                    longFired = false;
                    if (onLong != null && selected >= 0) {
                        int at = selected;
                        longTimer = new Timer(650, x -> {
                            stopLong();
                            longFired = true;
                            if (okDown && at < items.size()) onLong.at(at);
                        });
                        longTimer.setRepeats(false);
                        longTimer.start();
                    }
                } else if (e.getID() == KeyEvent.KEY_RELEASED) {
                    if (!okDown) return true; // OK wurde woanders gedrückt
                    okDown = false;
                    stopLong();
                    if (!longFired) ok(selected);
                }
                return true;
            }
            if (e.getID() != KeyEvent.KEY_PRESSED) return false;
            if (items.isEmpty()) return k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT;
            switch (k) {
                case KeyEvent.VK_UP:
                    if (selected <= 0) return false;
                    select(selected - 1);
                    return true;
                case KeyEvent.VK_DOWN:
                    if (selected >= items.size() - 1) return true;
                    select(selected + 1);
                    return true;
                case KeyEvent.VK_PAGE_DOWN:
                    select(selected + Math.max(1, visibleRows() - 1));
                    return true;
                case KeyEvent.VK_PAGE_UP:
                    select(selected - Math.max(1, visibleRows() - 1));
                    return true;
                case KeyEvent.VK_HOME:
                    select(0);
                    return true;
                case KeyEvent.VK_END:
                    select(items.size() - 1);
                    return true;
                case KeyEvent.VK_RIGHT:
                case KeyEvent.VK_LEFT:
                    if (playColumn) { column = k == KeyEvent.VK_RIGHT; repaint(); }
                    return true; // nie aus der Liste seitlich heraus
                case KeyEvent.VK_P:
                case KeyEvent.VK_F5:
                    if (onPlay != null && selected >= 0) { onPlay.at(selected); return true; }
                    return false;
                case KeyEvent.VK_CONTEXT_MENU:
                case KeyEvent.VK_M:
                    if (onLong != null && selected >= 0) { onLong.at(selected); return true; }
                    return false;
                default:
                    return false;
            }
        }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            Graphics2D g2 = (Graphics2D) g;
            if (items.isEmpty()) {
                if (!empty.isEmpty()) {
                    g.setFont(font(18, false));
                    g.setColor(MUTED);
                    int y = g.getFontMetrics().getAscent();
                    for (String l : wrap(empty, g.getFontMetrics(), getWidth(), 6)) { g.drawString(l, 0, y); y += g.getFontMetrics().getHeight(); }
                }
                return;
            }
            ensureVisible();
            boolean f = isFocusOwner();
            int v = visibleRows();
            for (int i = first; i < items.size() && i < first + v + 1; i++) {
                int y = (i - first) * (rowH + gap);
                if (y > getHeight()) break;
                boolean s = i == selected;
                if (s) round(g, f ? SEL : new Color(0x202C38), 0, y, getWidth(), rowH, 8);
                if (s && f && !column) {
                    g2.setColor(ACCENT);
                    g2.fillRoundRect(0, y + dp(6), dp(5), rowH - dp(12), dp(4), dp(4));
                }
                Graphics2D c = (Graphics2D) g2.create(0, y, getWidth(), rowH);
                painter.paint(c, items.get(i), i, getWidth(), rowH, s, f);
                if (playColumn) paintPlay(c, getWidth(), rowH, s && f && column);
                c.dispose();
            }
            // Bildlaufanzeige
            if (items.size() > v) {
                int h = getHeight();
                int th = Math.max(dp(20), h * v / items.size());
                int ty = (h - th) * first / Math.max(1, items.size() - v);
                g.setColor(new Color(0x40FFFFFF, true));
                g.fillRoundRect(getWidth() - dp(3), ty, dp(3), th, dp(3), dp(3));
            }
        }

        /** ►-Knopf am Zeilenende. */
        static void paintPlay(Graphics2D g, int w, int h, boolean on) {
            int bw = dp(54), bh = dp(36);
            int x = w - bw - dp(10), y = (h - bh) / 2;
            round(g, on ? ACCENT : BTN, x, y, bw, bh, 8);
            g.setFont(font(16, true));
            g.setColor(on ? DARK : TEXT);
            FontMetrics fm = g.getFontMetrics();
            g.drawString("▶", x + (bw - fm.stringWidth("▶")) / 2, y + (bh - fm.getHeight()) / 2 + fm.getAscent());
        }

        /** Platz rechts, den der Painter frei lassen muss. */
        int reserved() { return playColumn ? dp(74) : 0; }
    }

    /** Text in einer Zeile zeichnen; liefert die Breite. */
    static int draw(Graphics2D g, String s, float sp, boolean bold, Color c, int x, int y, int maxW) {
        g.setFont(font(sp, bold));
        g.setColor(c);
        FontMetrics fm = g.getFontMetrics();
        String t = ellipsize(s, fm, maxW);
        g.drawString(t, x, y + fm.getAscent());
        return fm.stringWidth(t);
    }

    static int textH(float sp, boolean bold, JComponent c) { return c.getFontMetrics(font(sp, bold)).getHeight(); }

    /** Fläche mit runden Ecken (Infobereiche). */
    static class Box extends JPanel {
        private final Color fill;

        Box(Color fill) {
            this.fill = fill;
            setOpaque(false);
        }

        @Override protected void paintComponent(Graphics g) {
            aa(g);
            if (fill != null) round(g, fill, 0, 0, getWidth(), getHeight(), 8);
        }
    }

    /** Alle sichtbaren, fokussierbaren Bedienelemente unterhalb von root. */
    static void focusables(Container root, List<Component> out) {
        for (Component c : root.getComponents()) {
            if (!c.isShowing()) continue;
            if (c instanceof Tv && c.isFocusable() && c.isEnabled()) out.add(c);
            if (c instanceof Container) focusables((Container) c, out);
        }
    }

    /** Fokus in Richtung (KeyEvent.VK_UP …) verschieben, ähnlich Androids FocusFinder. */
    static boolean moveFocus(Container root, Component from, int dir) {
        List<Component> all = new ArrayList<>();
        focusables(root, all);
        if (from == null || !all.contains(from)) {
            if (all.isEmpty()) return false;
            all.get(0).requestFocusInWindow();
            return true;
        }
        Rectangle a = SwingUtilities.convertRectangle(from.getParent(), from.getBounds(), root);
        Component best = null;
        long bestScore = Long.MAX_VALUE;
        boolean horizontal = dir == KeyEvent.VK_LEFT || dir == KeyEvent.VK_RIGHT;
        for (Component c : all) {
            if (c == from) continue;
            Rectangle b = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), root);
            int major, minor;
            boolean beam;
            switch (dir) {
                case KeyEvent.VK_RIGHT:
                    if (b.x + b.width / 2 <= a.x + a.width / 2 || b.x < a.x + a.width - dp(4)) continue;
                    major = b.x - (a.x + a.width);
                    beam = b.y < a.y + a.height && b.y + b.height > a.y;
                    minor = Math.abs((b.y + b.height / 2) - (a.y + a.height / 2));
                    break;
                case KeyEvent.VK_LEFT:
                    if (b.x + b.width / 2 >= a.x + a.width / 2 || b.x + b.width > a.x + dp(4)) continue;
                    major = a.x - (b.x + b.width);
                    beam = b.y < a.y + a.height && b.y + b.height > a.y;
                    minor = Math.abs((b.y + b.height / 2) - (a.y + a.height / 2));
                    break;
                case KeyEvent.VK_DOWN:
                    if (b.y + b.height / 2 <= a.y + a.height / 2 || b.y < a.y + a.height - dp(4)) continue;
                    major = b.y - (a.y + a.height);
                    beam = b.x < a.x + a.width && b.x + b.width > a.x;
                    minor = Math.abs(Math.max(b.x, Math.min(a.x + a.width / 2, b.x + b.width)) - (a.x + a.width / 2));
                    break;
                default:
                    if (b.y + b.height / 2 >= a.y + a.height / 2 || b.y + b.height > a.y + dp(4)) continue;
                    major = a.y - (b.y + b.height);
                    beam = b.x < a.x + a.width && b.x + b.width > a.x;
                    minor = Math.abs(Math.max(b.x, Math.min(a.x + a.width / 2, b.x + b.width)) - (a.x + a.width / 2));
                    break;
            }
            if (horizontal && !beam) continue; // seitlich nie in eine andere Zeile springen
            major = Math.max(0, major);
            long score = beam ? (long) major * 1000 + minor : 1_000_000_000L + 13L * major * major + (long) minor * minor;
            if (score < bestScore) { bestScore = score; best = c; }
        }
        if (best == null) return false;
        best.requestFocusInWindow();
        return true;
    }

    /** Zeilenhöhe eines einzeiligen Textes. */
    static int lineHeight(float sp) { return Math.round(sp * S * 1.25f); }

    /** Senkrecht blätternde Spalte (Formulare); der Fokus wird automatisch sichtbar gehalten. */
    static javax.swing.JScrollPane scroll(Lin content) {
        class View extends Lin implements javax.swing.Scrollable {
            View() { super(true); setLayout(new java.awt.BorderLayout()); add(content); }
            @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return dp(20); }
            @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - dp(40); }
            @Override public boolean getScrollableTracksViewportWidth() { return true; }
            @Override public boolean getScrollableTracksViewportHeight() { return false; }
        }
        javax.swing.JScrollPane sp = new javax.swing.JScrollPane(new View(),
                javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setPreferredSize(new Dimension(dp(4), 0));
        sp.getVerticalScrollBar().setUnitIncrement(dp(20));
        return sp;
    }
}
