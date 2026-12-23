package de.mediathek.rekorder;

import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * DLF-Player wie der Timeshift-Player auf deutschlandfunk.de, aber als eigene Bedienung: Sender Dlf/Kultur/Nova,
 * Sendeplan, jede Sendung der letzten 24 Stunden zeitversetzt hören (Archiv-HLS), Live, ±15 s / ±5 Min, Pause.
 * Ton läuft im Hintergrund (AudioService).
 */
final class DlfPlayerPanel extends Panel {
    private static final String PLAN = "https://dlf-audiothek-appapi.deutschlandradio.de/sendeplan?station_id=";
    /** Kürzel, Name, Sendeplan-ID, Live-Stream, Archiv-Stream. */
    private static final String[][] ST = {
            {"dlf", "Deutschlandfunk", "4", "https://dist.deutschlandfunk.de/dlf/hls/aac_mid.m3u8",
                    "https://dlfhls.akamaized.net/hls/live/2022412/dlf/master-archive.m3u8"},
            {"drk", "Deutschlandfunk Kultur", "3", "https://dist.deutschlandfunk.de/dlfkultur/hls/aac_mid.m3u8",
                    "https://dlfkhls.akamaized.net/hls/live/2022413/dlfkultur/master-archive.m3u8"},
            {"drw", "Deutschlandfunk Nova", "1", "https://dist.deutschlandfunk.de/dlfnova/hls/aac_mid.m3u8",
                    "https://dlfnhls.akamaized.net/hls/live/2022414/dlfnova/master-archive.m3u8"}};
    private static final long DAY = 24 * 3600;

    /** Sendung oder Beitrag. */
    private static final class Entry {
        String title, desc;
        long start, end;
        boolean sub;
    }

    /** Was gerade läuft (über das Schließen des Bereichs hinaus). */
    private static int playingStation = -1;
    private static boolean playingLive;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            h.postDelayed(this, 1000);
        }
    };
    private int station;
    private final Button[] stBtn = new Button[ST.length];
    private Button live, play;
    private TextView nowTitle, nowInfo, clock;
    private ProgressBar bar;
    private SimpleList list;
    private final List<Entry> entries = new ArrayList<>();
    private int gen;
    private long loadedAt;

    DlfPlayerPanel(HomeActivity a) {
        super(a);
        station = Math.max(0, Math.min(ST.length - 1, Prefs.sp(a).getInt("dlfPlayerStation", 0)));
    }

    @Override String title() { return "DLF"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        p.setClipChildren(true); // gescrollte Liste nicht über den Steuerkasten zeichnen
        LinearLayout top = Ui.row(a);
        for (int i = 0; i < ST.length; i++) {
            final int k = i;
            stBtn[i] = small(ST[i][1].replace("Deutschlandfunk", "Dlf").replace("Dlf Kultur", "Kultur").replace("Dlf Nova", "Nova"), () -> setStation(k));
            top.addView(stBtn[i], Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        }
        live = small("● Live hören", this::playLive);
        top.addView(live, Ui.lp(a, 0, -2, 1.2f, 0, 0, 0, 0));
        Ui.trapEnds(stBtn[0], live);
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        LinearLayout box = Ui.col(a);
        box.setBackground(Ui.shape(a, Ui.PANEL, 0));
        box.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10));
        LinearLayout r1 = Ui.row(a);
        nowTitle = Ui.line(a, 18, Ui.TEXT, true);
        r1.addView(nowTitle, Ui.lp(a, 0, -2, 1, 0, 0, 10, 0));
        clock = Ui.line(a, 18, Ui.ACCENT, true);
        r1.addView(clock);
        box.addView(r1);
        nowInfo = Ui.line(a, 13, Ui.MUTED, false);
        box.addView(nowInfo, Ui.lp(a, -1, -2, 0, 0, 2, 0, 6));
        bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        box.addView(bar, Ui.lp(a, -1, 6, 0, 0, 0, 0, 8));
        LinearLayout ctl = Ui.row(a);
        ctl.setGravity(Gravity.CENTER);
        Button[] b = {
                small("−5 Min", () -> AudioService.seekBy(-300_000)),
                small("−15 s", () -> AudioService.seekBy(-15_000)),
                play = small("⏸ Pause", this::playPause),
                small("+15 s", () -> AudioService.seekBy(15_000)),
                small("+5 Min", () -> AudioService.seekBy(300_000)),
                small("■ Stopp", AudioService::stop)};
        for (int i = 0; i < b.length; i++) ctl.addView(b[i], Ui.lp(a, 0, -2, 1, 0, 0, i < b.length - 1 ? 8 : 0, 0));
        Ui.trapEnds(b[0], b[b.length - 1]);
        box.addView(ctl);
        p.addView(box, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        list = new SimpleList(a, (i, row) -> playEntry(i), null);
        p.addView(list.list, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: Sendung von Anfang an hören (letzte 24 Stunden)      Kanal ▲▼: seitenweise      ⏯ Taste: Pause      "
                + "Ton läuft im Hintergrund weiter, ■ neben der Uhr stoppt", 12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        markStation();
        return p;
    }

    private Button small(String t, Runnable r) {
        Button b = Ui.button(a, t, r);
        b.setTextSize(13);
        b.setMinHeight(Ui.dp(a, 34));
        b.setMinimumHeight(Ui.dp(a, 34));
        b.setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0);
        return b;
    }

    @Override void shown() {
        if (System.currentTimeMillis() - loadedAt > 10 * 60_000) load();
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override void hidden() { h.removeCallbacks(tick); }

    @Override void resume() { shown(); }

    @Override void pause() { hidden(); }

    /** OK/► kam, bevor der Sendeplan geladen war. */
    private boolean wantList;

    @Override void focus() {
        wantList = list.rows.isEmpty();
        if (wantList) stBtn[station].requestFocus(); else list.list.requestFocus();
    }

    @Override boolean key(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE) { playPause(); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) { AudioService.seekBy(15_000); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_REWIND) { AudioService.seekBy(-15_000); return true; }
        if (list.list.hasFocus()) {
            if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) { list.page(1); return true; }
            if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) { list.page(-1); return true; }
        }
        return false;
    }

    private void setStation(int k) {
        if (k == station && !entries.isEmpty()) return;
        station = k;
        Prefs.sp(a).edit().putInt("dlfPlayerStation", k).apply();
        markStation();
        load();
    }

    private void markStation() {
        for (int i = 0; i < stBtn.length; i++)
            stBtn[i].setBackground(i == station ? Ui.focusBg(a, 0xFF3A5068, Ui.ACCENT, 0) : Ui.focusBg(a, Ui.BTN, Ui.ACCENT, 0));
    }

    // ------------------------------------------------------------------ Sendeplan

    private void load() {
        final int my = ++gen;
        final int st = station;
        loadedAt = System.currentTimeMillis();
        status("Lade Sendeplan …");
        new Thread(() -> {
            List<Entry> r = new ArrayList<>();
            String err = null;
            try {
                JSONArray days = new JSONArray(Http.getText(PLAN + ST[st][2])[1]);
                for (int d = 0; d < days.length(); d++) {
                    JSONArray sc = days.getJSONObject(d).optJSONArray("schedule");
                    if (sc == null) continue;
                    for (int i = 0; i < sc.length(); i++) {
                        JSONObject e = sc.getJSONObject(i);
                        r.add(entry(e, false));
                        JSONArray subs = e.optJSONArray("SUB_ENTRIES");
                        if (subs != null) for (int j = 0; j < subs.length(); j++) r.add(entry(subs.getJSONObject(j), true));
                    }
                }
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final String error = err;
            a.runOnUiThread(() -> {
                if (my != gen || !Ui.alive(a)) return;
                entries.clear();
                long now = System.currentTimeMillis() / 1000;
                // nur was noch im Archiv liegt (24 Std.) und die nächsten Stunden
                for (Entry e : r) if (e.end > now - DAY && e.start < now + 12 * 3600) entries.add(e);
                showList(error);
            });
        }, "dlf-plan").start();
    }

    private static Entry entry(JSONObject o, boolean sub) {
        Entry e = new Entry();
        e.title = o.optString("broadcast_title", "").trim();
        e.desc = o.optString("entry_short_description", "").trim().replaceAll("\\s*\\n+\\s*", " · ");
        e.start = iso(o.optString("entry_start_isotime"));
        e.end = iso(o.optString("entry_end_isotime"));
        e.sub = sub;
        return e;
    }

    private static long iso(String t) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).parse(t).getTime() / 1000;
        } catch (Exception e) {
            return 0;
        }
    }

    private static String hm(long sec) { return new SimpleDateFormat("HH:mm", Locale.GERMAN).format(new Date(sec * 1000)); }

    private void showList(String error) {
        List<SimpleList.Row> rows = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000;
        int cur = 0;
        String lastDay = "";
        SimpleDateFormat day = new SimpleDateFormat("EEEE, d. MMMM", Locale.GERMAN);
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            String d = day.format(new Date(e.start * 1000));
            boolean past = e.start <= now, running = past && e.end > now;
            String icon = running ? "●" : past ? (e.sub ? "▹" : "▶") : "·";
            String t = (e.sub ? "      " : "") + hm(e.start) + "  " + e.title + (running ? "  (läuft)" : "");
            String sub = (e.sub ? "      " : "") + (d.equals(lastDay) ? "" : d + (e.desc.isEmpty() ? "" : " · ")) + e.desc;
            lastDay = d;
            SimpleList.Row r = new SimpleList.Row(icon, t, sub.trim().isEmpty() ? "" : sub);
            r.data = i;
            rows.add(r);
            if (past) cur = rows.size() - 1; // zuletzt begonnener Eintrag (auch Beitrag) = läuft gerade
        }
        if (rows.isEmpty()) rows.add(new SimpleList.Row("⚠", "Sendeplan nicht abrufbar", error == null ? "" : error));
        list.set(rows, cur);
        list.list.setSelectionFromTop(cur, Ui.dp(a, 60));
        if (a.inContent() && !list.list.hasFocus() && (wantList || !isButton())) list.list.requestFocus();
        wantList = false;
        status(error != null ? "Fehler" : ST[station][1] + " · Sendeplan");
    }

    private boolean isButton() {
        View f = a.getWindow().getDecorView().findFocus();
        return f instanceof Button;
    }

    // ------------------------------------------------------------------ Wiedergabe

    private void playLive() {
        playingStation = station;
        playingLive = true;
        Player.listenLive(a, ST[station][1], ST[station][3]);
    }

    private void playEntry(int row) {
        if (row >= list.rows.size() || !(list.rows.get(row).data instanceof Integer)) return;
        Entry e = entries.get((Integer) list.rows.get(row).data);
        long now = System.currentTimeMillis() / 1000;
        if (e.start > now) {
            Toast.makeText(a, "„" + e.title + "“ beginnt erst um " + hm(e.start) + " Uhr", Toast.LENGTH_SHORT).show();
            return;
        }
        if (e.start < now - DAY + 60) {
            Toast.makeText(a, "Liegt nicht mehr im 24-Stunden-Archiv", Toast.LENGTH_SHORT).show();
            return;
        }
        long from = e.start - 3; // wie der DLF-Player: 3 s Vorlauf
        String url = ST[station][4] + "?startTime=" + from + "&endTime=" + Math.max(e.end, from + 60);
        playingStation = station;
        playingLive = false;
        AudioService.startArchive(a, url, ST[station][1].replace("Deutschlandfunk", "Dlf") + " · " + hm(e.start) + " " + e.title, from);
        update();
    }

    private void playPause() {
        if (!AudioService.active()) {
            playLive();
            return;
        }
        AudioService.togglePause();
        update();
    }

    /** Uhrzeit des gerade Gehörten, laufende Sendung, Fortschritt. */
    private void update() {
        if (!created()) return;
        boolean on = AudioService.active();
        play.setText(on && !AudioService.playing() ? "▶ Weiter" : on ? "⏸ Pause" : "▶ Live");
        long now = System.currentTimeMillis() / 1000;
        long at;
        boolean mine = on && playingStation == station;
        if (on && AudioService.archiveStart() > 0) at = AudioService.archiveStart() + AudioService.position() / 1000;
        else at = now;
        Entry cur = null, sub = null;
        if (mine || !on) {
            for (Entry e : entries) {
                if (e.start <= at && at < e.end) { if (e.sub) sub = e; else cur = e; }
            }
        }
        if (on && !mine) {
            nowTitle.setText(AudioService.title());
            nowInfo.setText("läuft im Hintergrund · anderer Sender");
            clock.setText("");
            bar.setProgress(0);
            return;
        }
        nowTitle.setText(cur != null ? cur.title : ST[station][1]);
        String song = AudioService.song();
        long behind = now - at;
        nowInfo.setText((sub != null ? hm(sub.start) + " " + sub.title + " · " : "")
                + (!on ? "nicht gestartet – OK auf eine Sendung oder „Live hören“"
                : AudioService.archiveStart() > 0 ? (behind > 30 ? "zeitversetzt, " + (behind / 60) + " Min hinter live" : "fast live")
                : "live") + (song.isEmpty() ? "" : " · " + song));
        clock.setText(new SimpleDateFormat("HH:mm:ss", Locale.GERMAN).format(new Date(at * 1000)) + " Uhr");
        if (cur != null && cur.end > cur.start) bar.setProgress((int) Math.max(0, Math.min(1000, (at - cur.start) * 1000 / (cur.end - cur.start))));
        else bar.setProgress(0);
    }
}
