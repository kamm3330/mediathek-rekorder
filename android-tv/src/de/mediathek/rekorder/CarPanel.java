package de.mediathek.rekorder;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Autobahn;
import de.mediathek.rekorder.core.Sftp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** CAR: Baustellen, Sperrungen und Warnungen der Autobahnen auf der Karte und als Liste, nach Entfernung vom Standort. */
final class CarPanel extends Panel {
    private static final int[] RADIUS = {25, 50, 100, 200, 0};
    private static final String[] KINDS = {"Alles", "Sperrungen", "Warnungen", "Baustellen"};
    private static final long FRESH = 10 * 60_000L;
    private MapView map;
    private SimpleList list;
    private Button place, area, kind, reload;
    /** Umkreis in km (0 = ganz Deutschland); road: nur diese Autobahn. */
    private int radius;
    private String road = "", loadedFor = "";
    private long loadedAt;
    private int show, gen;
    private List<String> roads = new ArrayList<>();
    private final List<Autobahn.Item> all = new ArrayList<>();
    private List<Autobahn.Item> items = new ArrayList<>();
    private Autobahn.Item cur;
    private ExecutorService pool;
    private boolean following;

    CarPanel(HomeActivity a) { super(a); }

    @Override String title() { return "CAR"; }

    @Override protected View create() {
        radius = Prefs.sp(a).getInt("carRadius", 50);
        road = Prefs.sp(a).getString("carRoad", "");
        show = Math.max(0, Math.min(3, Prefs.sp(a).getInt("carKind", 0)));
        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        place = MapsPanel.small(a, "", () -> SkyPlace.ask(a, this::load));
        place.setMaxWidth(Ui.dp(a, 170));
        area = MapsPanel.small(a, "", this::pickArea);
        kind = MapsPanel.small(a, "", () -> Ui.choose(a, "Was anzeigen?", KINDS, show, i -> {
            show = i;
            Prefs.sp(a).edit().putInt("carKind", i).apply();
            labels();
            filter();
        }));
        reload = MapsPanel.small(a, "⟳", this::load);
        Button out = MapsPanel.small(a, "−", () -> map.zoom(-1)), in = MapsPanel.small(a, "+", () -> map.zoom(1));
        for (Button b : new Button[]{place, area, kind, reload, out, in}) top.addView(b, Ui.lp(a, -2, -2, 0, 0, 0, 8, 0));
        top.addView(new View(a), Ui.lp(a, 0, 1, 1, 0, 0, 0, 0));
        View full = FullText.button(a, () -> MapsPanel.fullscreen(a, map));
        top.addView(full, Ui.lp(a, 48, 34, 0, 0, 0, 0, 0));
        Ui.trapEnds(place, full);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 6));

        LinearLayout body = Ui.row(a);
        body.setClipChildren(true);
        list = new SimpleList(a, (i, r) -> open((Autobahn.Item) r.data), (i, r) -> select((Autobahn.Item) r.data));
        list.keep = true;
        body.addView(list.list, Ui.lp(a, 0, -1, 1, 0, 0, 10, 0));
        map = new MapView(a);
        map.overlay = this::draw;
        map.setOnClickListener(v -> nearest());
        FrameLayout f = new FrameLayout(a);
        f.addView(map, new FrameLayout.LayoutParams(-1, -1));
        body.addView(f, Ui.lp(a, 0, -1, 2, 0, 0, 0, 0));
        p.addView(body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "Liste: OK = Einzelheiten, ► = Karte      Karte: ◄ ► ▲▼ verschieben, Kanal ▲▼ Zoom, OK = nächste Meldung      Quelle: Autobahn GmbH", 12, Ui.MUTED, false),
                Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        labels();
        return p;
    }

    private void labels() {
        place.setText("⌖ " + SkyPlace.name(a));
        area.setText((road.isEmpty() ? radius == 0 ? "Deutschland" : "Umkreis " + radius + " km" : road) + " ▾");
        kind.setText(KINDS[show] + " ▾");
    }

    private void pickArea() {
        String[] t = {"Umkreis 25 km", "Umkreis 50 km", "Umkreis 100 km", "Umkreis 200 km", "Ganz Deutschland (dauert länger)", "Eine Autobahn …"};
        int c = 5;
        if (road.isEmpty()) for (int i = 0; i < RADIUS.length; i++) if (RADIUS[i] == radius) c = i;
        Ui.choose(a, "Welches Gebiet?", t, c, i -> {
            if (i < 5) { area(RADIUS[i], ""); return; }
            if (roads.isEmpty()) { Ui.message(a, "Noch nicht bereit", "Die Liste der Autobahnen ist noch nicht geladen."); return; }
            Ui.menu(a, "Welche Autobahn?", roads.toArray(new String[0]), Math.max(0, roads.indexOf(road)), k -> area(radius, roads.get(k)));
        });
    }

    private void area(int r, String one) {
        radius = r;
        road = one;
        Prefs.sp(a).edit().putInt("carRadius", r).putString("carRoad", one).apply();
        load();
    }

    // ------------------------------------------------------------------ Laden

    private String wish() { return road + "|" + radius + "|" + SkyPlace.lat(a) + "|" + SkyPlace.lon(a); }

    @Override void shown() {
        labels();
        if (!wish().equals(loadedFor) || System.currentTimeMillis() - loadedAt > FRESH) load();
        else count(-1, 0, 0);
    }

    @Override void resume() { shown(); }

    @Override void hidden() {
        if (pool != null) { // nicht im Hintergrund weiterladen
            pool.shutdownNow();
            pool = null;
            gen++;
            loadedFor = "";
        }
    }

    private void load() {
        labels();
        final int my = ++gen;
        final double la = SkyPlace.lat(a), lo = SkyPlace.lon(a);
        final int km = radius;
        final String one = road;
        loadedFor = wish();
        loadedAt = System.currentTimeMillis();
        all.clear();
        cur = null;
        following = false;
        filter();
        map.homeLat = la;
        map.homeLon = lo;
        map.lat = la;
        if (!one.isEmpty() || km == 0) map.show(51.2, 10.3, 6);
        else map.post(() -> { if (my == gen) map.show(la, lo, map.zoomFor(km)); });
        status("Lädt …");
        if (pool != null) pool.shutdownNow();
        final ExecutorService p = pool = Executors.newFixedThreadPool(4);
        p.execute(() -> {
            try {
                List<String> names = roads.isEmpty() ? Autobahn.roads() : roads, want = new ArrayList<>();
                for (String r : names) if (one.isEmpty() ? km == 0 || Autobahn.distance(r, la, lo) <= km : r.equals(one)) want.add(r);
                want.sort((x, y) -> Double.compare(Autobahn.distance(x, la, lo), Autobahn.distance(y, la, lo)));
                a.runOnUiThread(() -> roads = names);
                final int total = want.size() * 3;
                AtomicInteger done = new AtomicInteger(), bad = new AtomicInteger();
                if (total == 0) a.runOnUiThread(() -> { if (my == gen) finished(p); });
                for (int k = 0; k < 3; k++) for (String r : want) { // Sperrungen zuerst
                    final int kk = k;
                    p.execute(() -> {
                        List<Autobahn.Item> got = new ArrayList<>();
                        try {
                            for (Autobahn.Item i : Autobahn.load(r, kk)) {
                                i.km = Autobahn.km(la, lo, i.lat, i.lon);
                                for (int q = 0; i.line != null && q + 1 < i.line.length; q += 2) i.km = Math.min(i.km, Autobahn.km(la, lo, i.line[q + 1], i.line[q]));
                                if (!one.isEmpty() || km == 0 || i.km <= km) got.add(i);
                            }
                        } catch (Exception e) { bad.incrementAndGet(); }
                        int n = done.incrementAndGet();
                        a.runOnUiThread(() -> {
                            if (my != gen || !Ui.alive(a)) return;
                            all.addAll(got);
                            if (!got.isEmpty() || n == total) filter();
                            count(n, total, bad.get());
                            if (n == total) finished(p);
                        });
                    });
                }
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    if (my != gen || !Ui.alive(a)) return;
                    loadedFor = "";
                    finished(p);
                    status("Nicht abrufbar: " + Sftp.explain(e));
                });
            }
        });
    }

    private void finished(ExecutorService p) {
        p.shutdown();
        if (pool == p) pool = null;
        if (items.isEmpty()) filter();
    }

    private void count(int n, int total, int bad) {
        status((n >= 0 && n < total ? "Lädt " + n * 100 / Math.max(1, total) + " % · " : "") + items.size() + " Meldungen"
                + (n < 0 || n == total ? " · Stand " + new java.text.SimpleDateFormat("HH:mm", Locale.GERMAN).format(new java.util.Date(loadedAt)) : "") + (bad > 0 ? " · " + bad + " Abfragen fehlgeschlagen" : ""));
    }

    /** Auswahl neu zusammenstellen; die markierte Meldung bleibt markiert. */
    private void filter() {
        List<Autobahn.Item> l = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Autobahn.Item i : all) if ((show == 0 || i.kind == show - 1) && seen.add(i.kind + i.id)) l.add(i); // an Kreuzen doppelt gemeldet
        l.sort((x, y) -> Double.compare(x.km, y.km));
        items = l;
        List<SimpleList.Row> r = new ArrayList<>();
        int sel = 0;
        for (Autobahn.Item i : l) {
            SimpleList.Row x = new SimpleList.Row(i.kind == Autobahn.CLOSURE ? "⛔" : i.kind == Autobahn.WARNING ? "⚠" : "🚧", i.title, i.kindName() + " · " + Math.round(i.km) + " km" + (i.direction.isEmpty() ? "" : "\n" + i.direction));
            x.data = i;
            if (following && i == cur) sel = r.size();
            r.add(x);
        }
        if (r.isEmpty()) r.add(new SimpleList.Row("", pool != null ? "Lädt …" : "Keine Meldungen in diesem Gebiet", ""));
        list.set(r, sel);
        map.invalidate();
    }

    // ------------------------------------------------------------------ Karte

    private void select(Autobahn.Item i) {
        if (i == null || !list.list.hasFocus() || i == cur) return;
        cur = i;
        following = true;
        map.show(i.lat, i.lon, Math.max(10, Math.min(13, map.zoom)));
    }

    private void draw(Canvas c, MapView m) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float d = getDp();
        for (int pass = 0; pass < 2; pass++) for (int n = items.size() - 1; n >= -1; n--) { // Linien unten, Zeichen oben, das gewählte zuletzt
            Autobahn.Item i = n < 0 ? cur : items.get(n);
            if (i == null || (n >= 0 && i == cur)) continue;
            int col = i.kind == Autobahn.CLOSURE ? 0xFFD32F2F : i.kind == Autobahn.WARNING ? 0xFF7B1FA2 : 0xFFF57C00;
            if (i.future) col = (col & 0xFFFFFF) | 0x99000000;
            if (pass == 0) {
                if (i.line == null) continue;
                Path q = new Path();
                for (int k = 0; k + 1 < i.line.length; k += 2) if (k == 0) q.moveTo(m.x(i.line[0]), m.y(i.line[1])); else q.lineTo(m.x(i.line[k]), m.y(i.line[k + 1]));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeWidth((i == cur ? 8 : 5) * d);
                p.setColor(col);
                c.drawPath(q, p);
                continue;
            }
            float x = m.x(i.lon), y = m.y(i.lat), r = (i == cur ? 12 : m.zoom < 8 ? 5 : 8) * d;
            if (x < -r || y < -r || x > m.getWidth() + r || y > m.getHeight() + r) continue;
            p.setStyle(Paint.Style.FILL);
            p.setColor(i == cur ? 0xFFFFEB3B : 0xFFFFFFFF);
            c.drawCircle(x, y, r + 2 * d, p);
            p.setColor(col | 0xFF000000);
            c.drawCircle(x, y, r, p);
            p.setColor(0xFFFFFFFF);
            if (i.kind == Autobahn.CLOSURE) c.drawRect(x - r * .6f, y - r * .18f, x + r * .6f, y + r * .18f, p);
            else if (r > 6 * d) {
                p.setTextSize(r * 1.4f);
                p.setFakeBoldText(true);
                String t = i.kind == Autobahn.WARNING ? "!" : "B";
                c.drawText(t, x - p.measureText(t) / 2, y + r * .5f, p);
            }
        }
    }

    private float getDp() { return a.getResources().getDisplayMetrics().density; }

    /** OK auf der Karte: Meldung, die der Bildmitte am nächsten ist. */
    private void nearest() {
        Autobahn.Item b = null;
        double best = 60 * getDp();
        for (Autobahn.Item i : items) {
            double d = Math.hypot(map.x(i.lon) - map.getWidth() / 2.0, map.y(i.lat) - map.getHeight() / 2.0);
            if (d < best) { best = d; b = i; }
        }
        if (b != null) { cur = b; following = true; map.invalidate(); open(b); } else status("Keine Meldung in der Nähe der Bildmitte");
    }

    private void open(Autobahn.Item i) {
        if (i == null) return;
        Ui.message(a, i.title, i.kindName() + "\n" + (i.direction.isEmpty() ? "" : i.direction + "\n") + "Luftlinie vom Standort: " + Math.round(i.km) + " km\n\n" + i.text);
    }

    @Override void focus() { list.list.requestFocus(); }

    @Override boolean back() {
        if (map.hasFocus()) { list.list.requestFocus(); return true; }
        if (list.list.hasFocus()) { place.requestFocus(); return true; }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (!list.list.hasFocus()) return false;
        int d = k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN ? 1 : k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP ? -1 : 0;
        if (d != 0) list.page(d);
        return d != 0;
    }
}
