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
public class HomeActivity extends BaseActivity {
    static final String SECTION = "section";
    static final int TV = 0, LIVE = 1, MEDIATHEK = 2, HBV = 3, EPG = 4, HISTORY = 5, FAV = 6, VIDEO1 = 7, VIDEO2 = 8,
            RADIO = 9, PODCAST = 10, RSS = 11, PICTURES = 12, OFFTIMER = 13, HELP = 14;
    private static final String[] LABELS = {"TV", "Live-TV", "Mediathek", "HBV", "EPG", "Verlauf", "Favoriten", "Video1", "Video2",
            "Radio", "Podcast", "RSS-Feed", "Bilder", "Off-Timer", "Hilfe"};
    private static final int[] ICONS = {R.drawable.ic_tv, R.drawable.ic_live, R.drawable.ic_mediathek, R.drawable.ic_hbv,
            R.drawable.ic_epg, R.drawable.ic_history, R.drawable.ic_fav, R.drawable.ic_video1, R.drawable.ic_video2,
            R.drawable.ic_radio, R.drawable.ic_podcast, R.drawable.ic_rss, R.drawable.ic_pictures, R.drawable.ic_offtimer, R.drawable.ic_help};

    private final Panel[] panels = new Panel[LABELS.length];
    private final View[] items = new View[LABELS.length];
    private LinearLayout sidebar;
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
        select(Math.max(0, Math.min(LABELS.length - 1, start)));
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

        LinearLayout icons = Ui.row(this);
        icons.setGravity(Gravity.CENTER);
        icons.addView(iconButton(R.drawable.ic_power, "Beenden", this::finish));
        icons.addView(iconButton(R.drawable.ic_settings, "Einstellungen", () -> startActivity(new Intent(this, ConfigActivity.class))));
        icons.addView(iconButton(R.drawable.ic_search, "Suchen", () -> {
            select(MEDIATHEK);
            ((MediathekPanel) panels[MEDIATHEK]).focusQuery();
        }));
        sidebar.addView(icons, Ui.lp(this, -1, -2, 0, 0, 0, 0, 10));

        LinearLayout list = Ui.col(this);
        for (int i = 0; i < LABELS.length; i++) {
            items[i] = menuItem(i);
            list.addView(items[i], Ui.lp(this, -1, -2, 0, 0, 0, 0, 1));
        }
        ScrollView sv = new ScrollView(this);
        sv.setFocusable(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(list);
        sidebar.addView(sv, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        return sidebar;
    }

    private View iconButton(int res, String desc, Runnable r) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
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
            case PICTURES: p = new PicturesPanel(this); break;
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
                self[0] = new NodePanel(this, "Podcast", "OK: öffnen / Folge: Abhören oder Speichern      Zurück: eine Ebene höher      "
                        + "Liste: Podcasts.opml im Aufnahme-Ordner", () -> Feeds2.podcastRoot(this, () -> self[0].restart()));
                self[0].images = true;
                self[0].wideInfo = true;
                p = self[0];
                break;
            }
            default: {
                NodePanel[] self = new NodePanel[1];
                self[0] = new NodePanel(this, "RSS-Feed", "Feed ▾: anderen Feed wählen      OK: Artikel/Links als Webseite      ► Text scrollen (▲▼, Kanal ▲▼ seitenweise)      "
                        + "A− / A+: Schriftgröße      Feeds: RSS.txt im Aufnahme-Ordner", () -> Feeds2.rssFeed(this));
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

    /** Bereich rechts anzeigen. */
    void select(int i) {
        if (pendingSelect != null) ui.removeCallbacks(pendingSelect);
        if (i == cur) return;
        if (cur >= 0) {
            items[cur].setSelected(false);
            panels[cur].hidden();
        }
        boolean hadFocus = inContent();
        cur = i;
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
        Prefs.applyE2(this);
        Jobs.get(this).listen(jobListener);
        showJobs();
        SleepTimer.listen(sleepListener);
        showSleep();
        RecordService.kick(this);
        TxtSync.syncIfDue(this);
        ui.post(tick);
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
        if (super.dispatchKeyEvent(e)) return true;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
        View f = focused();
        int k = e.getKeyCode();
        if (f == null) return false;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT && isIn(f, content)) {
            View next = FocusFinder.getInstance().findNextFocus(content, f, View.FOCUS_LEFT);
            if (next == null || next == f) {
                items[cur].requestFocus(); // ◄ am linken Rand: zurück in die Leiste
                return true;
            }
        } else if ((k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) && isIn(f, content)) {
            // ▲▼ am Rand des Bereichs nicht in die Leiste springen lassen
            View next = FocusFinder.getInstance().findNextFocus(content, f, k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN);
            if (next == null) return true;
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
