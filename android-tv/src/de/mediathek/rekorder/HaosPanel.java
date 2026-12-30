package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Haos;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.Store;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Menü „HAOS“: Geräte aus Home Assistant als Kacheln, OK schaltet ein oder aus. */
final class HaosPanel extends Panel {
    static final String URL = "haosUrl", TOKEN = "haosToken", DEFAULT_URL = "http://homeassistant.local:8123", FILE = "HAOS.txt";
    private static final String FAV = "haosFav", AREA = "haosArea", KIND = "haosKind";
    private static final String NO_AREA = "Ohne Raum", FAVS = "★ Favoriten";
    private static final long POLL = 5000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout frame;
    private View setup, list;
    private Button first, bArea, bKind;
    private TileGrid g;
    private TextView empty;
    private List<Haos.Entity> all = new ArrayList<>();
    private final List<Haos.Entity> shown = new ArrayList<>();
    /** Schaltet gerade (Kachel zeigt „…“). */
    private final Set<String> busy = new HashSet<>();
    private boolean active, loading, wantFocus, loaded;
    private int gen;
    private String areas = "", usedKey = "", signature = "";
    private long areasAt;
    private final Runnable poll = this::load;

    HaosPanel(HomeActivity a) { super(a); }

    @Override String title() { return "HAOS"; }

    static String url(Activity a) { return Prefs.sp(a).getString(URL, DEFAULT_URL); }

    static boolean ready(Activity a) { return !Prefs.key(a, TOKEN).isEmpty() && !Haos.normalize(url(a)).isEmpty(); }

    // ------------------------------------------------------------------ Aufbau

    @Override protected View create() {
        frame = new FrameLayout(a);
        LinearLayout s = Ui.col(a);
        s.addView(Ui.text(a, "Home Assistant verbinden", 20, Ui.TEXT, true), Ui.lp(a, -1, -2, 0, 0, 6, 0, 8));
        s.addView(Ui.text(a, HOWTO, 15, Ui.TEXT, false), Ui.lp(a, 640, -2, 0, 0, 0, 0, 14));
        first = Ui.button(a, "Token aus der Datei " + FILE + " laden", () -> fromFile(a, this::changed));
        s.addView(first, Ui.lp(a, 420, -2, 0, 4, 0, 0, 8));
        s.addView(Ui.button(a, "Token eingeben …", () -> askToken(a, this::changed)), Ui.lp(a, 420, -2, 0, 4, 0, 0, 8));
        s.addView(Ui.button(a, "Adresse ändern …", () -> askUrl(a, this::changed)), Ui.lp(a, 420, -2, 0, 4, 0, 0, 8));
        ScrollView sv = new ScrollView(a);
        sv.setFocusable(false);
        sv.addView(s);
        setup = sv;
        frame.addView(setup);

        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        bArea = Ui.button(a, "", this::pickArea);
        top.addView(bArea, Ui.lp(a, -2, -2, 0, 4, 2, 10, 0));
        bKind = Ui.button(a, "", this::pickKind);
        top.addView(bKind, Ui.lp(a, -2, -2, 0, 0, 2, 10, 0));
        Button re = Ui.button(a, "⟳ Neu laden", () -> { areasAt = 0; load(); });
        top.addView(re, Ui.lp(a, -2, -2, 0, 0, 2, 0, 0));
        re.setNextFocusRightId(View.generateViewId());
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));
        FrameLayout mid = new FrameLayout(a);
        g = new TileGrid(a, 166, 103);
        mid.addView(g.grid, new FrameLayout.LayoutParams(-1, -1));
        empty = Ui.text(a, "", 16, Ui.MUTED, false);
        empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 12), 0, 0);
        mid.addView(empty, new FrameLayout.LayoutParams(-1, -2));
        p.addView(mid, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: ein/aus      OK lang: Favorit, Helligkeit …      ▲ am oberen Rand: Raum und Geräteart", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        list = p;
        frame.addView(list);
        mode();
        return frame;
    }

    private void mode() {
        boolean r = ready(a);
        setup.setVisibility(r ? View.GONE : View.VISIBLE);
        list.setVisibility(r ? View.VISIBLE : View.GONE);
        if (!r) status(url(a));
        filterText();
    }

    /** Zugang geändert. */
    private void changed() {
        if (!created() || a.isDestroyed()) return;
        boolean had = a.inContent() && visible();
        gen++;
        loading = false;
        loaded = false;
        areasAt = 0;
        areas = "";
        all = new ArrayList<>();
        busy.clear();
        show();
        mode();
        if (had) focus();
        if (active) load();
    }

    @Override void shown() {
        active = true;
        String k = url(a) + "\n" + Prefs.sp(a).getString(TOKEN, "");
        if (!k.equals(usedKey)) { usedKey = k; changed(); } else load();
    }

    @Override void resume() { shown(); }

    @Override void hidden() {
        active = false;
        wantFocus = false;
        h.removeCallbacks(poll);
    }

    @Override void pause() { hidden(); }

    @Override void focus() {
        if (!ready(a)) { first.requestFocus(); return; }
        if (!shown.isEmpty()) { wantFocus = !g.grid.requestFocus(); return; }
        wantFocus = !loaded;
        bArea.requestFocus();
    }

    // ------------------------------------------------------------------ Laden

    private void load() {
        h.removeCallbacks(poll);
        if (!active || loading || !ready(a)) return;
        loading = true;
        if (!loaded) status("Lade Geräte …");
        final int my = gen;
        final Haos ha = new Haos(url(a), Prefs.key(a, TOKEN));
        final boolean withAreas = System.currentTimeMillis() - areasAt > 10 * 60_000;
        final String old = areas;
        new Thread(() -> {
            List<Haos.Entity> l = null;
            String ar = old, err = null;
            try {
                l = ha.load();
                if (withAreas) try { ar = ha.areas(); } catch (Exception e) { /* kein Administrator: ohne Räume */ }
                Haos.applyAreas(l, ar);
            } catch (Exception e) { err = Sftp.explain(e); }
            final List<Haos.Entity> r = l;
            final String error = err, ars = ar;
            a.runOnUiThread(() -> {
                if (my != gen || a.isDestroyed()) return;
                loading = false;
                if (active) h.postDelayed(poll, error == null ? POLL : 3 * POLL);
                if (error != null) {
                    status("⚠ " + error);
                    if (all.isEmpty()) { empty.setText(error); empty.setVisibility(View.VISIBLE); }
                    return;
                }
                if (withAreas) { areas = ars; areasAt = System.currentTimeMillis(); }
                loaded = true;
                all = r;
                show();
            });
        }, "haos").start();
    }

    // ------------------------------------------------------------------ Anzeige

    private Set<String> favs() { return Prefs.sp(a).getStringSet(FAV, Collections.emptySet()); }

    private String area() { return Prefs.sp(a).getString(AREA, ""); }

    private String kind() { return Prefs.sp(a).getString(KIND, ""); }

    private void filterText() {
        bArea.setText((area().isEmpty() ? "Alle Räume" : area()) + " ▾");
        int i = Haos.DOMAINS.indexOf(kind());
        bKind.setText((i < 0 ? "Alle Geräte" : Haos.DOMAIN_NAMES.get(i)) + " ▾");
    }

    private void show() {
        Set<String> fav = favs();
        String ar = area(), kind = kind();
        List<Haos.Entity> l = new ArrayList<>();
        for (Haos.Entity e : all) {
            boolean f = fav.contains(e.id);
            if (e.hidden && !f) continue; // in Home Assistant ausgeblendet
            if (!kind.isEmpty() && !e.domain().equals(kind)) continue;
            if (ar.equals(FAVS) ? !f : ar.equals(NO_AREA) ? !e.area.isEmpty() : !ar.isEmpty() && !e.area.equals(ar)) continue;
            l.add(e);
        }
        Collator c = Collator.getInstance(Locale.GERMAN);
        l.sort((x, y) -> {
            int d = Boolean.compare(fav.contains(y.id), fav.contains(x.id));
            if (d == 0) d = Boolean.compare(x.area.isEmpty(), y.area.isEmpty());
            if (d == 0) d = c.compare(x.area, y.area);
            if (d == 0) d = c.compare(x.name, y.name);
            return d != 0 ? d : x.id.compareTo(y.id);
        });
        StringBuilder sig = new StringBuilder();
        int on = 0;
        for (Haos.Entity e : l) {
            if (e.on() && !e.trigger()) on++;
            sig.append(e.id).append('|').append(e.name).append('|').append(e.stateText()).append('|').append(e.area).append(fav.contains(e.id)).append(busy.contains(e.id)).append('\n');
        }
        if (loaded) status(l.size() + " Geräte, " + on + " an");
        empty.setText(!loaded ? "Lade Geräte …" : all.isEmpty() ? "Home Assistant meldet keine schaltbaren Geräte." : "Hier gibt es keine Geräte. Oben Raum oder Geräteart ändern.");
        empty.setVisibility(l.isEmpty() ? View.VISIBLE : View.GONE);
        if (sig.toString().equals(signature)) { shown.clear(); shown.addAll(l); return; }
        signature = sig.toString();
        // Auswahl bleibt auf demselben Gerät, auch wenn sich die Reihenfolge ändert
        int pos = g.grid.getSelectedItemPosition();
        String sel = pos >= 0 && pos < shown.size() ? shown.get(pos).id : null;
        boolean focused = g.grid.hasFocus();
        shown.clear();
        shown.addAll(l);
        List<TileGrid.Tile> t = new ArrayList<>();
        int now = -1;
        for (Haos.Entity e : l) {
            if (e.id.equals(sel)) now = t.size();
            t.add(tile(e, fav.contains(e.id)));
        }
        g.set(t);
        if (now >= 0 && now != pos) g.grid.setSelection(now);
        if (l.isEmpty() && focused) bArea.requestFocus();
        else if (wantFocus && !l.isEmpty() && visible()) g.grid.post(this::focus);
    }

    private TileGrid.Tile tile(Haos.Entity e, boolean fav) {
        String st = busy.contains(e.id) ? "…" : e.stateText();
        TileGrid.Tile t = new TileGrid.Tile((fav ? "★ " : "") + e.name, st + (e.area.isEmpty() ? "" : "  ·  " + e.area));
        boolean on = e.on();
        int icon = e.trigger() ? R.drawable.ic_play : on ? R.drawable.ic_toggle_on : R.drawable.ic_toggle_off;
        t.custom = (img, fallback) -> {
            img.setImageResource(icon);
            // Zustand steckt in Form und Text; die Farbe hilft nur zusätzlich
            img.setColorFilter(!e.available() ? 0xFF6B7885 : e.trigger() || !on ? Ui.TEXT : Ui.OK);
        };
        t.click = () -> press(e.id);
        t.longClick = () -> menu(e.id);
        return t;
    }

    private Haos.Entity find(String id) {
        for (Haos.Entity e : all) if (e.id.equals(id)) return e;
        return null;
    }

    // ------------------------------------------------------------------ Schalten

    private interface Call { void run(Haos ha) throws Exception; }

    private void press(String id) {
        Haos.Entity e = find(id);
        if (e == null || busy.contains(id)) return;
        if (!e.available()) { Toast.makeText(a, e.name + " ist nicht erreichbar", Toast.LENGTH_SHORT).show(); return; }
        boolean on = e.trigger() || !e.on();
        call(e, ha -> ha.set(e, on));
    }

    private void call(Haos.Entity e, Call c) {
        busy.add(e.id);
        show();
        final int my = gen;
        final Haos ha = new Haos(url(a), Prefs.key(a, TOKEN));
        new Thread(() -> {
            String err = null;
            try {
                c.run(ha);
                Thread.sleep(400); // das Gerät meldet seinen neuen Zustand etwas später
            } catch (Exception x) { err = Sftp.explain(x); }
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || a.isDestroyed()) return;
                busy.remove(e.id);
                show();
                if (error != null) Toast.makeText(a, e.name + ": " + error, Toast.LENGTH_LONG).show();
                else if (e.trigger()) Toast.makeText(a, e.name + ": ausgelöst", Toast.LENGTH_SHORT).show();
                load();
                h.removeCallbacks(poll);
                if (active) h.postDelayed(poll, 1500); // träge Geräte
            });
        }, "haos-set").start();
    }

    private void menu(String id) {
        Haos.Entity e = find(id);
        if (e == null) return;
        boolean fav = favs().contains(id);
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        t.add(fav ? "★ Aus Favoriten entfernen" : "★ Zu Favoriten (steht dann vorn)");
        r.add(() -> {
            Set<String> n = new HashSet<>(favs());
            if (!n.remove(id)) n.add(id);
            Prefs.sp(a).edit().putStringSet(FAV, n).apply();
            show();
        });
        if (e.available()) {
            if (e.trigger()) { t.add("Auslösen"); r.add(() -> press(id)); }
            else {
                boolean cover = e.domain().equals("cover");
                t.add(cover ? "Öffnen" : "Einschalten"); r.add(() -> call(e, ha -> ha.set(e, true)));
                t.add(cover ? "Schließen" : "Ausschalten"); r.add(() -> call(e, ha -> ha.set(e, false)));
                if (cover) { t.add("Stopp"); r.add(() -> call(e, ha -> ha.stopCover(e))); }
            }
            if (e.dimmable) for (int p : new int[]{10, 25, 50, 75, 100}) { t.add("Helligkeit " + p + " %"); r.add(() -> call(e, ha -> ha.brightness(e, p))); }
        }
        Ui.menu(a, e.name + "  (" + e.id + ")", t.toArray(new String[0]), i -> r.get(i).run());
    }

    // ------------------------------------------------------------------ Filter

    private void pickArea() {
        List<String> l = new ArrayList<>();
        l.add("Alle Räume");
        l.add(FAVS);
        TreeSet<String> s = new TreeSet<>(Collator.getInstance(Locale.GERMAN));
        boolean none = false;
        for (Haos.Entity e : all) if (!e.area.isEmpty()) s.add(e.area); else none = true;
        l.addAll(s);
        if (none && !s.isEmpty()) l.add(NO_AREA);
        Ui.choose(a, "Raum", l.toArray(new String[0]), Math.max(0, l.indexOf(area())), i -> filter(AREA, i == 0 ? "" : l.get(i)));
    }

    private void pickKind() {
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        ids.add("");
        names.add("Alle Geräte");
        for (int i = 0; i < Haos.DOMAINS.size(); i++) {
            int n = 0;
            for (Haos.Entity e : all) if (e.domain().equals(Haos.DOMAINS.get(i)) && !e.hidden) n++;
            if (n == 0) continue;
            ids.add(Haos.DOMAINS.get(i));
            names.add(Haos.DOMAIN_NAMES.get(i) + " (" + n + ")");
        }
        Ui.choose(a, "Geräteart", names.toArray(new String[0]), Math.max(0, ids.indexOf(kind())), i -> filter(KIND, ids.get(i)));
    }

    private void filter(String key, String v) {
        Prefs.sp(a).edit().putString(key, v).apply();
        filterText();
        show();
    }

    @Override boolean key(int k, KeyEvent e) {
        if (!ready(a) || !g.grid.hasFocus() || k != KeyEvent.KEYCODE_CHANNEL_UP && k != KeyEvent.KEYCODE_CHANNEL_DOWN) return false;
        int cols = Math.max(1, g.grid.getNumColumns()), n = g.tiles.size(), p = g.grid.getSelectedItemPosition() + (k == KeyEvent.KEYCODE_CHANNEL_UP ? -3 : 3) * cols;
        if (n > 0) g.grid.setSelection(Math.max(0, Math.min(n - 1, p)));
        return true;
    }

    // ------------------------------------------------------------------ Zugang einrichten (auch aus den Einstellungen)

    private static final String HOWTO = "Die App schaltet die Geräte über die REST-Schnittstelle von Home Assistant. Dafür braucht sie einmalig einen Zugangsschlüssel (Token). Am PC:\n\n"
            + "1. Home Assistant öffnen und unten links auf den eigenen Namen klicken (Profil)\n"
            + "2. Reiter „Sicherheit“, ganz unten „Langlebige Zugangstoken“ → „Token erstellen“, Name z. B. Mediathek\n"
            + "3. Den Token kopieren (er wird nur einmal angezeigt) und in eine Textdatei " + FILE + " im Ordner config auf dem Netzlaufwerk einfügen:\n"
            + "       Adresse=" + DEFAULT_URL + "\n       Token=eyJhbGciOi…\n"
            + "4. Hier „Token aus der Datei laden“ wählen\n\n"
            + "Der Token wird nur verschlüsselt auf diesem Gerät gespeichert.";

    /** Menü aus den Einstellungen. */
    static void settings(Activity a, Runnable done) {
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        t.add("Adresse: " + url(a) + " …"); r.add(() -> askUrl(a, done));
        t.add("Token aus der Datei " + FILE + " laden (Ordner config)"); r.add(() -> fromFile(a, done));
        t.add("Token eingeben …"); r.add(() -> askToken(a, done));
        if (ready(a)) {
            t.add("Verbindung testen"); r.add(() -> check(a, url(a), Prefs.key(a, TOKEN), false, done, null));
            t.add("Token von diesem Gerät entfernen"); r.add(() -> { Prefs.sp(a).edit().remove(TOKEN).apply(); done.run(); });
        }
        t.add("Anleitung"); r.add(() -> Ui.message(a, "Home Assistant verbinden", HOWTO));
        Ui.menu(a, "Home Assistant (HAOS)", t.toArray(new String[0]), i -> r.get(i).run());
    }

    private static void askUrl(Activity a, Runnable done) {
        input(a, "Adresse von Home Assistant (oder eines Proxys davor)", DEFAULT_URL, url(a), s -> {
            String u = Haos.normalize(s);
            if (u.isEmpty()) { Ui.message(a, "Ungültige Adresse", "Beispiel: " + DEFAULT_URL); return; }
            String tok = Prefs.key(a, TOKEN);
            if (tok.isEmpty()) {
                Prefs.sp(a).edit().putString(URL, u).apply();
                done.run();
            } else check(a, u, tok, true, done, null);
        });
    }

    private static void askToken(Activity a, Runnable done) {
        input(a, "Token von Home Assistant", "eyJ… (über 180 Zeichen, am besten über die Google-TV-App einfügen)", "", s -> check(a, url(a), s.replaceAll("\\s+", ""), true, done, null));
    }

    private static void input(Activity a, String title, String hint, String value, java.util.function.Consumer<String> ok) {
        EditText e = Ui.edit(a, hint, android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        e.setText(value);
        e.setSelection(e.length());
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 10), Ui.dp(a, 20), 0);
        box.addView(e);
        e.setNextFocusDownId(android.R.id.button1); // ▼ auf „Prüfen und speichern“ statt „Abbrechen“
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(box).setPositiveButton("Prüfen und speichern", (x, w) -> {
            Ui.hideKeyboard(e);
            String s = e.getText().toString().trim();
            if (!s.isEmpty()) ok.accept(s);
        }).setNegativeButton("Abbrechen", null).create();
        d.show();
        e.requestFocus();
    }

    /** Erst prüfen, dann speichern. */
    private static void check(Activity a, String url, String token, boolean save, Runnable done, Runnable then) {
        Toast.makeText(a, "Home Assistant wird geprüft …", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String name = null, err = null;
            try { name = new Haos(url, token).test(); } catch (Exception e) { err = Sftp.explain(e); }
            final String n = name, error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) { Ui.message(a, save ? "Nicht gespeichert" : "Verbindung fehlgeschlagen", error); return; }
                if (save) {
                    Prefs.sp(a).edit().putString(URL, Haos.normalize(url)).apply();
                    Prefs.saveKey(a, TOKEN, token);
                }
                Toast.makeText(a, "Verbunden mit " + n, Toast.LENGTH_LONG).show();
                done.run();
                if (then != null) then.run();
            });
        }, "haos-test").start();
    }

    private static void fromFile(Activity a, Runnable done) {
        if (!Prefs.targetReady(a)) { Ui.message(a, "Netzlaufwerk fehlt", "Die Datei " + FILE + " gehört in den Ordner config auf dem Netzlaufwerk. Bitte zuerst das Netzlaufwerk einrichten."); return; }
        Toast.makeText(a, FILE + " wird gelesen …", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String[] r = null;
            String err = null;
            try (Store s = Prefs.configStore(a).open()) {
                if (s.size(FILE) < 0) err = "Im Ordner " + s.where() + " gibt es keine Datei " + FILE + ".";
                else try (InputStream in = s.read(FILE, 0)) { r = Haos.parseFile(new String(Http.readAll(in, 1 << 16), StandardCharsets.UTF_8)); }
                if (r != null && r[1].isEmpty()) err = "In " + FILE + " steht kein Token. Erwartet wird eine Zeile\nToken=eyJ…";
            } catch (Exception e) { err = Sftp.explain(e); }
            final String[] v = r;
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                if (error != null) { Ui.message(a, "Token nicht geladen", error); return; }
                check(a, v[0].isEmpty() ? url(a) : v[0], v[1], true, done, () -> Ui.confirm(a, "Datei " + FILE + " löschen?",
                        "Der Token ist jetzt verschlüsselt auf diesem Gerät gespeichert. In der Datei steht er lesbar für jeden mit Zugang zum Netzlaufwerk.\n\nFür weitere Geräte die Datei noch behalten und erst danach löschen.",
                        "Löschen", () -> delete(a)));
            });
        }, "haos-file").start();
    }

    private static void delete(Activity a) {
        new Thread(() -> {
            String m = FILE + " gelöscht";
            try (Store s = Prefs.configStore(a).open()) { s.delete(FILE); } catch (Exception e) { m = "Nicht gelöscht: " + Sftp.explain(e); }
            final String t = m;
            a.runOnUiThread(() -> { if (Ui.alive(a)) Toast.makeText(a, t, Toast.LENGTH_LONG).show(); });
        }, "haos-del").start();
    }
}
