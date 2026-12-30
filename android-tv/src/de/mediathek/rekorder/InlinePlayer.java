package de.mediathek.rekorder;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.PlaybackException;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import de.mediathek.rekorder.mdk.Node;

import java.util.Locale;

/**
 * Video im rechten Bereich der Startseite. Der Player liegt über der Oberfläche genau auf dem Platzhalter (stage) und wird
 * fürs Vollbild nur vergrößert, die Wiedergabe läuft dabei weiter. Tagesschau: ExoPlayer; YouTube: offizieller
 * eingebetteter YouTube-Player (WebView). Den Tastenfokus behält immer die Liste.
 */
final class InlinePlayer {
    private final HomeActivity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout box, video;
    private TextView bar, message;
    private ExoPlayer exo;
    private WebView web;
    private Node.Media media;
    private View stage;
    private Runnable stopped;
    private boolean full, paused;
    /** Zuletzt gemeldete Stelle und Länge (Sekunden); YouTube meldet sie aus der Seite. */
    private double pos, dur;
    private long seekTo = -1;
    private int gen;

    InlinePlayer(HomeActivity a) { this.a = a; }

    boolean active() { return media != null; }

    /** Läuft gerade ein Video (nicht angehalten)? Bei YouTube unbekannt, daher ja. */
    boolean running() { return media != null && (web != null || exo != null && exo.getPlayWhenReady() && exo.getPlaybackState() != androidx.media3.common.Player.STATE_ENDED); }

    boolean full() { return full; }

    Node.Media media() { return media; }

    void start(View stage, Node.Media m, Runnable stopped) {
        stop();
        AudioService.stop();
        media = m;
        this.stage = stage;
        this.stopped = stopped;
        paused = false;
        pos = dur = 0;
        seekTo = -1;
        gen++;
        box = new FrameLayout(a);
        box.setBackgroundColor(Color.BLACK);
        box.setFocusable(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        video = new FrameLayout(a);
        box.addView(video, new FrameLayout.LayoutParams(-1, -1));
        message = Ui.text(a, "Lädt …", 15, Color.WHITE, false);
        message.setGravity(Gravity.CENTER);
        message.setPadding(Ui.dp(a, 12), Ui.dp(a, 6), Ui.dp(a, 12), Ui.dp(a, 6));
        box.addView(message, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        bar = Ui.line(a, 14, Color.WHITE, false);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xCC000000);
        bar.setPadding(Ui.dp(a, 24), 0, Ui.dp(a, 24), 0);
        bar.setVisibility(View.GONE);
        box.addView(bar, new FrameLayout.LayoutParams(-1, Ui.dp(a, 34), Gravity.BOTTOM));
        ViewGroup root = a.findViewById(android.R.id.content);
        root.addView(box, new FrameLayout.LayoutParams(1, 1));
        stage.addOnLayoutChangeListener(moved);
        stage.post(this::place);
        a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (m.youtube != null) youtube(m.youtube); else exo(m.url);
        h.post(tick);
    }

    void stop() {
        if (media == null) return;
        media = null;
        gen++;
        full = false;
        h.removeCallbacksAndMessages(null);
        stage.removeOnLayoutChangeListener(moved);
        if (exo != null) { exo.release(); exo = null; }
        if (web != null) {
            web.stopLoading();
            web.loadUrl("about:blank");
            video.removeView(web);
            web.destroy();
            web = null;
        }
        ((ViewGroup) box.getParent()).removeView(box);
        if (!AudioService.active()) a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Runnable r = stopped;
        stopped = null;
        if (r != null) r.run();
    }

    // ------------------------------------------------------------------ Lage

    private final View.OnLayoutChangeListener moved = (v, l, t, r, b, ol, ot, or, ob) -> h.post(this::place);

    /** Auf den Platzhalter legen bzw. im Vollbild den ganzen Bildschirm füllen. */
    private void place() {
        if (media == null) return;
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) box.getLayoutParams();
        if (full) {
            p.width = p.height = -1;
            p.leftMargin = p.topMargin = 0;
        } else {
            int[] s = new int[2], o = new int[2];
            stage.getLocationInWindow(s);
            ((View) box.getParent()).getLocationInWindow(o);
            p.width = Math.max(1, stage.getWidth());
            p.height = Math.max(1, stage.getHeight());
            p.leftMargin = s[0] - o[0];
            p.topMargin = s[1] - o[1];
        }
        p.gravity = Gravity.TOP | Gravity.LEFT;
        box.setLayoutParams(p);
        // Der YouTube-Player wird nie verdeckt: im Vollbild steht die Leiste unter dem Bild
        FrameLayout.LayoutParams v = (FrameLayout.LayoutParams) video.getLayoutParams();
        v.bottomMargin = full && web != null ? Ui.dp(a, 34) : 0;
        video.setLayoutParams(v);
        showBar();
    }

    void setFull(boolean on) {
        if (media == null || full == on) return;
        full = on;
        place();
    }

    // ------------------------------------------------------------------ Tagesschau: ExoPlayer

    private void exo(String url) {
        PlayerActivity.AspectFrame frame = new PlayerActivity.AspectFrame(a);
        View surface = PlayerActivity.videoView(a);
        frame.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        video.addView(frame, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        exo = PlayerActivity.newPlayer(a);
        PlayerActivity.showOn(exo, surface);
        exo.addListener(new androidx.media3.common.Player.Listener() {
            @Override public void onVideoSizeChanged(VideoSize s) {
                if (s.width > 0 && s.height > 0) frame.setRatio(s.width * s.pixelWidthHeightRatio / s.height);
            }

            @Override public void onPlaybackStateChanged(int st) {
                message.setVisibility(st == androidx.media3.common.Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
                if (st == androidx.media3.common.Player.STATE_ENDED) h.post(InlinePlayer.this::stop);
            }

            @Override public void onPlayerError(PlaybackException e) { fail("Das Video ist gerade nicht abspielbar (" + e.getErrorCodeName().replace("ERROR_CODE_", "") + ")."); }
        });
        exo.setMediaSource(PlayerActivity.source(url));
        exo.prepare();
        exo.setPlayWhenReady(true);
    }

    private void fail(String text) {
        if (media == null) return;
        message.setText(text + "\n\nZurück: schließen");
        message.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ YouTube: eingebetteter Player

    /** Meldungen aus der Seite (kommen in einem anderen Thread an). */
    private final class Bridge {
        private final int mine = gen;

        private void ui(Runnable r) { h.post(() -> { if (mine == gen && media != null) r.run(); }); }

        @JavascriptInterface public void state(int s) {
            ui(() -> {
                if (s == 1 || s == 2 || s == 3) message.setVisibility(View.GONE);
                if (s == 1) paused = false;
                if (s == 2) paused = true;
                if (s == 0) stop();
                else showBar();
            });
        }

        @JavascriptInterface public void time(double p, double d) { ui(() -> { pos = p; dur = d; }); }

        @JavascriptInterface public void error(int code) {
            ui(() -> fail(code == 101 || code == 150 || code == 153 ? "Der Anbieter erlaubt dieses Video nur auf YouTube selbst.\nOK lang in der Liste: in der YouTube-App öffnen."
                    : code == 100 ? "Das Video gibt es nicht mehr." : "YouTube kann das Video nicht abspielen (Fehler " + code + ")."));
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    private void youtube(String id) {
        if (!id.matches("[\\w-]{6,20}")) { fail("Ungültige Video-Kennung."); return; }
        try {
            web = new WebView(a);
        } catch (Throwable e) { // WebView fehlt oder wird gerade aktualisiert
            fail("Webansicht nicht verfügbar.");
            return;
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            // Aus dem Player heraus keine anderen Seiten öffnen
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame(); }

            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
                h.post(InlinePlayer.this::stop); // zu wenig Speicher: nur das Video beenden, nicht die App
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "App");
        video.addView(web, new FrameLayout.LayoutParams(-1, -1));
        // YouTube verlangt eine Herkunft: üblich ist die App-Kennung als Adresse
        String origin = "https://" + a.getPackageName();
        web.loadDataWithBaseURL(origin, "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<meta name='referrer' content='strict-origin-when-cross-origin'>"
                + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p,iframe{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style></head>"
                + "<body><div id='p'></div><script>var p,ok=false;"
                + "function onYouTubeIframeAPIReady(){p=new YT.Player('p',{host:'https://www.youtube-nocookie.com',videoId:'" + id + "',width:'100%',height:'100%',"
                + "playerVars:{autoplay:1,playsinline:1,rel:0,fs:0,hl:'de'" + (Prefs.captions(a) ? ",cc_load_policy:1,cc_lang_pref:'de'" : "") + ",origin:'" + origin + "'},"
                + "events:{onReady:function(e){ok=true;cc();e.target.playVideo()},onApiChange:cc,onStateChange:function(e){if(e.data==1)cc();App.state(e.data)},onError:function(e){App.error(e.data)}}})}"
                + "setInterval(function(){if(ok)App.time(p.getCurrentTime()||0,p.getDuration()||0)},500);"
                // YouTube schaltet Untertitel je nach Video und Gerät von selbst ein: das Untertitel-Modul entladen, sobald es sich meldet
                + "var capt=" + Prefs.captions(a) + ";function cc(){try{if(capt)p.loadModule('captions');else{p.setOption('captions','track',{});p.unloadModule('captions')}}catch(e){}}"
                + "function toggle(){if(ok){if(p.getPlayerState()==1)p.pauseVideo();else p.playVideo()}}"
                + "function go(t){if(ok)p.seekTo(t,true)}"
                + "</script><script src='https://www.youtube.com/iframe_api' onerror='App.error(-1)'></script></body></html>", "text/html", "UTF-8", null);
    }

    // ------------------------------------------------------------------ Bedienung

    /** Untertitel bei YouTube an/aus; gilt sofort und für alle weiteren Videos. */
    void captions(boolean on) {
        Prefs.sp(a).edit().putBoolean("ytCaptions", on).apply();
        if (web != null) web.evaluateJavascript("capt=" + on + ";cc();" + (on ? "p.setOption('captions','track',{languageCode:'de'})" : ""), null);
    }

    private void toggle() {
        if (exo != null) {
            paused = exo.getPlayWhenReady();
            exo.setPlayWhenReady(!paused);
        } else if (web != null) {
            web.evaluateJavascript("toggle()", null);
        }
        flash();
    }

    /** Mehrere Tastendrücke sammeln und dann einmal springen. */
    private void seek(int sec) {
        if (media.live || dur <= 0) return;
        double from = seekTo >= 0 ? seekTo : pos;
        seekTo = Math.round(Math.max(0, Math.min(dur - 1, from + sec)));
        h.removeCallbacks(commit);
        h.postDelayed(commit, 500);
        flash();
    }

    private final Runnable commit = () -> {
        if (seekTo < 0) return;
        if (exo != null) exo.seekTo(seekTo * 1000);
        else if (web != null) web.evaluateJavascript("go(" + seekTo + ")", null);
        pos = seekTo;
        seekTo = -1;
    };

    private long barUntil;

    private void flash() {
        barUntil = System.currentTimeMillis() + 4000;
        showBar();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (exo != null) {
                pos = exo.getCurrentPosition() / 1000.0;
                long d = exo.getDuration();
                dur = d > 0 ? d / 1000.0 : 0;
            }
            showBar();
            h.postDelayed(this, 500);
        }
    };

    private void showBar() {
        if (media == null) return;
        boolean on = full && (web != null || paused || System.currentTimeMillis() < barUntil);
        bar.setVisibility(on ? View.VISIBLE : View.GONE);
        if (!on) return;
        bar.setText((paused ? "❚❚  " : "▶  ") + (media.live ? "LIVE" : time(seekTo >= 0 ? seekTo : pos) + (dur > 0 ? " / " + time(dur) : ""))
                + "      " + media.title + "      OK: Pause   " + (media.live ? "" : "◄ ►: 10 s   ") + "Zurück: kleines Bild");
    }

    private static String time(double sec) {
        long s = Math.round(sec);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** Tasten im Vollbild; Lautstärke usw. bleiben beim System. */
    boolean key(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        int k = e.getKeyCode();
        switch (k) {
            case KeyEvent.KEYCODE_BACK:
                if (!down) setFull(false);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down && e.getRepeatCount() == 0) toggle();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) seek(e.getRepeatCount() > 6 ? -30 : -10); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) seek(e.getRepeatCount() > 6 ? 30 : 10); return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: if (down) flash(); return true;
            case KeyEvent.KEYCODE_CAPTIONS:
                if (down && web != null && e.getRepeatCount() == 0) captions(!Prefs.captions(a));
                return true;
            default: return down && mediaKey(k);
        }
    }

    /** Wiedergabetasten der Fernbedienung (auch im kleinen Bild). */
    boolean mediaKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: toggle(); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY: if (paused) toggle(); return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: if (!paused) toggle(); return true;
            case KeyEvent.KEYCODE_MEDIA_STOP: stop(); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: seek(30); return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND: seek(-30); return true;
            default: return false;
        }
    }
}
