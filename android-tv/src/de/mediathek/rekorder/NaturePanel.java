package de.mediathek.rekorder;

import android.widget.Button;

import de.mediathek.rekorder.mdk.Nature;
import de.mediathek.rekorder.mdk.Node;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Natur: heimische Tiere, Pflanzen und Pilze mit Foto, Beschreibung, Jahreszeit und Tierstimmen; Aufbau wie „Wiki“. */
final class NaturePanel extends WikiPanel {
    private static final String KEY = "naturWo";
    private Button where;

    NaturePanel(HomeActivity a) { super(a); }

    @Override String title() { return "Natur"; }

    @Override String key() { return "naturSuche"; }

    @Override String source() { return "Heimische Natur"; }

    @Override String hint() { return "Tier, Pflanze oder Pilz suchen, z. B. Specht … (OK: Tastatur)"; }

    @Override String panelHint() { return "OK: Vollbild bzw. ♪ Tierstimme      ►: Text scrollen      A− / A+: Schrift      Zurück: zur vorigen Liste"; }

    private int cur() { return Math.max(0, Math.min(3, Prefs.sp(a).getInt(KEY, 0))); }

    private String[] names() {
        String m = new SimpleDateFormat("LLLL", Locale.GERMAN).format(new Date()), p = SkyPlace.name(a);
        return new String[]{"Deutschland", "Deutschland im " + m, "Um " + p + " (30 km)", "Um " + p + " im " + m};
    }

    private String filter() {
        int i = cur();
        // Standort nur auf etwa 1 km genau weitergeben
        return (i % 2 == 1 ? "&month=" + (Calendar.getInstance().get(Calendar.MONTH) + 1) : "")
                + (i >= 2 ? String.format(Locale.ROOT, "&lat=%.2f&lng=%.2f&radius=30", SkyPlace.lat(a), SkyPlace.lon(a)) : "");
    }

    @Override void setup(NodePanel n) {
        n.inline = true; // Tierstimmen
        n.listImages = true;
    }

    @Override List<Node> first() { return Nature.groups(filter(), names()[cur()]); }

    @Override Node find(String q) { return Nature.search(q, filter(), names()[cur()]); }

    @Override Button extra() {
        where = Ui.button(a, names()[cur()] + " ▾", () -> {
            String[] n = java.util.Arrays.copyOf(names(), 5);
            n[4] = "Standort ändern …";
            Ui.choose(a, "Gebiet und Zeitraum", n, cur(), i -> {
                if (i == 4) SkyPlace.ask(a, this::changed);
                else { Prefs.sp(a).edit().putInt(KEY, i).apply(); changed(); }
            });
        });
        where.setSingleLine(true); // lange Ortsnamen sollen das Suchfeld nicht verdrängen
        where.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        where.setMaxWidth(Ui.dp(a, 270));
        return where;
    }

    private void changed() {
        where.setText(names()[cur()] + " ▾");
        restart();
    }

    @Override void shown() {
        String t = names()[cur()] + " ▾"; // Standort oder Monat inzwischen anders?
        if (!t.contentEquals(where.getText())) changed();
        super.shown();
    }
}
