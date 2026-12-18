package de.mediathek.rekorder;

import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.util.HashMap;
import java.util.Map;

/**
 * Einfaches Zeilen-/Spalten-Layout wie Androids LinearLayout: Breite/Höhe -1 = ganz, -2 = nach Inhalt, sonst dp;
 * Gewicht verteilt den Rest; Ränder in dp. Zeilen zentrieren senkrecht.
 */
class Lin extends JPanel {
    static final class P {
        final int w, h, l, t, r, b;
        final float weight;

        P(int w, int h, float weight, int l, int t, int r, int b) {
            this.w = w; this.h = h; this.weight = weight; this.l = l; this.t = t; this.r = r; this.b = b;
        }
    }

    final boolean vertical;
    private final Map<Component, P> params = new HashMap<>();

    Lin(boolean vertical) {
        this.vertical = vertical;
        setOpaque(false);
        setLayout(new L());
    }

    static Lin row() { return new Lin(false); }

    static Lin col() { return new Lin(true); }

    /** w/h: -1 = ganz, -2 = nach Inhalt, sonst dp. */
    <C extends Component> C add(C c, int w, int h, float weight, int l, int t, int r, int b) {
        params.put(c, new P(w, h, weight, l, t, r, b));
        super.add(c);
        return c;
    }

    <C extends Component> C add(C c, int w, int h) { return add(c, w, h, 0, 0, 0, 0, 0); }

    void pad(int l, int t, int r, int b) {
        setBorder(javax.swing.BorderFactory.createEmptyBorder(Ui.dp(t), Ui.dp(l), Ui.dp(b), Ui.dp(r)));
    }

    /** Hinzufügen ohne Layout-Angaben (für BorderLayout-Hüllen). */
    @Override public Component add(Component c) { return super.add(c); }

    @Override public void remove(Component c) { params.remove(c); super.remove(c); }

    @Override public void removeAll() { params.clear(); super.removeAll(); }

    private P p(Component c) {
        P p = params.get(c);
        return p != null ? p : new P(-2, -2, 0, 0, 0, 0, 0);
    }

    private final class L implements LayoutManager2 {
        @Override public void addLayoutComponent(Component c, Object o) { }
        @Override public void addLayoutComponent(String n, Component c) { }
        @Override public void removeLayoutComponent(Component c) { }
        @Override public Dimension maximumLayoutSize(Container t) { return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE); }
        @Override public float getLayoutAlignmentX(Container t) { return 0; }
        @Override public float getLayoutAlignmentY(Container t) { return 0; }
        @Override public void invalidateLayout(Container t) { }
        @Override public Dimension minimumLayoutSize(Container t) { return new Dimension(0, 0); }

        private int main(Component c, P p) {
            int s = vertical ? p.h : p.w;
            if (s > 0) return Ui.dp(s);
            if (s == -2) return vertical ? c.getPreferredSize().height : c.getPreferredSize().width;
            return 0;
        }

        @Override public Dimension preferredLayoutSize(Container t) {
            int a = 0, b = 0;
            for (Component c : t.getComponents()) {
                if (!c.isVisible()) continue;
                P p = p(c);
                Dimension d = c.getPreferredSize();
                int w = p.w > 0 ? Ui.dp(p.w) : d.width, h = p.h > 0 ? Ui.dp(p.h) : d.height;
                if (vertical) { a += h + Ui.dp(p.t + p.b); b = Math.max(b, w + Ui.dp(p.l + p.r)); }
                else { a += w + Ui.dp(p.l + p.r); b = Math.max(b, h + Ui.dp(p.t + p.b)); }
            }
            Insets in = t.getInsets();
            return vertical ? new Dimension(b + in.left + in.right, a + in.top + in.bottom)
                    : new Dimension(a + in.left + in.right, b + in.top + in.bottom);
        }

        @Override public void layoutContainer(Container t) {
            Insets in = t.getInsets();
            int W = t.getWidth() - in.left - in.right, H = t.getHeight() - in.top - in.bottom;
            int total = vertical ? H : W, cross = vertical ? W : H;
            Component[] cs = t.getComponents();
            int used = 0;
            float weights = 0;
            for (Component c : cs) {
                if (!c.isVisible()) continue;
                P p = p(c);
                used += main(c, p) + Ui.dp(vertical ? p.t + p.b : p.l + p.r);
                if (p.weight > 0) weights += p.weight;
                else if ((vertical ? p.h : p.w) == -1) weights += 1;
            }
            int rest = Math.max(0, total - used);
            int pos = vertical ? in.top : in.left;
            for (Component c : cs) {
                if (!c.isVisible()) continue;
                P p = p(c);
                float wgt = p.weight > 0 ? p.weight : (vertical ? p.h : p.w) == -1 ? 1 : 0;
                int m = main(c, p) + (weights > 0 && wgt > 0 ? Math.round(rest * wgt / weights) : 0);
                int cs1 = vertical ? p.w : p.h;
                int ml = Ui.dp(vertical ? p.l : p.t), mr = Ui.dp(vertical ? p.r : p.b);
                int x;
                if (cs1 == -1) x = cross - ml - mr;
                else if (cs1 > 0) x = Ui.dp(cs1);
                else x = Math.min(cross - ml - mr, vertical ? c.getPreferredSize().width : c.getPreferredSize().height);
                int off = vertical ? ml : (cs1 == -1 ? ml : ml + (cross - ml - mr - x) / 2);
                pos += Ui.dp(vertical ? p.t : p.l);
                if (vertical) c.setBounds(in.left + off, pos, Math.max(0, x), Math.max(0, m));
                else c.setBounds(pos, in.top + off, Math.max(0, m), Math.max(0, x));
                pos += m + Ui.dp(vertical ? p.b : p.r);
            }
        }
    }
}
