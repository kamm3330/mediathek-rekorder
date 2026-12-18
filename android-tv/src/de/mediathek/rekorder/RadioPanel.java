package de.mediathek.rekorder;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Http;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Radio: Sender aus Radio.txt (Name=URL) im Aufnahme-Ordner, als Kacheln mit Logo. */
final class RadioPanel extends Panel {
    private static final String RB = "https://de1.api.radio-browser.info/json/stations/";
    private TileGrid g;
    private Button reload;
    private int gen;
    private boolean loaded;

    RadioPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Radio"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        g = new TileGrid(a, 140, 116);
        p.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        LinearLayout foot = Ui.row(a);
        foot.addView(Ui.text(a, "OK: hören      Sender: Radio.txt im Aufnahme-Ordner (Name=URL)", 12, Ui.MUTED, false),
                Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        reload = Ui.button(a, "↻ Neu laden", this::load);
        reload.setTextSize(12);
        foot.addView(reload);
        p.addView(foot, Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() { if (!loaded) load(); }

    @Override void focus() { if (g.tiles.isEmpty()) reload.requestFocus(); else g.grid.requestFocus(); }

    private void load() {
        loaded = true;
        final int my = ++gen;
        status("Lade Radio.txt …");
        new Thread(() -> {
            UserFiles.Text t = UserFiles.read(a, Feeds.RADIO_FILE);
            List<Feeds.Entry> es = Feeds.parseList(t.text);
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                show(es);
                status(es.size() + " Sender · " + t.where);
            });
            icons(es, my);
        }).start();
    }

    private void show(List<Feeds.Entry> es) {
        SharedPreferences sp = Prefs.sp(a);
        JSONObject known = known(sp);
        List<TileGrid.Tile> l = new ArrayList<>();
        for (Feeds.Entry e : es) {
            TileGrid.Tile x = new TileGrid.Tile(e.name, "");
            x.image = !e.logo.isEmpty() ? e.logo : known.optString(e.url, "").isEmpty() ? null : known.optString(e.url);
            x.click = () -> Player.live(a, e.name, e.url);
            l.add(x);
        }
        g.set(l);
        if (a.inContent() && !l.isEmpty() && !reload.hasFocus()) g.grid.requestFocus();
    }

    private static JSONObject known(SharedPreferences sp) {
        try { return new JSONObject(sp.getString("radioIcons", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    /** Fehlende Logos bei radio-browser.info suchen (einmal je Adresse, Ergebnis wird gemerkt). */
    private void icons(List<Feeds.Entry> es, int my) {
        SharedPreferences sp = Prefs.sp(a);
        boolean changed = false;
        for (Feeds.Entry e : es) {
            if (my != gen) return;
            JSONObject known = known(sp);
            if (!e.logo.isEmpty() || known.has(e.url)) continue;
            String icon = "";
            try {
                icon = favicon(Http.getText(RB + "byurl?url=" + java.net.URLEncoder.encode(e.url, "UTF-8"))[1]);
                if (icon.isEmpty()) icon = favicon(Http.getText(RB + "byname/" + java.net.URLEncoder.encode(e.name, "UTF-8").replace("+", "%20")
                        + "?limit=5&order=votes&reverse=true&hidebroken=true")[1]);
            } catch (Exception ignored) {
                continue; // später erneut versuchen
            }
            try {
                known.put(e.url, icon);
                sp.edit().putString("radioIcons", known.toString()).apply();
            } catch (Exception ignored) { }
            changed |= !icon.isEmpty();
        }
        if (changed) a.runOnUiThread(() -> {
            if (my != gen || !Ui.alive(a)) return;
            JSONObject known = known(sp);
            for (int i = 0; i < g.tiles.size() && i < es.size(); i++) {
                TileGrid.Tile x = g.tiles.get(i);
                if (x.image == null && !known.optString(es.get(i).url, "").isEmpty()) x.image = known.optString(es.get(i).url);
            }
            g.changed();
        });
    }

    private static String favicon(String json) throws Exception {
        JSONArray a = new JSONArray(json);
        for (int i = 0; i < a.length(); i++) {
            String f = a.getJSONObject(i).optString("favicon", "").trim();
            if (f.startsWith("http") && !f.toLowerCase(java.util.Locale.ROOT).contains(".svg")) return f;
        }
        return "";
    }
}
