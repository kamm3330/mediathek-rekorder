package de.mediathek.rekorder;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Apps: alle startbaren Android-Apps des Geräts als Kacheln. */
final class AppsPanel extends Panel {
    private TileGrid g;
    private boolean loading;
    /** ► / OK kam, bevor die Liste geladen war (leere Liste nimmt keinen Fokus an). */
    private boolean wantFocus;

    AppsPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Apps"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        g = new TileGrid(a, 130, 112);
        p.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: App starten", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() { load(); }

    /** Nach der Rückkehr neu einlesen: inzwischen kann eine App installiert oder gelöscht worden sein. */
    @Override void resume() { load(); }

    @Override void focus() { wantFocus = !g.grid.requestFocus(); }

    @Override void hidden() { wantFocus = false; }

    private void load() {
        if (loading) return;
        loading = true;
        if (g.tiles.isEmpty()) status("Lade Apps …");
        new Thread(() -> {
            List<TileGrid.Tile> t = new ArrayList<>();
            try {
                t = read();
            } finally {
                final List<TileGrid.Tile> r = t;
                a.runOnUiThread(() -> {
                    loading = false;
                    if (a.isDestroyed()) return;
                    int sel = g.grid.getSelectedItemPosition();
                    g.set(r);
                    if (sel >= 0 && sel < r.size()) g.grid.setSelection(sel);
                    status(r.size() + " Apps");
                    if (wantFocus && visible()) g.grid.post(this::focus);
                });
            }
        }, "apps").start();
    }

    private List<TileGrid.Tile> read() {
        PackageManager pm = a.getPackageManager();
        Map<String, ResolveInfo> found = new LinkedHashMap<>();
        // TV-Oberfläche einer App zuerst; hat sie eine, entfällt der normale Eintrag
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            List<String> before = new ArrayList<>();
            for (ResolveInfo r : found.values()) before.add(r.activityInfo.packageName);
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String pkg = r.activityInfo.packageName;
                if (!pkg.equals(a.getPackageName()) && !before.contains(pkg)) found.put(pkg + "/" + r.activityInfo.name, r);
            }
        }
        List<TileGrid.Tile> out = new ArrayList<>();
        for (ResolveInfo r : found.values()) {
            TileGrid.Tile t = new TileGrid.Tile(String.valueOf(r.loadLabel(pm)), "");
            Drawable icon = r.loadIcon(pm);
            t.custom = (img, fallback) -> img.setImageDrawable(icon);
            ComponentName c = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            t.click = () -> start(c, t.title);
            out.add(t);
        }
        Collator order = Collator.getInstance(Locale.GERMAN);
        out.sort((x, y) -> order.compare(x.title, y.title));
        return out;
    }

    private void start(ComponentName c, String name) {
        try {
            a.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(c)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (RuntimeException e) { // gelöscht, gesperrt …
            Toast.makeText(a, name + " lässt sich nicht starten", Toast.LENGTH_LONG).show();
            load();
        }
    }
}
