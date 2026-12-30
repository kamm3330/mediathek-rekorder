package de.mediathek.rekorder;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;

/** Vollbild-Diashow aus dem Menü „Bilder“. OK: Pause, ◄ ►: Bild zurück/vor, ▼: Bildwechsel-Zeit, Zurück: Ende. */
public class SlideActivity extends BaseActivity implements ScreenSaver.Host {
    /** Bilderliste vom Menü „Bilder“ (zu groß für ein Intent). */
    static List<Pics.Entry> pending = Collections.emptyList();
    static int pendingStart;
    private static final int[] SECONDS = {3, 5, 10, 20, 30, 60};

    private SlideView show;

    @Override protected boolean keepsScreenOn() { return true; }

    @Override public boolean saverAllowed() { return show.paused(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        show = new SlideView(this);
        int s = Prefs.sp(this).getInt("picSec", 0);
        show.setSeconds(s > 0 ? s : Math.max(5, Prefs.slideSeconds(this)));
        show.setPics(pending, pendingStart);
        setContentView(show);
        if (pending.isEmpty()) {
            Toast.makeText(this, "Keine Bilder", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override protected void onStart() {
        super.onStart();
        if (show.count() > 0) show.resume();
    }

    @Override protected void onStop() {
        super.onStop();
        show.stop();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        show.release();
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_CHANNEL_UP:
                show.next();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                show.prev();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_SPACE:
                show.setPaused(!show.paused());
                show.showCaption();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_INFO:
                show.showCaption();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_MENU: {
                String[] t = new String[SECONDS.length];
                int cur = 0;
                for (int i = 0; i < SECONDS.length; i++) {
                    t[i] = "Bildwechsel alle " + SECONDS[i] + " Sekunden";
                    if (SECONDS[i] == show.seconds()) cur = i;
                }
                Ui.choose(this, "Diashow", t, cur, i -> {
                    show.setSeconds(SECONDS[i]);
                    Prefs.sp(this).edit().putInt("picSec", SECONDS[i]).apply();
                    show.setPaused(show.paused());
                });
                return true;
            }
            default:
                return super.onKeyDown(k, e);
        }
    }
}
