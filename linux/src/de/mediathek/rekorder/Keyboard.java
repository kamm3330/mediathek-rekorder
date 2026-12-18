package de.mediathek.rekorder;

import java.awt.Graphics;
import java.awt.FontMetrics;
import java.awt.event.KeyEvent;

/** Bildschirmtastatur für die Fernbedienung; eine echte Tastatur funktioniert dabei auch. */
final class Keyboard {
    private static final String[] LOWER = {"1234567890ß", "qwertzuiopü", "asdfghjklöä", "yxcvbnm-._/", "!#+*><@:~&="};
    private static final String[] UPPER = {"1234567890?", "QWERTZUIOPÜ", "ASDFGHJKLÖÄ", "YXCVBNM;,'\"", "!#+*><@:()%"};

    private Keyboard() {}

    static void edit(Ui.Field f) { edit(f, null); }

    /** Text von f bearbeiten; done läuft nach „Fertig“. */
    static void edit(Ui.Field f, Runnable done) {
        StringBuilder text = new StringBuilder(f.value());
        boolean[] upper = {false};
        Dialogs.Overlay o = new Dialogs.Overlay(860) {
            @Override boolean key(KeyEvent e) {
                char c = e.getKeyChar();
                if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    if (text.length() > 0) text.setLength(text.length() - 1);
                    repaint();
                    return true;
                }
                if (c != KeyEvent.CHAR_UNDEFINED && c >= ' ' && !e.isControlDown() && !e.isAltDown()
                        && e.getKeyCode() != KeyEvent.VK_ENTER) {
                    text.append(c);
                    repaint();
                    return true;
                }
                return false;
            }
        };
        o.textInput = true;
        o.maxHeightDp = 520;
        o.box.add(new Ui.Label(f.title, 18, Ui.MUTED, false), -1, -2, 0, 0, 0, 0, 8);
        boolean hidden = f.isHidden();
        javax.swing.JComponent preview = new javax.swing.JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Ui.aa(g);
                Ui.round(g, Ui.FIELD_FOCUS, 0, 0, getWidth(), getHeight(), 8);
                g.setFont(Ui.font(20, false));
                FontMetrics fm = g.getFontMetrics();
                String s = hidden ? "•".repeat(text.length()) : text.toString();
                s = Ui.ellipsizeStart(s + "▏", fm, getWidth() - Ui.dp(28));
                g.setColor(Ui.TEXT);
                g.drawString(s, Ui.dp(14), (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            }
        };
        o.box.add(preview, -1, 50, 0, 0, 0, 0, 12);
        Ui.Button[][] keys = new Ui.Button[LOWER.length][];
        for (int r = 0; r < LOWER.length; r++) {
            Lin row = Lin.row();
            keys[r] = new Ui.Button[LOWER[r].length()];
            for (int i = 0; i < LOWER[r].length(); i++) {
                final int rr = r, ii = i;
                Ui.Button b = new Ui.Button(String.valueOf(LOWER[r].charAt(i)), 20, null);
                b.setAction(() -> {
                    text.append((upper[0] ? UPPER : LOWER)[rr].charAt(ii));
                    preview.repaint();
                });
                keys[r][i] = b;
                row.add(b, 0, 46, 1, 0, 0, i < LOWER[r].length() - 1 ? 6 : 0, 0);
            }
            o.box.add(row, -1, -2, 0, 0, 0, 0, 6);
        }
        Lin bottom = Lin.row();
        Ui.Button shift = new Ui.Button("⇧ Groß", 16, null);
        shift.setAction(() -> {
            upper[0] = !upper[0];
            shift.setText(upper[0] ? "⇩ klein" : "⇧ Groß");
            for (int r = 0; r < keys.length; r++)
                for (int i = 0; i < keys[r].length; i++) keys[r][i].setText(String.valueOf((upper[0] ? UPPER : LOWER)[r].charAt(i)));
        });
        Ui.Button space = new Ui.Button("Leerzeichen", 16, () -> { text.append(' '); preview.repaint(); });
        Ui.Button del = new Ui.Button("⌫", 18, () -> {
            if (text.length() > 0) text.setLength(text.length() - 1);
            preview.repaint();
        });
        Ui.Button clear = new Ui.Button("Leeren", 16, () -> { text.setLength(0); preview.repaint(); });
        Ui.Button ok = new Ui.Button("Fertig", 16, () -> {
            o.close();
            f.setValue(text.toString());
            if (done != null) done.run();
        });
        Ui.Button cancel = new Ui.Button("Abbrechen", 16, o::close);
        bottom.add(shift, -2, 46, 1.2f, 0, 0, 6, 0);
        bottom.add(space, -2, 46, 2.5f, 0, 0, 6, 0);
        bottom.add(del, -2, 46, 1, 0, 0, 6, 0);
        bottom.add(clear, -2, 46, 1, 0, 0, 6, 0);
        bottom.add(ok, -2, 46, 1.3f, 0, 0, 6, 0);
        bottom.add(cancel, -2, 46, 1.3f, 0, 0, 0, 0);
        o.box.add(bottom, -1, -2, 0, 0, 4, 0, 0);
        o.box.add(new Ui.Label("OK: Zeichen eingeben   ·   Zurück: abbrechen   ·   Eine echte Tastatur geht auch", 13, Ui.MUTED, false),
                -1, -2, 0, 0, 10, 0, 0);
        o.first = keys[1][0];
        o.open();
    }
}
