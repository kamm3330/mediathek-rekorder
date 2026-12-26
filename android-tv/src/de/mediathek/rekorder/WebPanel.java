package de.mediathek.rekorder;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.Toast;

import de.mediathek.rekorder.core.Favicon;
import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Http;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** WEB: Links aus web.txt (Name=Adresse) als Kacheln mit dem Symbol der Webseite; OK öffnet den Browser des Geräts. */
final class WebPanel extends Panel {
    static final String FILE = "web.txt";
    private static final long KEEP = 30L * 86400_000; // Symbole nach 30 Tagen neu holen
    private final ExecutorService icons = Executors.newFixedThreadPool(3);
    private TileGrid g;
    private Button browser, reload;
    /** Haken „Fullscreen“: der installierte Browser zeigt die Seite ohne Tabs und Adressfeld (Custom Tab, z. B. Firefox, Chrome). */
    private CheckBox full;
    private boolean loaded, wantGrid;
    private int gen;

    WebPanel(HomeActivity a) { super(a); }

    @Override String title() { return "WEB"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        g = new TileGrid(a, 150, 122);
        p.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        LinearLayout foot = Ui.row(a);
        foot.addView(Ui.text(a, "OK: öffnen      Links: web.txt im Ordner config (Name=Adresse)", 12, Ui.MUTED, false), Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        browser = Ui.button(a, "", this::pickBrowser);
        browser.setTextSize(12);
        foot.addView(browser, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        reload = Ui.button(a, "↻ Neu laden", this::load);
        reload.setTextSize(12);
        foot.addView(reload, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        full = new CheckBox(a);
        full.setTextSize(12);
        android.content.res.ColorStateList c = new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused}, {-android.R.attr.state_enabled}, {}},
                new int[]{Ui.ON_ACCENT, Ui.MUTED, Ui.TEXT});
        full.setTextColor(c);
        full.setButtonTintList(c);
        full.setBackground(Ui.focusBg(a, Ui.BTN, Ui.ACCENT, 0));
        full.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 14), 0);
        full.setMinHeight(Ui.dp(a, 44));
        full.setChecked(Prefs.sp(a).getBoolean("webFull", false));
        full.setOnCheckedChangeListener((v, on) -> Prefs.sp(a).edit().putBoolean("webFull", on).apply());
        foot.addView(full, Ui.lp(a, -2, -2, 0, 8, 0, 0, 0));
        browser.setNextFocusLeftId(browser.getId());
        full.setId(View.generateViewId());
        full.setNextFocusRightId(full.getId());
        p.addView(foot, Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() {
        if (!loaded) load();
        showBrowser();
    }

    @Override void resume() { shown(); }

    @Override void focus() {
        wantGrid = g.tiles.isEmpty();
        if (wantGrid) reload.requestFocus(); else g.grid.requestFocus();
    }

    private void load() {
        loaded = true;
        final int my = ++gen;
        status("Lade web.txt …");
        new Thread(() -> {
            UserFiles.Text t = UserFiles.read(a, FILE);
            List<Feeds.Entry> es = Feeds.parseList(t.text);
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                show(es, my);
                status(es.size() + (es.size() == 1 ? " Link · " : " Links · ") + t.where);
            });
        }, "web").start();
    }

    private void show(List<Feeds.Entry> es, int my) {
        List<TileGrid.Tile> l = new ArrayList<>();
        for (Feeds.Entry e : es) {
            TileGrid.Tile x = new TileGrid.Tile(e.name, e.url.replaceFirst("^https?://(www\\.)?", "").replaceAll("/.*$", ""));
            x.res = R.drawable.ic_web; // bis das Symbol geladen ist
            x.click = () -> open(e.url);
            l.add(x);
            icons.execute(() -> {
                if (my != gen) return;
                Bitmap b = icon(e);
                if (b != null) a.runOnUiThread(() -> {
                    if (my != gen || !Ui.alive(a)) return;
                    x.custom = (img, fallback) -> img.setImageBitmap(b);
                    g.changed();
                });
            });
        }
        g.set(l);
        if (wantGrid && !l.isEmpty() && visible() && a.inContent()) g.grid.requestFocus();
        wantGrid = false;
    }

    /** Symbol der Webseite, auf dem Gerät zwischengespeichert. */
    private Bitmap icon(Feeds.Entry e) {
        String host = Uri.parse(e.url).getHost();
        File f = new File(a.getCacheDir(), "symbol_" + Integer.toHexString((host + "|" + e.logo).hashCode()));
        Bitmap old = f.isFile() ? BitmapFactory.decodeFile(f.getPath()) : null;
        if (old != null && System.currentTimeMillis() - f.lastModified() < KEEP) return old;
        List<String> urls = new ArrayList<>();
        try {
            if (!e.logo.isEmpty()) urls.add(e.logo);
            else urls.addAll(Favicon.candidates(e.url));
        } catch (Exception ignored) { }
        for (String u : urls) {
            try {
                byte[] d = Http.getBytes(u, 0, -1);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(d, 0, d.length, o);
                if (o.outWidth <= 0 || o.outWidth > 2048 || o.outHeight > 2048) continue; // z. B. eine HTML-Fehlerseite
                Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length);
                if (b == null) continue;
                try (java.io.OutputStream out = new java.io.FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
                return b;
            } catch (Exception | OutOfMemoryError ignored) { /* nächste Adresse versuchen */ }
        }
        return old;
    }

    // ------------------------------------------------------------------ Browser

    /** Installierte Browser; der Platzhalter „Kein Browser“ von Google TV zählt nicht. */
    private List<ResolveInfo> browsers() {
        List<ResolveInfo> r = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        // Eine neutrale Adresse, damit sich nur Browser melden und nicht z. B. die App einer Webseite
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")).addCategory(Intent.CATEGORY_BROWSABLE);
        for (ResolveInfo x : a.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_ALL)) {
            String p = x.activityInfo.packageName;
            if (!p.contains("frameworkpackagestubs") && !p.equals(a.getPackageName()) && !seen.contains(p)) { seen.add(p); r.add(x); }
        }
        return r;
    }

    /** Gewählter Browser, sonst der Standard des Geräts, sonst der erste gefundene; null = keiner da. */
    private ResolveInfo current(List<ResolveInfo> l) {
        String want = Prefs.sp(a).getString("webBrowser", "");
        for (ResolveInfo x : l) if (x.activityInfo.packageName.equals(want)) return x;
        ResolveInfo d = a.getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")), PackageManager.MATCH_DEFAULT_ONLY);
        if (d != null) for (ResolveInfo x : l) if (x.activityInfo.packageName.equals(d.activityInfo.packageName)) return x;
        return l.isEmpty() ? null : l.get(0);
    }

    private void showBrowser() {
        ResolveInfo b = current(browsers());
        browser.setText("Browser: " + (b == null ? "keiner" : b.loadLabel(a.getPackageManager())));
        boolean can = b != null && canFull(b.activityInfo.packageName);
        if (!can && full.hasFocus()) reload.requestFocus();
        full.setEnabled(can);
        full.setFocusable(can);
        full.setText(can || b == null ? "Fullscreen" : "Fullscreen (kann dieser Browser nicht)");
        reload.setNextFocusRightId(can ? full.getId() : reload.getId());
    }

    private boolean canFull(String pkg) {
        return a.getPackageManager().resolveService(new Intent("android.support.customtabs.action.CustomTabsService").setPackage(pkg), 0) != null;
    }

    private void pickBrowser() {
        List<ResolveInfo> l = browsers();
        if (l.isEmpty()) { noBrowser(); return; }
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = String.valueOf(l.get(i).loadLabel(a.getPackageManager()));
        Ui.choose(a, "Webseiten öffnen mit", names, l.indexOf(current(l)), i -> {
            Prefs.sp(a).edit().putString("webBrowser", l.get(i).activityInfo.packageName).apply();
            showBrowser();
        });
    }

    private void noBrowser() {
        Ui.message(a, "Kein Browser", "Auf diesem Gerät ist kein Browser installiert. Im Play Store gibt es Browser für den Fernseher, z. B. „ReelBrowser“.");
    }

    private void open(String url) {
        ResolveInfo b = current(browsers());
        if (b == null) { noBrowser(); return; }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(b.activityInfo.packageName);
            if (full.isChecked() && canFull(b.activityInfo.packageName)) {
                android.os.Bundle x = new android.os.Bundle();
                x.putBinder("android.support.customtabs.extra.SESSION", null); // so verlangt es die Schnittstelle, auch ohne Sitzung
                i.putExtras(x).putExtra("android.support.customtabs.extra.ENABLE_URLBAR_HIDING", true);
            } else {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            a.startActivity(i);
        } catch (RuntimeException e) {
            Toast.makeText(a, "Der Browser lässt sich nicht starten", Toast.LENGTH_LONG).show();
        }
    }
}
