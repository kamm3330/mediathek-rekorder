package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;

/** Gemeinsame Grundlage aller Seiten: Farbschema und einstellbare Schriftgröße für die ganze App. */
public class BaseActivity extends Activity {
    /** Werte, mit denen diese Seite aufgebaut wurde (ändern sie sich, wird neu aufgebaut). */
    private int builtFont;
    private String builtScheme;
    private final Runnable audioListener = this::audioChanged;

    /** Ton im Hintergrund gestartet/gestoppt. Solange er läuft, darf der Fernseher nicht in Bereitschaft gehen. */
    protected void audioChanged() {
        int f = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (AudioService.active()) getWindow().addFlags(f);
        else if (!keepsScreenOn()) getWindow().clearFlags(f);
    }

    /** Seite hält den Bildschirm selbst an (Diashow). */
    protected boolean keepsScreenOn() { return false; }

    @Override protected void onPause() {
        super.onPause();
        AudioService.unlisten(audioListener);
        ScreenSaver.paused(this);
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        ScreenSaver.touch();
    }

    @Override protected void attachBaseContext(Context base) {
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.fontScale = cfg.fontScale * Prefs.fontPercent(base) / 100f;
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }

    @Override protected void onCreate(Bundle b) {
        builtScheme = Prefs.schemeKey(this);
        builtFont = Prefs.fontPercent(this);
        Ui.theme(this, builtScheme);
        setTheme(Ui.light() ? R.style.AppLight : Ui.kodi ? R.style.AppKodi : R.style.App);
        super.onCreate(b);
        getWindow().setBackgroundDrawable(Ui.background());
        SleepTimer.track(this);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        SleepTimer.untrack(this);
    }

    /** Nach Rückkehr aus den Einstellungen: geänderte Schrift/Farben übernehmen. */
    @Override protected void onResume() {
        super.onResume();
        AudioService.listen(audioListener);
        audioChanged();
        ScreenSaver.resumed(this);
        if (!Prefs.schemeKey(this).equals(builtScheme) || Prefs.fontPercent(this) != builtFont) recreate();
    }
}
