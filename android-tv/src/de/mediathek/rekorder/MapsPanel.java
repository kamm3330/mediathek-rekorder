package de.mediathek.rekorder;

import android.app.AlertDialog;
import android.app.Dialog;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Autobahn;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Route;
import de.mediathek.rekorder.core.Sftp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.Locale;

/** MAPS: Karte (vier Kartenarten) mit Adress-Suche (Nominatim), eigenem Standort und Routenplanung (OSRM). */
final class MapsPanel extends Panel {
    private static final String NOMINATIM = "https://nominatim.openstreetmap.org/";
    private MapView map;
    private Button place;
    /** Gefundener Ort. */
    private String found = "";
    private double fLat, fLon;
    private String home = "";
    private long lastAsk;
    private Button kind;
    /** Start und Ziel der Route; null = noch nicht gewählt. */
    private Spot from, to;
    private Route route;
    private boolean routing;

    private static final class Spot {
        final String name;
        final double lat, lon;
        Spot(String name, double lat, double lon) { this.name = name; this.lat = lat; this.lon = lon; }
    }

    MapsPanel(HomeActivity a) { super(a); }

    @Override String title() { return "MAPS"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        place = button("", () -> Ui.menu(a, "Standort: " + SkyPlace.name(a), new String[]{"Zum Standort", "Standort ändern …", "Kartenmitte als Standort"}, i -> {
            if (i == 0) toHome();
            else if (i == 1) SkyPlace.ask(a, this::toHome);
            else { SkyPlace.save(a, "Eigener Standort", map.lat, map.lon); toHome(); }
        }));
        place.setMaxWidth(Ui.dp(a, 170));
        kind = button("", this::layers);
        Button find = button("Suchen", this::ask), plan = button("Route", this::plan), print = button("Drucken", this::print), out = button("−", () -> map.zoom(-1)), in = button("+", () -> map.zoom(1));
        for (Button b : new Button[]{place, find, kind, plan, print, out, in}) top.addView(b, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        top.addView(new View(a), Ui.lp(a, 0, 1, 1, 0, 0, 0, 0));
        View full = FullText.button(a, () -> fullscreen(a, map));
        top.addView(full, Ui.lp(a, 48, 34, 0, 0, 0, 0, 0));
        Ui.trapEnds(place, full);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));
        map = new MapView(a);
        map.onMove = () -> status(String.format(Locale.GERMAN, "%.4f° N  %.4f° O · Zoom %d", map.lat, map.lon, map.zoom));
        applyLayer();
        map.overlay = (c, m) -> {
            if (route != null) drawRoute(c, m);
            if (found.isEmpty()) return;
            android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            float x = m.x(fLon), y = m.y(fLat), d = Ui.dp(a, 1);
            q.setColor(0xFFD32F2F);
            android.graphics.Path t = new android.graphics.Path();
            t.moveTo(x, y);
            t.lineTo(x - 8 * d, y - 18 * d);
            t.lineTo(x + 8 * d, y - 18 * d);
            t.close();
            c.drawPath(t, q);
            c.drawCircle(x, y - 22 * d, 10 * d, q);
            q.setColor(0xFFFFFFFF);
            c.drawCircle(x, y - 22 * d, 4 * d, q);
        };
        map.setOnClickListener(v -> where());
        FrameLayout f = new FrameLayout(a);
        f.addView(map, new FrameLayout.LayoutParams(-1, -1));
        p.addView(f, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "◄ ► ▲▼: verschieben      Kanal ▲▼: Zoom      OK: Was ist in der Bildmitte?      Zurück: Knöpfe / Leiste", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        toHome();
        return p;
    }

    private Button button(String t, Runnable r) { return small(a, t, r); }

    // ------------------------------------------------------------------ Kartenart, Drucken

    private void applyLayer() {
        map.layer = Tiles.layer(a);
        kind.setText(map.layer.name + " ▾");
        map.invalidate();
    }

    private void layers() {
        int cur = Math.max(0, java.util.Arrays.asList(Tiles.NAMES).indexOf(map.layer.name));
        boolean key = !Prefs.key(a, "thunderforestKey").isEmpty();
        String[] t = {"Standard  (openstreetmap.de)", "CyclOSM  (Fahrrad, Höhenlinien)", "Radfahrerkarte  (" + (key ? "OpenCycleMap" : "Standard mit Radrouten") + ")",
                "Verkehrskarte  (" + (key ? "Thunderforest Transport" : "Bus und Bahn, memomaps") + ")", key ? "Thunderforest-Schlüssel ändern oder löschen …" : "Originale von openstreetmap.org: Thunderforest-Schlüssel …"};
        Ui.menu(a, "Kartenart", t, cur, i -> {
            if (i == 4) { thunderforest(key); return; }
            Prefs.sp(a).edit().putString("mapLayer", Tiles.IDS[i]).apply();
            applyLayer();
        });
    }

    private void thunderforest(boolean have) {
        Runnable enter = () -> TilesPanel.ask(a, "Thunderforest-Schlüssel (API Key)", "32 Zeichen, kostenlos bei thunderforest.com", "Speichern", k -> {
            if (!k.matches("[0-9A-Za-z]{16,64}")) { Ui.message(a, "Nicht gespeichert", "Das sieht nicht wie ein Schlüssel aus (nur Buchstaben und Ziffern)."); return; }
            Prefs.saveKey(a, "thunderforestKey", k);
            applyLayer();
        });
        if (have) {
            Ui.menu(a, "Thunderforest-Schlüssel", new String[]{"Neuen Schlüssel eingeben …", "Schlüssel löschen", "Abbrechen"}, i -> {
                if (i == 0) enter.run();
                else if (i == 1) { Prefs.saveKey(a, "thunderforestKey", ""); applyLayer(); }
            });
            return;
        }
        Ui.show(new AlertDialog.Builder(a).setTitle("Radfahrer- und Verkehrskarte im Original").setMessage("Auf openstreetmap.org kommen diese beiden Karten von Thunderforest. "
                + "In Apps verlangt der Anbieter dafür einen eigenen, für private Nutzung kostenlosen Schlüssel (thunderforest.com › Sign Up).\n\nOhne Schlüssel zeigt die App freie Karten gleicher Art: "
                + "die Standardkarte mit ausgeschilderten Radrouten bzw. die ÖPNV-Karte von memomaps.").setPositiveButton("Schlüssel eingeben …", (x, w) -> enter.run()).setNegativeButton("Schließen", null));
    }

    private boolean preparing;

    /** Kurz warten, bis alle Kartenteile da sind (höchstens 10 s), sonst wären graue Flächen auf dem Papier. */
    private void print() {
        if (preparing) return;
        preparing = true;
        if (map.loading) status("Karte wird noch geladen …");
        print(20);
    }

    private void print(int tries) {
        if (map.loading && tries > 0 && map.isShown()) { map.postDelayed(() -> print(tries - 1), 500); return; }
        preparing = false;
        map.onMove.run();
        printNow();
    }

    /** Kartenausschnitt auf einer Seite, dahinter die Wegbeschreibung. */
    private void printNow() {
        android.graphics.Bitmap b = map.picture();
        if (b != null) Printing.document(a, route != null ? "Route " + from.name + " – " + to.name : "Karte", route == null ? "" : route.directions(from.name, to.name), b, null, null);
    }

    // ------------------------------------------------------------------ Route

    private Spot home() { return new Spot(SkyPlace.name(a), SkyPlace.lat(a), SkyPlace.lon(a)); }

    private Spot search() { return found.isEmpty() ? null : new Spot(shortName(found), fLat, fLon); }

    /** „Straße 5, Ortsteil, Ort, Kreis, Land …“ kürzen. */
    private static String shortName(String s) {
        String[] p = s.split(", ");
        return p.length <= 3 ? s : p[0] + ", " + p[1] + ", " + p[2];
    }

    private int mode() { return Math.max(0, Math.min(2, Prefs.sp(a).getInt("routeMode", 0))); }

    private void plan() { plan(0); }

    private void plan(int sel) {
        if (from == null) from = home();
        if (to == null) to = search();
        java.util.List<String> t = new java.util.ArrayList<>();
        java.util.List<Runnable> r = new java.util.ArrayList<>();
        t.add("Von:  " + from.name);
        r.add(() -> pick("Start", s -> { from = s; changed(1); }));
        t.add("Nach:  " + (to == null ? "Ziel wählen …" : to.name));
        r.add(() -> pick("Ziel", s -> { to = s; changed(3); }));
        t.add("Mit:  " + Route.NAMES[mode()]);
        r.add(() -> Ui.choose(a, "Womit?", new String[]{"Auto", "Fahrrad", "zu Fuß"}, mode(), i -> {
            Prefs.sp(a).edit().putInt("routeMode", i).apply();
            changed(3);
        }));
        t.add("▶ Route berechnen");
        r.add(this::compute);
        if (route != null) {
            t.add("Wegbeschreibung (" + Route.distance(route.meters) + ", " + Route.time(route.seconds) + ")");
            r.add(() -> FullText.show(a, "Route " + from.name + " – " + to.name, route.directions(from.name, to.name), null));
        }
        if (to != null) {
            t.add("Start und Ziel tauschen");
            r.add(() -> { Spot x = from; from = to; to = x; changed(3); });
        }
        if (route != null || to != null) {
            t.add("Route löschen");
            r.add(() -> { from = to = null; route = null; found = ""; map.moved(); });
        }
        Ui.menu(a, "Route planen", t.toArray(new String[0]), sel, i -> r.get(i).run());
    }

    /** Angaben geändert: alte Route passt nicht mehr. */
    private void changed(int sel) {
        route = null;
        map.moved();
        plan(sel);
    }

    private void pick(String what, java.util.function.Consumer<Spot> done) {
        Spot s = search();
        java.util.List<String> t = new java.util.ArrayList<>(java.util.Arrays.asList("Adresse oder Ort eingeben …", "Standort (" + SkyPlace.name(a) + ")", "Kartenmitte"));
        if (s != null) t.add("Gefundener Ort (" + s.name + ")");
        Ui.menu(a, what, t.toArray(new String[0]), i -> {
            if (i == 0) ask(what, o -> done.accept(new Spot(shortName(o.optString("display_name")), o.optDouble("lat"), o.optDouble("lon"))));
            else done.accept(i == 1 ? home() : i == 2 ? new Spot(String.format(Locale.GERMAN, "%.4f° N, %.4f° O", map.lat, map.lon), map.lat, map.lon) : s);
        });
    }

    private void compute() {
        if (to == null) { pick("Ziel", s -> { to = s; compute(); }); return; }
        if (routing) return;
        routing = true;
        Spot f = from, z = to;
        int m = mode();
        status("Route wird berechnet …");
        new Thread(() -> {
            Route r = null;
            String err = null;
            try { r = Route.load(m, f.lat, f.lon, z.lat, z.lon); } catch (Exception e) { err = Sftp.explain(e); }
            final Route got = r;
            final String error = err;
            a.runOnUiThread(() -> {
                routing = false;
                if (!Ui.alive(a)) return;
                map.moved();
                if (error != null) { Ui.message(a, "Keine Route", error); return; }
                if (f != from || z != to) return; // inzwischen geändert
                route = got;
                fit();
                map.requestFocus();
            });
        }, "route").start();
    }

    /** Ausschnitt so wählen, dass die ganze Route zu sehen ist. */
    private void fit() {
        double[] l = route.line;
        if (l.length < 4) return;
        double a0 = 90, a1 = -90, o0 = 180, o1 = -180;
        for (int i = 0; i + 1 < l.length; i += 2) {
            a0 = Math.min(a0, l[i]); a1 = Math.max(a1, l[i]);
            o0 = Math.min(o0, l[i + 1]); o1 = Math.max(o1, l[i + 1]);
        }
        map.lat = (a0 + a1) / 2;
        double ns = Autobahn.km(a0, o0, a1, o0) / 2, ew = Autobahn.km(map.lat, o0, map.lat, o1) / 2;
        // Karte ist breiter als hoch
        map.show(map.lat, (o0 + o1) / 2, map.zoomFor(Math.max(.2, Math.max(ns, ew * map.getHeight() / Math.max(1, map.getWidth())) * 1.12)));
    }

    private void drawRoute(android.graphics.Canvas c, MapView m) {
        double[] l = route.line;
        float d = Ui.dp(a, 1), w = m.getWidth(), h = m.getHeight(), lx = 0, ly = 0;
        android.graphics.Path q = new android.graphics.Path();
        for (int i = 0; i + 1 < l.length; i += 2) {
            float x = m.x(l[i + 1]), y = m.y(l[i]);
            boolean last = i + 3 >= l.length;
            if (i == 0) q.moveTo(x, y);
            else if (last || Math.abs(x - lx) + Math.abs(y - ly) >= 2 * d) {
                // Stücke ganz außerhalb des Bildes nicht zeichnen
                if (Math.max(x, lx) < 0 || Math.min(x, lx) > w || Math.max(y, ly) < 0 || Math.min(y, ly) > h) q.moveTo(x, y); else q.lineTo(x, y);
            } else continue;
            lx = x;
            ly = y;
        }
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setStyle(android.graphics.Paint.Style.STROKE);
        p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        p.setColor(0xCCFFFFFF);
        p.setStrokeWidth(8 * d);
        c.drawPath(q, p);
        p.setColor(0xE61565C0);
        p.setStrokeWidth(5 * d);
        c.drawPath(q, p);
        p.setStyle(android.graphics.Paint.Style.FILL);
        for (int i = 0; i < 2 && l.length >= 2; i++) {
            float x = m.x(l[i == 0 ? 1 : l.length - 1]), y = m.y(l[i == 0 ? 0 : l.length - 2]);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, 9 * d, p);
            p.setColor(i == 0 ? 0xFF2E7D32 : 0xFFD32F2F);
            c.drawCircle(x, y, 6.5f * d, p);
        }
        p.setTextSize(15 * d);
        p.setFakeBoldText(true);
        String t = route.summary();
        float tw = p.measureText(t);
        p.setColor(0xE6FFFFFF);
        c.drawRoundRect(w - tw - 26 * d, 10 * d, w - 10 * d, 38 * d, 5 * d, 5 * d, p);
        p.setColor(0xFF202020);
        c.drawText(t, w - tw - 18 * d, 29 * d, p);
        p.setFakeBoldText(false);
    }

    static Button small(HomeActivity a, String t, Runnable r) {
        Button b = Ui.button(a, t, r);
        b.setTextSize(13);
        b.setMinHeight(Ui.dp(a, 34));
        b.setMinimumHeight(Ui.dp(a, 34));
        b.setPadding(Ui.dp(a, 11), 0, Ui.dp(a, 11), 0);
        return b;
    }

    private void homeMark() {
        home = SkyPlace.lat(a) + "," + SkyPlace.lon(a);
        place.setText("⌖ " + SkyPlace.name(a));
        map.homeLat = SkyPlace.lat(a);
        map.homeLon = SkyPlace.lon(a);
        map.invalidate();
    }

    private void toHome() {
        homeMark();
        map.show(map.homeLat, map.homeLon, 13);
    }

    @Override void shown() {
        if (!home.equals(SkyPlace.lat(a) + "," + SkyPlace.lon(a))) toHome(); // in SKY, CAR oder den Einstellungen geändert
        applyLayer();
        map.moved();
    }

    @Override void resume() { shown(); }

    @Override void focus() { map.requestFocus(); }

    @Override boolean back() {
        if (!map.hasFocus()) return false;
        place.requestFocus();
        return true;
    }

    /** Karte vorübergehend in ein Vollbild umhängen. */
    static void fullscreen(HomeActivity a, MapView map) {
        FrameLayout parent = (FrameLayout) map.getParent();
        parent.removeView(map);
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout f = new FrameLayout(a);
        f.addView(map, new FrameLayout.LayoutParams(-1, -1));
        d.setContentView(f);
        d.setOnDismissListener(x -> {
            f.removeView(map);
            parent.addView(map, new FrameLayout.LayoutParams(-1, -1));
            map.requestFocus();
        });
        d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        d.show();
        map.requestFocus();
    }

    // ------------------------------------------------------------------ Suche (Nominatim: höchstens eine Anfrage je Sekunde)

    private boolean tooFast() {
        long n = android.os.SystemClock.elapsedRealtime();
        if (n - lastAsk < 1500) return true;
        lastAsk = n;
        return false;
    }

    private void ask() { ask("Ort oder Adresse suchen", this::goTo); }

    private void ask(String title, java.util.function.Consumer<JSONObject> done) {
        EditText e = Ui.edit(a, "z. B. Kassel Wilhelmshöhe oder Straße, Ort", InputType.TYPE_CLASS_TEXT);
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(e);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(box).setPositiveButton("Suchen", (x, w) -> search(e.getText().toString().trim(), done))
                .setNegativeButton("Abbrechen", null).create();
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setOnEditorActionListener((x, act, ev) -> {
            if (ev != null && ev.getAction() != KeyEvent.ACTION_DOWN) return true;
            d.dismiss();
            search(e.getText().toString().trim(), done);
            return true;
        });
        d.show();
        e.requestFocus();
    }

    private void search(String q, java.util.function.Consumer<JSONObject> done) {
        if (q.isEmpty() || tooFast()) return;
        status("Suche „" + q + "“ …");
        new Thread(() -> {
            JSONArray r = null;
            String err = null;
            try {
                r = new JSONArray(Http.getText(NOMINATIM + "search?format=jsonv2&limit=10&accept-language=de&q=" + URLEncoder.encode(q, "UTF-8"))[1]);
            } catch (Exception e) { err = Sftp.explain(e); }
            final JSONArray l = r;
            final String error = err;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                map.moved();
                if (error != null) { Ui.message(a, "Suche nicht möglich", error); return; }
                if (l.length() == 0) { Ui.message(a, "Nichts gefunden", "„" + q + "“ wurde nicht gefunden."); return; }
                if (l.length() == 1) { done.accept(l.optJSONObject(0)); return; }
                String[] t = new String[l.length()];
                for (int i = 0; i < t.length; i++) t[i] = l.optJSONObject(i).optString("display_name");
                Ui.menu(a, "Welcher Ort?", t, i -> done.accept(l.optJSONObject(i)));
            });
        }, "karte-suche").start();
    }

    private void goTo(JSONObject o) {
        found = o.optString("display_name");
        fLat = o.optDouble("lat");
        fLon = o.optDouble("lon");
        int z = 16;
        JSONArray b = o.optJSONArray("boundingbox");
        map.lat = fLat;
        if (b != null && b.length() == 4) {
            double km = Autobahn.km(b.optDouble(0), b.optDouble(2), b.optDouble(1), b.optDouble(3)) / 2;
            z = map.zoomFor(Math.max(.25, km));
        }
        map.show(fLat, fLon, z);
        map.requestFocus();
    }

    private void where() {
        if (tooFast()) return;
        double la = map.lat, lo = map.lon;
        int z = Math.min(18, map.zoom + 1);
        status("Frage Adresse ab …");
        new Thread(() -> {
            String t;
            try {
                JSONObject o = new JSONObject(Http.getText(NOMINATIM + String.format(Locale.ROOT, "reverse?format=jsonv2&accept-language=de&lat=%.5f&lon=%.5f&zoom=%d", la, lo, z))[1]);
                t = o.optString("display_name", "Hier ist keine Adresse bekannt.");
            } catch (Exception e) { t = "Adresse nicht abrufbar: " + Sftp.explain(e); }
            final String s = t;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                map.moved();
                Ui.message(a, "Bildmitte", s + String.format(Locale.GERMAN, "\n\n%.5f° Breite, %.5f° Länge\n%.1f km Luftlinie vom Standort „%s“", la, lo,
                        Autobahn.km(la, lo, map.homeLat, map.homeLon), SkyPlace.name(a)));
            });
        }, "karte-adresse").start();
    }
}
