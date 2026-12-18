package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;

import java.awt.FontMetrics;
import java.util.List;

/**
 * Trefferliste links, Details rechts. Wird von der Suche und der Merkliste benutzt.
 * Filme auf der Merkliste tragen einen Stern; OK lang (oder Taste M) merkt bzw. entfernt.
 */
final class FilmList {
    final Lin body = Lin.row();
    final Ui.TvList<Film> list;
    final List<Film> films;
    private final Ui.Label dTitle, dMeta, dText;
    /** OK lang: Standard ist Merken/Entfernen. */
    Ui.TvList.Pos onLong = this::toggle;

    FilmList() {
        list = new Ui.TvList<>(60, 2, (g, f, i, w, h, sel, foc) -> {
            int x = Ui.dp(8);
            if (Merkliste.contains(f)) Ui.draw(g, "★", 20, true, Ui.ACCENT, x, (h - Ui.lineHeight(20)) / 2, Ui.dp(26));
            x += Ui.dp(30);
            int right = w - Ui.dp(14) - Ui.dp(74);
            // Länge rechtsbündig
            g.setFont(Ui.font(14, false));
            FontMetrics fm = g.getFontMetrics();
            String len = Fmt.duration(f.duration);
            int lw = fm.stringWidth(len);
            Ui.draw(g, len, 14, false, Ui.TEXT, right - lw, (h - Ui.lineHeight(14)) / 2, lw + 2);
            int end = right - Ui.dp(74);
            if (!f.urlHd.isEmpty()) {
                int bw = Ui.dp(34), bh = Ui.dp(20);
                int bx = end - bw + Ui.dp(4);
                Ui.round(g, Ui.OK, bx, (h - bh) / 2, bw, bh, 5);
                g.setFont(Ui.font(12, true));
                fm = g.getFontMetrics();
                g.setColor(Ui.DARK);
                g.drawString("HD", bx + (bw - fm.stringWidth("HD")) / 2, (h - bh) / 2 + (bh - fm.getHeight()) / 2 + fm.getAscent());
                end = bx - Ui.dp(8);
            }
            Ui.draw(g, f.title, 18, true, Ui.TEXT, x, Ui.dp(7), end - x);
            Ui.draw(g, meta(f, " · ").replace(" · " + Fmt.duration(f.duration), ""), 13, false, Ui.MUTED, x, Ui.dp(34), end - x);
        });
        films = list.items;
        list.playColumn = true;
        list.onSelect = this::detail;
        list.onOk = this::open;
        list.onPlay = this::play;
        list.onLong = i -> { if (i >= 0 && i < films.size()) onLong.at(i); };
        body.add(list, 0, -1, 1.7f, 0, 0, 16, 0);

        Ui.Box d = new Ui.Box(Ui.PANEL);
        Lin dl = new Lin(true);
        dl.pad(16, 14, 16, 14);
        d.setLayout(new java.awt.BorderLayout());
        d.add(dl);
        dTitle = new Ui.Label("", 19, Ui.TEXT, true).lines(2);
        dMeta = new Ui.Label("", 14, Ui.ACCENT, false).lines(3);
        dText = new Ui.Label("", 15, Ui.MUTED, false).lines(30);
        dl.add(dTitle, -1, 56);
        dl.add(dMeta, -1, 50, 0, 0, 6, 0, 8);
        dl.add(dText, -1, 0, 1, 0, 0, 0, 0);
        body.add(d, 0, -1, 1, 0, 0, 0, 0);
    }

    void refresh() {
        list.changed();
        detail(list.selected);
    }

    void detail(int i) {
        if (i < 0 || i >= films.size()) {
            dTitle.setText("");
            dMeta.setText("");
            dText.setText("");
            return;
        }
        Film f = films.get(i);
        dTitle.setText((Merkliste.contains(f) ? "★ " : "") + f.title);
        dMeta.setText(meta(f, "\n"));
        dText.setText(f.description);
    }

    static String meta(Film f, String sep) {
        StringBuilder s = new StringBuilder(f.channel);
        if (!f.topic.isEmpty() && !f.topic.equals(f.title)) s.append(" · ").append(f.topic);
        s.append(sep).append(Fmt.date(f.timestamp));
        if (f.duration > 0) s.append(" · ").append(Fmt.duration(f.duration));
        return s.toString();
    }

    void open(int i) {
        if (i >= 0 && i < films.size()) App.push(new DetailPage(films.get(i)));
    }

    void play(int i) {
        if (i >= 0 && i < films.size()) Player.play(films.get(i));
    }

    void toggle(int i) {
        boolean on = Merkliste.toggle(films.get(i));
        App.toast(on ? "★ Auf die Merkliste gesetzt" : "Von der Merkliste entfernt");
        refresh();
    }
}
