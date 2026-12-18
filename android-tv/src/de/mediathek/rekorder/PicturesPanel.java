package de.mediathek.rekorder;

import android.content.Intent;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Menü „Bilder“: Ordner und Bilder des Bilder-Ordners (SFTP) als Kacheln; OK auf ein Bild startet die Diashow. */
final class PicturesPanel extends Panel {
    private TileGrid g;
    private TextView crumb;
    private Button bShow;
    private String dir;
    private List<Pics.Entry> entries = new ArrayList<>();
    private final List<Integer> selStack = new ArrayList<>();
    private int gen;
    private String loadedFor = "";

    PicturesPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Bilder"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        crumb = Ui.line(a, 15, Ui.MUTED, false);
        crumb.setEllipsize(android.text.TextUtils.TruncateAt.START);
        top.addView(crumb, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        bShow = Ui.button(a, "▶ Diashow (alle Bilder hier)", this::slideAll);
        bShow.setTextSize(13);
        top.addView(bShow);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        g = new TileGrid(a, 196, 150);
        p.addView(g.grid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: Ordner öffnen / Bild als Diashow ab hier      Zurück: übergeordneter Ordner      "
                + "Diashow: OK Pause, ◄ ► Bild, ▼ Zeit      Ordner: Einstellungen → Bilder-Ordner", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() {
        String key = Prefs.configPics(a).display();
        if (!key.equals(loadedFor)) { // erstmals oder Ordner geändert
            loadedFor = key;
            selStack.clear();
            dir = null;
            open(Prefs.hasPics(a) ? Pics.root(a) : null, 0);
        }
    }

    @Override void resume() { if (a.current() == this) shown(); }

    @Override void focus() { if (g.tiles.isEmpty()) bShow.requestFocus(); else g.grid.requestFocus(); }

    private void open(String d, int sel) {
        final int my = ++gen;
        if (d == null) {
            List<TileGrid.Tile> l = new ArrayList<>();
            TileGrid.Tile t = new TileGrid.Tile("Bilder-Ordner einrichten …", "Einstellungen");
            t.res = R.drawable.ic_settings;
            t.click = () -> a.startActivity(new Intent(a, ConfigActivity.class).putExtra(ConfigActivity.DRIVE, 3));
            l.add(t);
            g.set(l);
            crumb.setText("Kein Bilder-Ordner eingestellt");
            bShow.setVisibility(View.GONE);
            status("");
            return;
        }
        dir = d;
        crumb.setText(d);
        bShow.setVisibility(View.VISIBLE);
        status("Lädt …");
        Pics.list(a, d, new Pics.Done<List<Pics.Entry>>() {
            @Override public void ok(List<Pics.Entry> r) {
                if (my != gen || !Ui.alive(a)) return;
                entries = r;
                show(sel);
            }

            @Override public void fail(String msg) {
                if (my != gen || !Ui.alive(a)) return;
                entries = new ArrayList<>();
                List<TileGrid.Tile> l = new ArrayList<>();
                TileGrid.Tile t = new TileGrid.Tile("↻ Erneut versuchen", "");
                t.click = () -> open(d, sel);
                l.add(t);
                TileGrid.Tile c = new TileGrid.Tile("Bilder-Ordner einrichten …", "Einstellungen");
                c.res = R.drawable.ic_settings;
                c.click = () -> a.startActivity(new Intent(a, ConfigActivity.class).putExtra(ConfigActivity.DRIVE, 3));
                l.add(c);
                g.set(l);
                status("Fehler: " + msg);
            }
        });
    }

    private void show(int sel) {
        List<TileGrid.Tile> l = new ArrayList<>();
        int folders = 0, images = 0;
        for (Pics.Entry e : entries) {
            TileGrid.Tile t = new TileGrid.Tile(e.name, "");
            if (e.dir) {
                folders++;
                t.res = R.drawable.ic_folder;
                t.click = () -> {
                    selStack.add(g.grid.getSelectedItemPosition());
                    open(e.path, 0);
                };
            } else {
                images++;
                t.textOnFail = false;
                t.custom = (img, fb) -> thumb(img, e);
                t.click = () -> slide(e);
            }
            l.add(t);
        }
        g.set(l);
        if (l.isEmpty()) {
            TileGrid.Tile t = new TileGrid.Tile("(leer)", "keine Bilder oder Ordner");
            l.add(t);
            g.set(l);
        }
        g.grid.setSelection(Math.max(0, Math.min(sel, l.size() - 1)));
        if (a.inContent()) g.grid.requestFocus();
        status((folders > 0 ? folders + " Ordner · " : "") + images + " Bilder");
    }

    private void thumb(ImageView img, Pics.Entry e) {
        img.setTag(R.id.img_url, e.path);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap b = Pics.cached(e);
        if (b != null) { img.setImageBitmap(b); return; }
        img.setImageDrawable(null);
        Pics.thumb(a, e, () -> e.path.equals(img.getTag(R.id.img_url)) && a.current() == this,
                new Pics.Done<Bitmap>() {
                    @Override public void ok(Bitmap v) { if (e.path.equals(img.getTag(R.id.img_url))) img.setImageBitmap(v); }
                });
    }

    /** Diashow mit den Bildern dieses Ordners, beginnend beim gewählten. */
    private void slide(Pics.Entry start) {
        List<Pics.Entry> imgs = new ArrayList<>();
        int s = 0;
        for (Pics.Entry e : entries) {
            if (e.dir) continue;
            if (e == start) s = imgs.size();
            imgs.add(e);
        }
        SlideActivity.pending = imgs;
        SlideActivity.pendingStart = s;
        a.startActivity(new Intent(a, SlideActivity.class));
    }

    /** Alle Bilder dieses Ordners samt Unterordnern, gemischt. */
    private void slideAll() {
        if (dir == null) return;
        status("Suche Bilder …");
        Pics.all(a, dir, new Pics.Done<List<Pics.Entry>>() {
            @Override public void ok(List<Pics.Entry> r) {
                status(r.size() + " Bilder");
                if (r.isEmpty()) { Ui.message(a, "Diashow", "Keine Bilder in " + dir); return; }
                SlideActivity.pending = r;
                SlideActivity.pendingStart = -1;
                a.startActivity(new Intent(a, SlideActivity.class));
            }

            @Override public void fail(String msg) { status("Fehler: " + msg); Ui.message(a, "Diashow", msg); }
        });
    }

    @Override boolean back() {
        if (dir == null || !Prefs.hasPics(a) || dir.equals(Pics.root(a))) return false;
        String up = dir.substring(0, Math.max(1, dir.lastIndexOf('/')));
        int sel = selStack.isEmpty() ? 0 : selStack.remove(selStack.size() - 1);
        open(up, sel);
        return true;
    }
}
