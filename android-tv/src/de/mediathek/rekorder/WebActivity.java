package de.mediathek.rekorder;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Webseite eines RSS-Links anzeigen (Android WebView = Chromium).
 * ▲▼ scrollen, Kanal ▲▼ seitenweise, ◄ ► Links anspringen (D-Pad-Navigation der Seite), OK öffnen,
 * Zurück: vorige Seite bzw. schließen, Menü/▼ lang: Schrift größer/kleiner.
 */
public class WebActivity extends BaseActivity {
    static final String URL = "url", TITLE = "title";

    static void open(android.app.Activity a, String title, String url) {
        a.startActivity(new Intent(a, WebActivity.class).putExtra(URL, url).putExtra(TITLE, title));
    }

    static final String FULL = "full";

    /** Webseite auf dem ganzen Bildschirm, ohne Kopfzeile. */
    static void openFull(android.app.Activity a, String url) {
        a.startActivity(new Intent(a, WebActivity.class).putExtra(URL, url).putExtra(FULL, true));
    }

    private boolean full;
    /** Video der Seite im Vollbild (Vollbild-Knopf im Videoplayer). */
    private View video;
    private WebChromeClient.CustomViewCallback videoDone;

    private void bars() {
        if (full || video != null) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        else getWindow().getDecorView().setSystemUiVisibility(0);
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) bars();
    }

    private void closeVideo() {
        if (video == null) return;
        ((android.view.ViewGroup) video.getParent()).removeView(video);
        video = null;
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        videoDone.onCustomViewHidden();
        bars();
        web.requestFocus();
    }

    private WebView web;
    private TextView head;
    private ProgressBar bar;
    private int zoom = 100;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String url = getIntent().getStringExtra(URL);
        if (url == null) { finish(); return; }
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Color.BLACK);
        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Ui.SIDEBAR | 0xFF000000);
        top.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        head = Ui.line(this, 14, Ui.TEXT, false);
        head.setText(url);
        top.addView(head, Ui.lp(this, 0, -2, 1, 0, 0, 12, 0));
        top.addView(Ui.text(this, "▲▼ scrollen · ◄► Links · OK öffnen · Menü: Schrift · Zurück", 11, Ui.MUTED, false));
        root.addView(top, Ui.lp(this, -1, -2, 0, 0, 0, 0, 0));
        full = getIntent().getBooleanExtra(FULL, false);
        if (full) {
            top.setVisibility(View.GONE);
            Toast.makeText(this, "Zurück: vorige Seite bzw. schließen      Menü: Schriftgröße", Toast.LENGTH_LONG).show();
        }
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        root.addView(bar, Ui.lp(this, -1, 4, 0, 0, 0, 0, 0));

        FrameLayout box = new FrameLayout(this);
        try {
            web = new WebView(this);
        } catch (Throwable e) { // WebView fehlt oder wird gerade aktualisiert
            Toast.makeText(this, "Webansicht nicht verfügbar: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(zoom);
        web.setBackgroundColor(Color.WHITE);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                return !(u.startsWith("http://") || u.startsWith("https://")); // andere Schemata (mailto …) nicht öffnen
            }

            @Override public void onPageFinished(WebView v, String u) {
                head.setText(v.getTitle() != null && !v.getTitle().isEmpty() ? v.getTitle() : u);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p);
                bar.setVisibility(p < 100 ? View.VISIBLE : full ? View.GONE : View.INVISIBLE);
            }

            @Override public void onShowCustomView(View v, CustomViewCallback cb) {
                if (video != null) { cb.onCustomViewHidden(); return; }
                video = v;
                videoDone = cb;
                v.setBackgroundColor(Color.BLACK);
                addContentView(v, new FrameLayout.LayoutParams(-1, -1));
                getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                v.requestFocus();
                bars();
            }

            @Override public void onHideCustomView() { closeVideo(); }
        });
        box.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.addView(box, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        setContentView(root);
        web.loadUrl(url);
        web.requestFocus();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (web == null || e.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e);
        if (video != null) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) { closeVideo(); return true; }
            return super.dispatchKeyEvent(e);
        }
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_UP: {
                // Chromium scrollt selbst den Bereich mit dem Fokus (auch Dialoge in Frames); dreifach für größere Schritte
                long t = android.os.SystemClock.uptimeMillis();
                for (int i = 0; i < 3; i++) {
                    web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, e.getKeyCode(), i));
                }
                web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, e.getKeyCode(), 0));
                return true;
            }
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                web.pageDown(false);
                return true;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
                web.pageUp(false);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:  // Links der Seite nacheinander anspringen (wie Tab)
                return tab(true);
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return tab(false);
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                enter();
                return true;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_INFO:
                Ui.choose(this, "Schriftgröße der Webseite", new String[]{"75 %", "100 %", "125 %", "150 %", "175 %", "200 %"},
                        Math.max(0, (zoom - 75) / 25), i -> {
                            zoom = 75 + i * 25;
                            web.getSettings().setTextZoom(zoom);
                        });
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (web.canGoBack()) { web.goBack(); return true; }
                finish();
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    /** Fokus auf den nächsten/vorigen Link oder Knopf – wie Tab/Umschalt+Tab, auch in eingebetteten Frames (Cookie-Hinweise). */
    private boolean tab(boolean back) {
        int meta = back ? KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON : 0;
        long t = android.os.SystemClock.uptimeMillis();
        web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB, 0, meta));
        web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_TAB, 0, meta));
        return true;
    }

    private void enter() {
        long t = android.os.SystemClock.uptimeMillis();
        web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0));
        web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0));
    }

    @Override protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
