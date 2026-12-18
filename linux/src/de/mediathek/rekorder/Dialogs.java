package de.mediathek.rekorder;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dialoge über der Seite: Meldung, Nachfrage, Auswahlmenü. Bedienung wie auf dem Fernseher. */
final class Dialogs {
    private Dialogs() {}

    interface Pick { void picked(int i); }

    /** Abgedunkelter Hintergrund mit einem Kasten in der Mitte. */
    static class Overlay extends JComponent {
        final Lin box;
        Component lastFocus;
        Component first;
        Runnable onCancel;
        /** Texteingabe: Rücktaste löscht ein Zeichen statt zu schließen. */
        boolean textInput;
        private final int widthDp;
        int maxHeightDp = 480;

        Overlay(int widthDp) {
            this.widthDp = widthDp;
            box = new Lin(true) {
                @Override protected void paintComponent(Graphics g) {
                    Ui.aa(g);
                    Ui.round(g, new Color(0x1F2B38), 0, 0, getWidth(), getHeight(), 12);
                    g.setColor(new Color(0x3A4C5E));
                    ((Graphics2D) g).setStroke(new java.awt.BasicStroke(Ui.dp(1)));
                    g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, Ui.dp(24), Ui.dp(24));
                }
            };
            box.pad(24, 18, 24, 18);
            setLayout(null);
            add(box);
            addMouseListener(new MouseAdapter() { }); // Klicks nicht zur Seite durchlassen
        }

        int innerW() { return Ui.dp(widthDp - 48); }

        @Override public void doLayout() {
            int w = Math.min(Ui.dp(widthDp), getWidth() - Ui.dp(40));
            Dimension d = box.getPreferredSize();
            int h = Math.min(d.height, Math.min(Ui.dp(maxHeightDp), getHeight() - Ui.dp(40)));
            box.setBounds((getWidth() - w) / 2, (getHeight() - h) / 2, w, h);
        }

        @Override protected void paintComponent(Graphics g) {
            g.setColor(new Color(0xB0000000, true));
            g.fillRect(0, 0, getWidth(), getHeight());
        }

        void focusFirst() {
            doLayout();
            box.validate();
            if (first != null && first.isShowing()) first.requestFocusInWindow();
            else Ui.moveFocus(this, null, 0);
        }

        void close() { App.closeOverlay(this); }

        void cancel() {
            close();
            if (onCancel != null) onCancel.run();
        }

        boolean key(KeyEvent e) { return false; }

        void open() { App.showOverlay(this); }
    }

    private static Ui.Label titleLabel(Overlay o, String title) {
        Ui.Label t = new Ui.Label(title, 20, Ui.TEXT, true).lines(3);
        t.wrapW = o.innerW();
        return t;
    }

    /** Meldung mit Knöpfen; def = vorgewählter Knopf. Jeder Knopf schließt den Dialog. */
    static Overlay ask(String title, String text, String[] buttons, Runnable[] actions, int def) {
        Overlay o = new Overlay(620);
        if (title != null && !title.isEmpty()) o.box.add(titleLabel(o, title), -1, -2, 0, 0, 0, 0, 10);
        if (text != null && !text.isEmpty()) {
            Ui.Label l = new Ui.Label(text, 16, Ui.MUTED, false).lines(16);
            l.wrapW = o.innerW();
            o.box.add(l, -1, -2, 0, 0, 0, 0, 16);
        }
        Lin row = Lin.row();
        for (int i = 0; i < buttons.length; i++) {
            final Runnable r = actions != null && i < actions.length ? actions[i] : null;
            Ui.Button b = new Ui.Button(buttons[i], () -> {
                o.close();
                if (r != null) r.run();
            });
            row.add(b, -2, -2, 1, 0, 0, i < buttons.length - 1 ? 10 : 0, 0);
            if (i == def) o.first = b;
        }
        o.box.add(row, -1, -2, 0, 0, 4, 0, 0);
        o.open();
        return o;
    }

    static void message(String title, String text) { ask(title, text, new String[]{"OK"}, null, 0); }

    /** Nachfrage mit „Abbrechen“ vorausgewählt, damit OK nicht versehentlich etwas löscht. */
    static void confirm(String title, String text, String yes, Runnable r) {
        ask(title, text, new String[]{yes, "Abbrechen"}, new Runnable[]{r, null}, 1);
    }

    /** Auswahlliste; selected = vorgewählte Zeile. */
    static Overlay menu(String title, String[] items, int selected, Pick p) { return list(title, items, selected, -1, p); }

    static Overlay menu(String title, String[] items, Pick p) { return menu(title, items, 0, p); }

    /** Einfachauswahl: aktueller Wert mit ● markiert. */
    static Overlay choose(String title, String[] items, int current, Pick p) { return list(title, items, Math.max(0, current), current, p); }

    private static Overlay list(String title, String[] items, int selected, int mark, Pick p) {
        Overlay o = new Overlay(720);
        o.maxHeightDp = 500;
        if (title != null && !title.isEmpty()) o.box.add(titleLabel(o, title), -1, -2, 0, 0, 0, 0, 10);
        boolean two = false;
        for (String s : items) if (s.contains("\n")) { two = true; break; }
        final boolean twoLines = two;
        Ui.TvList<String> l = new Ui.TvList<>(two ? 58 : 40, 2, (g, s, i, w, h, sel, foc) -> {
            int x = Ui.dp(14);
            if (mark >= 0) {
                Ui.draw(g, i == mark ? "●" : "○", 16, false, i == mark ? Ui.ACCENT : Ui.MUTED, x, (h - Ui.lineHeight(16)) / 2, Ui.dp(30));
                x += Ui.dp(32);
            }
            String[] ls = s.split("\n", 2);
            if (twoLines) {
                Ui.draw(g, ls[0], 17, false, Ui.TEXT, x, Ui.dp(6), w - x - Ui.dp(10));
                if (ls.length > 1) Ui.draw(g, ls[1], 13, false, Ui.MUTED, x, Ui.dp(32), w - x - Ui.dp(10));
            } else {
                Ui.draw(g, ls[0], 17, false, Ui.TEXT, x, (h - Ui.lineHeight(17)) / 2 + Ui.dp(2), w - x - Ui.dp(10));
            }
        });
        l.items.addAll(Arrays.asList(items));
        l.select(Math.max(0, Math.min(selected, items.length - 1)));
        l.onOk = i -> {
            o.close();
            p.picked(i);
        };
        int rows = Math.min(items.length, two ? 7 : 10);
        o.box.add(l, -1, rows * ((two ? 58 : 40) + 2), 0, 0, 0, 0, 0);
        o.first = l;
        o.open();
        return o;
    }

    /** Menü mit Texten und Aktionen. */
    static void actions(String title, List<String> names, List<Runnable> acts) {
        menu(title, names.toArray(new String[0]), i -> acts.get(i).run());
    }

    static List<String> list() { return new ArrayList<>(); }
}
