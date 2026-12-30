package de.mediathek.rekorder;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.mdk.E2;
import de.mediathek.rekorder.mdk.Epg;
import de.mediathek.rekorder.mdk.Mdk;

/**
 * Startseite im KODI-Stil: links eine schmale Leiste (oben Ein/Aus, Einstellungen, Suche; darunter die Bereiche),
 * rechts der gewählte Bereich mit Überschrift, Statuszeile und Uhr.
 */
public class HomeActivity extends BaseActivity implements ScreenSaver.Host {
    static final String SECTION = "section";
    static final int TV = 0, LIVE = 1, MEDIATHEK = 2, HBV = 3, EPG = 4, HISTORY = 5, FAV = 6, VIDEO1 = 7, VIDEO2 = 8,
            RADIO = 9, PODCAST = 10, RSS = 11, PICTURES = 12, OFFTIMER = 13, HELP = 14, DLF = 15, INSTAPAPER = 16, PLAYLIST = 17, GAMES = 18, NOTE = 19, APPS = 20,
            PDF = 21, CHART = 22, WEATHER = 23, WIKI = 24, DLNA = 25, NEWS = 26, CALENDAR = 27, YOUTUBE = 28, MAIL = 29, WEB = 30, SKY = 31, MATH = 32, EARTH = 33, DICT = 34, CAR = 35, MAPS = 36, KINO = 37, NATURE = 38, TRANSLATE = 39, HAOS = 40;
    /** Übliche Reihenfolge in der Leiste, änderbar über {@link MenuBar} (die Nummern selbst bleiben gleich, weil der letzte Bereich gemerkt wird). */
    static final int[] ORDER = {TV, LIVE, HISTORY, MEDIATHEK, FAV, EPG, HBV, KINO, DLNA, VIDEO1, VIDEO2, PLAYLIST, RADIO, DLF, PODCAST, RSS,
            INSTAPAPER, NOTE, PDF, PICTURES, GAMES, OFFTIMER, HAOS, HELP, CHART, WEATHER, NATURE, WIKI, DICT, TRANSLATE, NEWS, CALENDAR, YOUTUBE, MAIL, WEB, SKY, EARTH, MATH, CAR, MAPS, APPS};
    static final String[] LABELS = {"TV", "Live-TV", "Mediathek", "HBV", "EPG", "Verlauf", "Favoriten", "Video1", "Video2",
            "Radio", "Podcast", "RSS-Feed", "Bilder", "Off-Timer", "Hilfe", "DLF", "Instapaper", "Playlist", "Games", "Note", "Apps",
            "PDF", "Chart", "Wetter", "Wiki", "DLNA", "Tagesschau", "Kalender", "YouTube", "E-Mail", "WEB", "SKY", "MATH", "EARTH", "DICT", "CAR", "MAPS", "KINO", "Natur", "Übersetzen", "HAOS"};
    static final int[] ICONS = {R.drawable.ic_tv, R.drawable.ic_live, R.drawable.ic_mediathek, R.drawable.ic_hbv,
            R.drawable.ic_epg, R.drawable.ic_history, R.drawable.ic_fav, R.drawable.ic_video1, R.drawable.ic_video2,
            R.drawable.ic_radio, R.drawable.ic_podcast, R.drawable.ic_rss, R.drawable.ic_pictures, R.drawable.ic_offtimer, R.drawable.ic_help, R.drawable.ic_dlf, R.drawable.ic_instapaper,
            R.drawable.ic_playlist, R.drawable.ic_games, R.drawable.ic_note, R.drawable.ic_apps,
            R.drawable.ic_pdf, R.drawable.ic_chart, R.drawable.ic_weather, R.drawable.ic_wiki, R.drawable.ic_dlna,
            R.drawable.ic_tagesschau, R.drawable.ic_calendar, R.drawable.ic_youtube, R.drawable.ic_mail, R.drawable.ic_web, R.drawable.ic_sky,
            R.drawable.ic_math, R.drawable.ic_earth, R.drawable.ic_dict, R.drawable.ic_car, R.drawable.ic_maps, R.drawable.ic_kino, R.drawable.ic_nature, R.drawable.ic_translate, R.drawable.ic_home};

    private final Panel[] panels = new Panel[LABELS.length];
    private final View[] items = new View[LABELS.length];
    private LinearLayout sidebar, icons, menu;
    /** Ausgeblendete Menüpunkte und die Einstellung, mit der die Leiste aufgebaut ist. */
    private java.util.Set<Integer> hidden = java.util.Collections.emptySet();
    private String menuKey = "";
    private View lens;
    /** Ton im Hintergrund: ■ neben der Uhr und der Titel davor. */
    private View stop;
    private TextView playing;
    private FrameLayout content;
    private TextView headTitle, headStatus, clock;
    private int cur = -1;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable pendingSelect;
    private long backAt;
    private final Runnable jobListener = this::showJobs;
    private final Runnable sleepListener = this::showSleep;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(new java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMAN).format(new java.util.Date()));
            showSleep();
            ui.postDelayed(this, 10_000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.applyE2(this);
        SleepTimer.restore(this);
        try {
            MdkActivity.setup(this); // Adressen für HBV/EPG
        } catch (Exception ignored) { /* Fehler zeigen die Bereiche selbst */ }

        LinearLayout root = Ui.row(this);
        root.setBackground(Ui.background());
        root.setGravity(Gravity.TOP);
        root.addView(buildSidebar(), new LinearLayout.LayoutParams(Ui.dp(this, 172), -1));

        LinearLayout right = Ui.col(this);
        right.setPadding(Ui.dp(this, 22), Ui.dp(this, 8), Ui.dp(this, 24), Ui.dp(this, 12));
        LinearLayout head = Ui.row(this);
        headTitle = Ui.line(this, 19, Ui.TEXT, false);
        head.addView(headTitle, Ui.lp(this, -2, -2, 0, 0, 0, 16, 0));
        headStatus = Ui.line(this, 12, Ui.MUTED, false);
        headStatus.setGravity(Gravity.END);
        headStatus.setEllipsize(TextUtils.TruncateAt.START);
        head.addView(headStatus, Ui.lp(this, 0, -2, 1, 0, 0, 16, 0));
        playing = Ui.line(this, 13, Ui.ACCENT, false);
        playing.setMaxWidth(Ui.dp(this, 460)); // Sender und laufendes Lied
        playing.setVisibility(View.GONE);
        head.addView(playing, Ui.lp(this, -2, -2, 0, 0, 0, 4, 0));
        stop = iconButton(R.drawable.ic_stop, "Wiedergabe stoppen", AudioService::stop);
        stop.setVisibility(View.INVISIBLE); // Platz bleibt frei, damit nichts springt
        head.addView(stop, Ui.lp(this, 32, 32, 0, 0, 0, 10, 0));
        clock = Ui.text(this, "", 26, Ui.TEXT, false);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setIncludeFontPadding(false);
        head.addView(clock);
        right.addView(head, Ui.lp(this, -1, -2, 0, 0, 0, 0, 8));
        content = new FrameLayout(this);
        right.addView(content, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        root.addView(right, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(root, new ViewGroup.LayoutParams(-1, -1));

        int start = getIntent().getIntExtra(SECTION, -1);
        if (start < 0) start = Prefs.sp(this).getInt("homeSection", E2.configured() ? TV : MEDIATHEK);
        start = Math.max(0, Math.min(LABELS.length - 1, start));
        if (hidden.contains(start) && !getIntent().hasExtra(SECTION)) for (int i : MenuBar.order(this)) if (!hidden.contains(i)) { start = i; break; }
        select(start);
        items[cur].requestFocus();
        // Nach dem Anzeigen: Fokus auf den gewählten Menüpunkt (bzw. in den Bereich, wenn von außen geöffnet)
        root.post(() -> {
            if (getIntent().hasExtra(SECTION)) panels[cur].focus();
            else items[cur].requestFocus();
        });

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !Prefs.sp(this).getBoolean("askedNotify", false)) {
            Prefs.sp(this).edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        if (!Prefs.targetReady(this)) {
            Ui.show(new AlertDialog.Builder(this).setTitle("Willkommen!")
                    .setMessage("Bitte zuerst das Netzlaufwerk (SFTP) einrichten, auf dem die Filme gespeichert werden sollen.")
                    .setPositiveButton("Jetzt einrichten", (x, w) -> startActivity(new Intent(this, ConfigActivity.class)))
                    .setNegativeButton("Später", null));
        }
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        ScreenSaver.preview(this, i);
        int s = i.getIntExtra(SECTION, -1);
        if (s >= 0 && s < LABELS.length) {
            select(s);
            ui.post(() -> panels[cur].focus());
        }
    }

    // ------------------------------------------------------------------ Leiste

    private View buildSidebar() {
        sidebar = Ui.col(this);
        sidebar.setClipChildren(true); // gescrollte Menüpunkte nicht über die Symbole oben zeichnen
        sidebar.setBackgroundColor(Ui.SIDEBAR);
        sidebar.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));

        LinearLayout brand = Ui.row(this);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        brand.addView(logo, Ui.lp(this, 26, 26, 0, 14, 0, 8, 0));
        TextView name = Ui.line(this, 18, Ui.TEXT, true);
        name.setText("Mediathek");
        brand.addView(name, Ui.lp(this, 0, -2, 1, 0, 0, 6, 0));
        sidebar.addView(brand, Ui.lp(this, -1, -2, 0, 0, 0, 0, 10));

        icons = Ui.row(this);
        icons.setGravity(Gravity.CENTER);
        icons.addView(iconButton(R.drawable.ic_power, "Beenden", this::finish));
        icons.addView(iconButton(R.drawable.ic_settings, "Einstellungen", () -> startActivity(new Intent(this, ConfigActivity.class))));
        lens = iconButton(R.drawable.ic_search, "Suchen", this::openLens);
        lens.setOnFocusChangeListener((v, f) -> { // schon beim Anwählen die Mediathek zeigen (wie bei den Menüpunkten)
            if (pendingSelect != null) ui.removeCallbacks(pendingSelect);
            if (!f) return;
            pendingSelect = () -> select(MEDIATHEK);
            ui.postDelayed(pendingSelect, 300);
        });
        icons.addView(lens);
        sidebar.addView(icons, Ui.lp(this, -1, -2, 0, 0, 0, 0, 10));

        menu = Ui.col(this);
        for (int i = 0; i < items.length; i++) items[i] = menuItem(i);
        fillMenu();
        ScrollView sv = new ScrollView(this);
        sv.setFocusable(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(menu);
        sidebar.addView(sv, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        return sidebar;
    }

    /** Menüpunkte in der eingestellten Reihenfolge; ausgeblendete sind nur zu sehen, solange ihr Bereich offen ist (z. B. über die Lupe). */
    private void fillMenu() {
        menuKey = MenuBar.key(this);
        hidden = MenuBar.hidden(this);
        menu.removeAllViews();
        for (int i : MenuBar.order(this)) {
            items[i].setVisibility(hidden.contains(i) && i != cur ? View.GONE : View.VISIBLE);
            menu.addView(items[i], Ui.lp(this, -1, -2, 0, 0, 0, 0, 1));
        }
    }

    /** Lupe: in die Mediathek, direkt ins Suchfeld. */
    private void openLens() {
        select(MEDIATHEK);
        ((MediathekPanel) panels[MEDIATHEK]).focusQuery();
    }

    private View iconButton(int res, String desc, Runnable r) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        Ui.tint(v);
        v.setContentDescription(desc);
        int p = Ui.dp(this, 8);
        v.setPadding(p, p, p, p);
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = new GradientDrawable();
        on.setShape(GradientDrawable.OVAL);
        on.setColor(Ui.ACCENT);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
        v.setBackground(s);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(x -> r.run());
        v.setLayoutParams(Ui.lp(this, 40, 40, 0, 6, 0, 6, 0));
        return v;
    }

    private View menuItem(int i) {
        LinearLayout r = Ui.row(this);
        r.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = new GradientDrawable();
        on.setColor(Ui.ACCENT);
        GradientDrawable sel = new GradientDrawable();
        sel.setColor(Ui.kodi ? 0x33FFFFFF : 0xFF26323E);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_selected}, sel);
        s.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(0));
        r.setBackground(s);
        ImageView ic = new ImageView(this);
        ic.setImageResource(ICONS[i]);
        Ui.tint(ic);
        r.addView(ic, Ui.lp(this, 22, 22, 0, 0, 0, 12, 0));
        TextView t = Ui.line(this, 16, Ui.TEXT, false);
        t.setText(LABELS[i]);
        r.addView(t, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        r.setFocusable(true);
        r.setClickable(true);
        r.setOnClickListener(v -> {
            select(i);
            panels[i].focus();
        });
        r.setOnFocusChangeListener((v, f) -> {
            if (pendingSelect != null) ui.removeCallbacks(pendingSelect);
            if (!f) return;
            // Wie bei KODI: der Bereich wechselt beim Durchblättern (kurz verzögert, damit nicht jeder Schritt lädt)
            pendingSelect = () -> select(i);
            ui.postDelayed(pendingSelect, 300);
        });
        return r;
    }

    private InlinePlayer inline;

    /** Player für Videos im rechten Bereich (Tagesschau, YouTube). */
    InlinePlayer inline() {
        if (inline == null) inline = new InlinePlayer(this);
        return inline;
    }

    @Override protected boolean keepsScreenOn() { return inline != null && inline.active(); }

    @Override public boolean saverAllowed() { return inline == null || !inline.running(); }

    private Panel panel(int i) {
        if (panels[i] != null) return panels[i];
        Panel p;
        switch (i) {
            case TV: p = new TvPanel(this); break;
            case LIVE: p = new LivePanel(this); break;
            case MEDIATHEK: p = new MediathekPanel(this); break;
            case HBV: {
                NodePanel n = new NodePanel(this, "HBV", "OK: öffnen / Video: Abspielen oder Speichern      Zurück: eine Ebene höher      "
                        + "Kanal ▲▼: seitenweise", Mdk::hbv);
                n.images = true;
                n.imagesFromPrefs = true;
                n.details = true; // ausführliche Sendungsdaten beim Anwählen
                n.listWeight = 1.15f; // Info rechts etwas breiter für den längeren Text
                p = n;
                break;
            }
            case KINO: {
                NodePanel[] self = new NodePanel[1];
                NodePanel n = self[0] = new NodePanel(this, "KINO", "OK: Trailer rechts abspielen, noch einmal OK: Vollbild      OK lang: alle Trailer      ►: Text      Zurück: eine Ebene höher",
                        () -> KinoAccess.root(this, self));
                n.images = true;
                n.reader = true;
                n.listImages = true;
                n.wideInfo = true;
                n.inline = true;
                n.logo = R.drawable.tmdb;
                p = n;
                break;
            }
            case DLNA: {
                NodePanel[] self = new NodePanel[1];
                NodePanel n = self[0] = new NodePanel(this, "DLNA", "OK: öffnen / Video: Abspielen oder Speichern / Bild: Vollbild      Zurück: eine Ebene höher      "
                        + "Kanal ▲▼: seitenweise", () -> de.mediathek.rekorder.mdk.Node.folder("DLNA", "", () -> dlnaRoot(self)));
                n.images = true;
                n.listImages = true;
                p = n;
                break;
            }
            case EPG: {
                NodePanel n = new NodePanel(this, "EPG", "OK: öffnen / Sendung: live ansehen oder aufnehmen (Receiver)      "
                        + "Zurück: eine Ebene höher", Epg::root);
                p = n;
                break;
            }
            case HISTORY: p = new HistoryPanel(this); break;
            case FAV: p = new FavoritesPanel(this); break;
            case VIDEO1: p = new VideoPanel(this, false); break;
            case VIDEO2: p = new VideoPanel(this, true); break;
            case RADIO: p = new RadioPanel(this); break;
            case PLAYLIST: p = new PlaylistPanel(this); break;
            case NOTE: p = new NotePanel(this); break;
            case APPS: p = new AppsPanel(this); break;
            case PDF: p = new DocPanel(this); break;
            case CHART: p = new ChartPanel(this); break;
            case WEATHER: p = new WeatherPanel(this); break;
            case TRANSLATE: p = new TranslatePanel(this); break;
            case HAOS: p = new HaosPanel(this); break;
            case NATURE: p = new NaturePanel(this); break;
            case WIKI: p = new WikiPanel(this); break;
            case NEWS: p = new TagesschauPanel(this); break;
            case CALENDAR: p = new CalendarPanel(this); break;
            case YOUTUBE: p = new YoutubePanel(this); break;
            case MAIL: p = new MailPanel(this); break;
            case WEB: p = new WebPanel(this); break;
            case SKY: p = new SkyPanel(this); break;
            case MATH: p = new MathPanel(this); break;
            case EARTH: p = new EarthPanel(this); break;
            case DICT: p = new DictPanel(this); break;
            case CAR: p = new CarPanel(this); break;
            case MAPS: p = new MapsPanel(this); break;
            case GAMES: p = new GamesPanel(this); break;
            case PICTURES: p = new PicturesPanel(this); break;
            case INSTAPAPER: {
                NodePanel[] self = new NodePanel[1];
                self[0] = new NodePanel(this, "Instapaper", "OK: öffnen      ►: Text scrollen (▲▼, Kanal ▲▼ seitenweise)      Zurück: eine Ebene höher      "
                        + "A− / A+: Schriftgröße", () -> InstapaperAccess.root(this, self));
                self[0].images = true;
                self[0].reader = true;
                self[0].listImages = true;
                self[0].wideInfo = true;
                self[0].printable = true;
                p = self[0];
                break;
            }
            case DLF: p = new DlfPanel(this); break;
            case OFFTIMER: p = new OffTimerPanel(this); break;
            case HELP: {
                NodePanel n = new NodePanel(this, "Hilfe", "▲▼: Thema wählen      ►: in den Text, ▲▼ scrollen      A− / A+: Schriftgröße",
                        () -> Help.root(this));
                n.reader = true;
                n.wideInfo = true;
                p = n;
                break;
            }
            case PODCAST: {
                NodePanel[] self = new NodePanel[1];
                self[0] = new NodePanel(this, "Podcast", "OK: öffnen / Folge: Anhören oder Speichern      Zurück: eine Ebene höher      "
                        + "Liste: Podcasts.opml im Ordner config", () -> Feeds2.podcastRoot(this, () -> self[0].restart()));
                self[0].images = true;
                self[0].wideInfo = true;
                p = self[0];
                break;
            }
            default: {
                NodePanel[] self = new NodePanel[1];
                self[0] = new NodePanel(this, "RSS-Feed", "Feed ▾: anderen Feed wählen      OK: Artikel/Links als Webseite      ► Text scrollen (▲▼, Kanal ▲▼ seitenweise)      "
                        + "A− / A+: Schriftgröße      Feeds: RSS.txt im Ordner config", () -> Feeds2.rssFeed(this));
                self[0].images = true;
                self[0].reader = true;
                self[0].wideInfo = true;
                self[0].picker = () -> Feeds2.pickFeed(this, self[0]);
                p = self[0];
                break;
            }
        }
        panels[i] = p;
        return p;
    }

    /** DLNA-Geräte suchen; Android filtert Multicast ohne MulticastLock (WLAN). */
    private java.util.List<de.mediathek.rekorder.mdk.Node> dlnaRoot(NodePanel[] self) throws Exception {
        de.mediathek.rekorder.mdk.Dlna.images = (titles, urls, start) -> runOnUiThread(() -> ZoomFull.show(this, "DLNA", new ZoomFull.Pager() {
            @Override public int count() { return urls.size(); }
            @Override public android.graphics.drawable.Drawable render(int page, int w) throws Exception { return AnimImg.fetch(getResources(), urls.get(page), w); }
            @Override public boolean rerender() { return false; }
        }, start));
        android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        android.net.wifi.WifiManager.MulticastLock lock = null;
        try {
            if (wm != null) {
                lock = wm.createMulticastLock("dlna");
                lock.setReferenceCounted(false);
                lock.acquire();
            }
        } catch (Exception ignored) { lock = null; }
        try {
            java.util.List<de.mediathek.rekorder.mdk.Node> l = new java.util.ArrayList<>(de.mediathek.rekorder.mdk.Dlna.root());
            l.add(de.mediathek.rekorder.mdk.Node.action("⟳ Neu suchen", "Noch einmal im Netz nach DLNA-Geräten suchen (dauert ca. 3 Sekunden).",
                    () -> { self[0].restart(); return false; }));
            return l;
        } finally {
            if (lock != null) lock.release();
        }
    }

    /** Bereich rechts anzeigen. */
    void select(int i) {
        if (pendingSelect != null) ui.removeCallbacks(pendingSelect);
        if (i == cur) return;
        if (cur >= 0) {
            items[cur].setSelected(false);
            panels[cur].hidden();
        }
        boolean hadFocus = inContent();
        int before = cur;
        cur = i;
        items[i].setVisibility(View.VISIBLE);
        if (before >= 0 && hidden.contains(before)) {
            if (items[before].hasFocus()) items[i].requestFocus();
            items[before].setVisibility(View.GONE);
        }
        items[i].setSelected(true);
        Panel p = panel(i);
        content.removeAllViews();
        content.addView(p.view(), new FrameLayout.LayoutParams(-1, -1));
        headTitle.setText(p.title());
        headStatus.setText(p.status());
        Prefs.sp(this).edit().putInt("homeSection", i).apply();
        p.shown();
        if (hadFocus) items[i].requestFocus();
    }

    Panel current() { return cur < 0 ? null : panels[cur]; }

    void statusChanged(Panel p) { if (p == current()) headStatus.setText(p.status()); }

    /** Liegt der Fokus rechts (im Bereich)? */
    boolean inContent() {
        View f = focused();
        return f != null && isIn(f, content);
    }

    private View focused() { return getWindow().getDecorView().findFocus(); }

    private static boolean isIn(View v, ViewGroup g) {
        for (View x = v; x != null; x = x.getParent() instanceof View ? (View) x.getParent() : null) if (x == g) return true;
        return false;
    }

    /** Verlauf: in die Mediathek wechseln und suchen. */
    void openSearch(String q) {
        select(MEDIATHEK);
        ((MediathekPanel) panels[MEDIATHEK]).search(q);
    }

    @Override protected void audioChanged() {
        super.audioChanged();
        boolean on = AudioService.active();
        if (!on && stop.hasFocus()) panels[cur].focus();
        stop.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        playing.setVisibility(on ? View.VISIBLE : View.GONE);
        String song = on ? AudioService.song() : "";
        playing.setText(on ? "♪ " + AudioService.title() + (song.isEmpty() ? "" : "  ·  " + song) : "");
    }

    @Override protected void onDestroy() {
        if (inline != null) inline.stop();
        if (isFinishing()) AudioService.stop();
        super.onDestroy();
    }

    /** Off-Timer: Restzeit in der Leiste. */
    private void showSleep() {
        long left = SleepTimer.remaining(this);
        ((TextView) ((LinearLayout) items[OFFTIMER]).getChildAt(1)).setText(SleepTimer.afterPlayback(this) ? "Off-Timer ▣"
                : left > 0 ? "Off-Timer " + SleepTimer.left(left) : "Off-Timer");
    }

    private void showJobs() {
        int n = Jobs.get(this).open();
        ((TextView) ((LinearLayout) items[VIDEO1]).getChildAt(1)).setText(n > 0 ? "Video1 (" + n + ")" : "Video1");
    }

    // ------------------------------------------------------------------ Lebenszyklus

    @Override protected void onResume() {
        super.onResume();
        if (!menuKey.equals(MenuBar.key(this))) { // in den Einstellungen geändert
            boolean inMenu = focused() != null && isIn(focused(), menu);
            fillMenu();
            if (hidden.contains(cur)) { // der offene Bereich wurde ausgeblendet: zum ersten sichtbaren
                for (int i : MenuBar.order(this)) if (!hidden.contains(i)) { select(i); break; }
                items[cur].requestFocus();
            } else if (inMenu || focused() == null) items[cur].requestFocus();
        }
        Prefs.applyE2(this);
        Jobs.get(this).listen(jobListener);
        showJobs();
        SleepTimer.listen(sleepListener);
        showSleep();
        RecordService.kick(this);
        TxtSync.syncIfDue(this);
        ui.post(tick);
        // TMDb-Schlüssel in den Einstellungen geändert: Kinoliste neu laden
        if (panels[KINO] != null && panels[KINO].created() && !Prefs.key(this, KinoAccess.KEY).equals(de.mediathek.rekorder.mdk.Tmdb.key)) ((NodePanel) panels[KINO]).restart();
        if (current() != null && current().created()) current().resume();
    }

    @Override protected void onPause() {
        super.onPause();
        Jobs.get(this).unlisten(jobListener);
        SleepTimer.unlisten(sleepListener);
        ui.removeCallbacks(tick);
        if (current() != null) current().pause();
    }

    // ------------------------------------------------------------------ Tasten

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        ScreenSaver.touch();
        if (inline != null && inline.full()) return inline.key(e) || super.dispatchKeyEvent(e);
        if (super.dispatchKeyEvent(e)) return true;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
        View f = focused();
        int k = e.getKeyCode();
        if (f == null) return false;
        if (f == stop) { // ■: ▼ ◄ zurück in den Bereich
            if (k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_LEFT) panels[cur].focus();
            return k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        }
        if (AudioService.active() && (k == KeyEvent.KEYCODE_DPAD_LEFT && isIn(f, sidebar) && (!isIn(f, icons) || icons.indexOfChild(f) == 0)
                || k == KeyEvent.KEYCODE_DPAD_UP && isIn(f, icons))) {
            stop.requestFocus(); // Abkürzung: ◄ aus der Leiste zum ■
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && isIn(f, content)) {
            View next = FocusFinder.getInstance().findNextFocus(content, f, View.FOCUS_LEFT);
            if (next == null || next == f) {
                items[cur].requestFocus(); // ◄ am linken Rand: zurück in die Leiste
                return true;
            }
        } else if ((k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) && isIn(f, content)) {
            // ▲▼ am Rand des Bereichs nicht in die Leiste springen lassen
            View next = FocusFinder.getInstance().findNextFocus(content, f, k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN);
            if (next == null && k == KeyEvent.KEYCODE_DPAD_UP && AudioService.active()) stop.requestFocus(); // oben hinaus: ■
            else if (next != null && next != f) next.requestFocus(k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN);
            return true;
        } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && f == lens) {
            openLens();
            return true;
        } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && isIn(f, icons)) {
            icons.getChildAt(icons.indexOfChild(f) + 1).requestFocus(); // Ein/Aus → Zahnrad → Lupe
            return true;
        } else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && isIn(f, sidebar)) {
            if (pendingSelect != null) {
                ui.removeCallbacks(pendingSelect);
                for (int i = 0; i < items.length; i++) if (items[i] == f) select(i);
            }
            panels[cur].focus();
            return true;
        }
        return false;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_MEDIA_STOP && AudioService.active()) {
            AudioService.stop();
            return true;
        }
        if (k == KeyEvent.KEYCODE_MENU && !(current() instanceof TvPanel)) {
            startActivity(new Intent(this, ConfigActivity.class));
            return true;
        }
        if (k == KeyEvent.KEYCODE_SEARCH) {
            select(MEDIATHEK);
            ((MediathekPanel) panels[MEDIATHEK]).focusQuery();
            return true;
        }
        if (inContent() && current() != null && current().key(k, e)) return true;
        if (k == KeyEvent.KEYCODE_MENU) {
            startActivity(new Intent(this, ConfigActivity.class));
            return true;
        }
        return super.onKeyDown(k, e);
    }

    @Override public void onBackPressed() {
        if (stop.hasFocus()) {
            panels[cur].focus();
            return;
        }
        if (inContent()) {
            if (current().back()) return;
            items[cur].requestFocus();
            return;
        }
        if (System.currentTimeMillis() - backAt < 2500) {
            super.onBackPressed();
            return;
        }
        backAt = System.currentTimeMillis();
        Toast.makeText(this, "Nochmal Zurück zum Beenden", Toast.LENGTH_SHORT).show();
    }
}
