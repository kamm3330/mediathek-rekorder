package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.extractor.DefaultExtractorsFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Eigener Player (ExoPlayer) mit Bedienung per Fernbedienung. Spult auch in .ts-Dateien und HLS-Streams genau,
 * wo VLC oft nicht kann. ◄ ► spulen (halten = schneller), OK Pause, ▲ Info, ▼ Menü, 0–9 Sprung, Zurück Ende.
 */
public class PlayerActivity extends Activity {
    private static final String URL = "url", TITLE = "title", KEY = "key";
    private static final long HIDE_AFTER = 4000, SEEK_DELAY = 700;

    static void start(Activity a, String url, String title, String key) {
        a.startActivity(new Intent(a, PlayerActivity.class).putExtra(URL, url).putExtra(TITLE, title).putExtra(KEY, key));
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private String url, title, key;
    private AspectFrame frame;
    private SurfaceView surface;
    private LinearLayout bar;
    private TextView tTime, tDur, tCenter, tSubs;
    private ProgressBar progress;
    /** Diashow bei reinem Ton (Radio, Podcast) aus dem Bilder-Ordner. */
    private SlideView slides;
    private boolean slidesTried;
    /** Ziel während des Spulens (-1 = keins); gesprungen wird erst, wenn keine Taste mehr kommt. */
    private long seekTarget = -1;
    /** Position beim (Neu-)Start des Players; -1 = gemerkte Stelle verwenden. */
    private long startPos = -1;
    private boolean ended, swallowBackUp, errorShown, noAudioWarned;
    private int retries;
    private long lastRetry;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        url = getIntent().getStringExtra(URL);
        title = getIntent().getStringExtra(TITLE);
        key = getIntent().getStringExtra(KEY);
        if (url == null) { finish(); return; }
        if (title == null) title = "";
        if (key == null) key = "";
        if (b != null) startPos = b.getLong("pos", -1);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        SleepTimer.track(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        frame = new AspectFrame(this);
        surface = new SurfaceView(this);
        frame.addView(surface, new FrameLayout.LayoutParams(-1, -1));
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        slides = new SlideView(this);
        slides.setCaptions(false);
        slides.setVisibility(View.GONE);
        root.addView(slides, new FrameLayout.LayoutParams(-1, -1));

        tSubs = Ui.text(this, "", 26, Color.WHITE, false);
        tSubs.setGravity(Gravity.CENTER);
        tSubs.setShadowLayer(4, 0, 0, Color.BLACK);
        tSubs.setBackgroundColor(0x99000000);
        tSubs.setPadding(Ui.dp(this, 10), Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 4));
        tSubs.setVisibility(View.GONE);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sp.bottomMargin = Ui.dp(this, 48);
        root.addView(tSubs, sp);

        tCenter = Ui.text(this, "", 30, Color.WHITE, true);
        tCenter.setGravity(Gravity.CENTER);
        tCenter.setBackground(Ui.shape(this, 0xCC1B2530, 0));
        tCenter.setPadding(Ui.dp(this, 28), Ui.dp(this, 14), Ui.dp(this, 28), Ui.dp(this, 14));
        tCenter.setVisibility(View.GONE);
        root.addView(tCenter, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        bar = Ui.col(this);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xEE000000, 0x00000000}));
        bar.setPadding(Ui.dp(this, 40), Ui.dp(this, 50), Ui.dp(this, 40), Ui.dp(this, 22));
        TextView tTitle = Ui.line(this, 22, Color.WHITE, true);
        tTitle.setText(title);
        bar.addView(tTitle, Ui.lp(this, -1, -2, 0, 0, 0, 0, 8));
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        tTime = Ui.text(this, "0:00", 17, Color.WHITE, true);
        row.addView(tTime, Ui.lp(this, -2, -2, 0, 0, 0, 14, 0));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        progress.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0x88FFFFFF));
        row.addView(progress, Ui.lp(this, 0, 10, 1, 0, 0, 14, 0));
        tDur = Ui.text(this, "", 17, Color.WHITE, true);
        row.addView(tDur);
        bar.addView(row);
        bar.addView(Ui.text(this, "OK: Pause/Weiter   ◄ ►: spulen (halten = schneller)   0–9: Sprung zu 0–90 %   "
                + "▲: Info   ▼: Menü (Tonspur, Untertitel, Bild)   Zurück: Ende", 13, Ui.MUTED, false), Ui.lp(this, -1, -2, 0, 0, 8, 0, 0));
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        if (url != null) create();
        if (slides.getVisibility() == View.VISIBLE) slides.resume();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (slides != null) slides.release();
        SleepTimer.untrack(this);
    }

    /** Nur Ton: Bilder aus dem Bilder-Ordner (mit Unterordnern) gemischt als Diashow zeigen. */
    private void startSlides() {
        slidesTried = true;
        int sec = Prefs.slideSeconds(this);
        if (sec <= 0 || !Prefs.hasPics(this)) return;
        Pics.all(this, Pics.root(this), new Pics.Done<List<Pics.Entry>>() {
            @Override public void ok(List<Pics.Entry> r) {
                if (!Ui.alive(PlayerActivity.this) || r.isEmpty()) return;
                slides.setSeconds(sec);
                slides.setPics(r, -1);
                slides.setVisibility(View.VISIBLE);
                slides.start();
            }

            @Override public void fail(String msg) {
                if (Ui.alive(PlayerActivity.this))
                    Toast.makeText(PlayerActivity.this, "Diashow: " + msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override protected void onStop() {
        super.onStop();
        release();
        slides.stop();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (player != null) b.putLong("pos", player.getCurrentPosition());
        else if (startPos >= 0) b.putLong("pos", startPos);
    }

    // ------------------------------------------------------------------ Player

    private static boolean isHls(String u) {
        return u.split("[?#]")[0].toLowerCase(Locale.ROOT).endsWith(".m3u8");
    }

    private void create() {
        long pos = startPos;
        if (pos < 0) {
            pos = Prefs.resume(this, key);
            if (pos > 0) Toast.makeText(this, "Fortgesetzt bei " + time(pos) + "  ·  ▼ Menü: Von vorn", Toast.LENGTH_LONG).show();
        }
        // Kleinerer Puffer als üblich: Fernseher haben wenig Speicher
        DefaultLoadControl lc = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(15000, 40000, 1500, 3000)
                .setTargetBufferBytes(48 * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false).build();
        // Ton, den der Fernseher nicht selbst kann (MP2 und AC-3 aus DVB-Aufnahmen), dekodiert FFmpeg in Software
        DefaultRenderersFactory rf = new DefaultRenderersFactory(this).setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON);
        player = new ExoPlayer.Builder(this, rf).setLoadControl(lc)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true).build();
        // Untertitel sind zu Beginn immer aus; einschalten über ▼ Menü → Untertitel
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setPreferredAudioLanguage("de").setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build());
        player.setVideoSurfaceView(surface);
        player.addListener(listener);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(15000).setReadTimeoutMs(30000)
                .setUserAgent("Mozilla/5.0 (Linux; Android) MediathekRekorder");
        MediaItem item = MediaItem.fromUri(url);
        MediaSource src = isHls(url) ? new HlsMediaSource.Factory(http).createMediaSource(item)
                : new ProgressiveMediaSource.Factory(http, new DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true))
                        .createMediaSource(item);
        if (pos > 0) player.setMediaSource(src, pos);
        else player.setMediaSource(src);
        player.prepare();
        player.setPlayWhenReady(true);
        showBar();
    }

    private void release() {
        h.removeCallbacksAndMessages(null);
        if (player == null) return;
        if (seekTarget >= 0) commitSeek();
        long pos = player.getCurrentPosition(), dur = player.getDuration();
        startPos = pos;
        if (!ended && !player.isCurrentMediaItemLive()) {
            boolean known = dur != C.TIME_UNSET && dur > 0;
            if (known && pos > dur - 120000) Prefs.setResume(this, key, 0);
            else if (pos > 60000) Prefs.setResume(this, key, pos);
        }
        player.release();
        player = null;
    }

    private final androidx.media3.common.Player.Listener listener = new androidx.media3.common.Player.Listener() {
        @Override public void onPlaybackStateChanged(int st) {
            if (st == androidx.media3.common.Player.STATE_BUFFERING) {
                h.postDelayed(showLoading, 400);
            } else {
                h.removeCallbacks(showLoading);
                if (seekTarget < 0 && player != null && player.getPlayWhenReady()) tCenter.setVisibility(View.GONE);
            }
            if (st == androidx.media3.common.Player.STATE_READY) retries = 0;
            if (st == androidx.media3.common.Player.STATE_ENDED) {
                ended = true;
                Prefs.setResume(PlayerActivity.this, key, 0);
                finish();
                SleepTimer.playbackEnded(PlayerActivity.this);
            }
            update();
        }

        @Override public void onIsPlayingChanged(boolean playing) {
            if (player == null) return;
            if (!player.getPlayWhenReady()) {
                center("❚❚  Pause");
                showBar();
            } else if (seekTarget < 0 && player.getPlaybackState() == androidx.media3.common.Player.STATE_READY) {
                tCenter.setVisibility(View.GONE);
            }
            update();
        }

        @Override public void onVideoSizeChanged(VideoSize v) {
            if (v.width > 0 && v.height > 0) frame.setRatio(v.width * v.pixelWidthHeightRatio / v.height);
        }

        @Override public void onCues(CueGroup g) {
            StringBuilder s = new StringBuilder();
            for (Cue c : g.cues) {
                if (c.text == null) continue; // Bild-Untertitel (DVB) werden nicht angezeigt
                if (s.length() > 0) s.append('\n');
                s.append(c.text);
            }
            tSubs.setText(s);
            tSubs.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
        }

        @Override public void onPlayerError(PlaybackException e) { error(e); }

        /** Ton vorhanden, aber keine Spur abspielbar -> Hinweis statt stiller Wiedergabe. */
        @Override public void onTracksChanged(Tracks t) {
            if (!slidesTried && !t.getGroups().isEmpty() && t.containsType(C.TRACK_TYPE_AUDIO) && !t.containsType(C.TRACK_TYPE_VIDEO))
                startSlides();
            if (noAudioWarned || !t.containsType(C.TRACK_TYPE_AUDIO) || t.isTypeSelected(C.TRACK_TYPE_AUDIO)) return;
            noAudioWarned = true;
            StringBuilder f = new StringBuilder();
            for (Tracks.Group g : t.getGroups()) {
                if (g.getType() != C.TRACK_TYPE_AUDIO) continue;
                String m = g.getTrackFormat(0).sampleMimeType;
                if (m != null && f.indexOf(m) < 0) f.append(f.length() > 0 ? ", " : "").append(m.replace("audio/", ""));
            }
            Toast.makeText(PlayerActivity.this, "Kein abspielbarer Ton (" + f + ") – ▼ Menü: Mit VLC öffnen", Toast.LENGTH_LONG).show();
        }
    };

    private final Runnable showLoading = () -> { if (seekTarget < 0) center("Lädt …"); };

    private void error(PlaybackException e) {
        if (player == null) return;
        if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition();
            player.prepare();
            return;
        }
        // Netzwerk-Aussetzer: bis zu zweimal an derselben Stelle neu ansetzen
        boolean io = e.errorCode >= 2000 && e.errorCode < 3000;
        long now = System.currentTimeMillis();
        if (now - lastRetry > 60000) retries = 0;
        if (io && retries < 2) {
            retries++;
            lastRetry = now;
            center("Verbindung unterbrochen – neuer Versuch …");
            player.prepare();
            return;
        }
        if (errorShown || !Ui.alive(this)) return;
        errorShown = true;
        tCenter.setVisibility(View.GONE);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Wiedergabe nicht möglich")
                .setMessage(explain(e) + "\n\n(" + e.getErrorCodeName() + ")")
                .setPositiveButton("Mit VLC öffnen", (x, w) -> {
                    long pos = player != null ? player.getCurrentPosition() : 0;
                    if (pos > 60000) Prefs.setResume(this, key, pos);
                    ended = true; // Position nicht mehr überschreiben
                    Player.vlc(this, url, title, key);
                    finish();
                })
                .setNegativeButton("Schließen", (x, w) -> finish())
                .setOnCancelListener(x -> finish()).create();
        d.show();
    }

    private static String explain(PlaybackException e) {
        switch (e.errorCode) {
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
                return "Keine Verbindung zum Server oder Zeitüberschreitung.";
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
            case PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND:
                return "Der Server liefert die Datei nicht (mehr) aus.";
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
                return "Dieses Dateiformat kann der eigene Player nicht lesen. VLC kann es eventuell.";
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES:
                return "Der Fernseher kann dieses Video- oder Tonformat nicht wiedergeben. VLC kann es eventuell.";
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED:
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED:
                return "Die Tonausgabe ist fehlgeschlagen.";
            default:
                String m = e.getMessage();
                return m == null || m.isEmpty() ? "Unbekannter Fehler." : m;
        }
    }

    // ------------------------------------------------------------------ Anzeige

    private static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format(Locale.GERMAN, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.GERMAN, "%d:%02d", s / 60, s % 60);
    }

    private void center(String t) {
        tCenter.setText(t);
        tCenter.setVisibility(View.VISIBLE);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            if (bar.getVisibility() == View.VISIBLE) h.postDelayed(this, 500);
        }
    };

    private final Runnable hide = () -> {
        if (player != null && player.getPlayWhenReady() && seekTarget < 0) bar.setVisibility(View.GONE);
    };

    private void showBar() {
        bar.setVisibility(View.VISIBLE);
        h.removeCallbacks(tick);
        h.post(tick);
        h.removeCallbacks(hide);
        h.postDelayed(hide, HIDE_AFTER);
    }

    private void update() {
        if (player == null) return;
        long dur = player.getDuration();
        long pos = seekTarget >= 0 ? seekTarget : player.getCurrentPosition();
        boolean known = dur != C.TIME_UNSET && dur > 0;
        tTime.setText(time(pos));
        tDur.setText(player.isCurrentMediaItemLive() ? "LIVE" : known ? time(dur) : "");
        progress.setProgress(known ? (int) (pos * 1000 / dur) : 0);
        progress.setSecondaryProgress(known ? (int) (player.getBufferedPosition() * 1000 / dur) : 0);
    }

    // ------------------------------------------------------------------ Tasten

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (player == null) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode(), rc = e.getRepeatCount();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && rc == 0;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_SPACE:
                if (first) togglePause();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                if (first) { if (seekTarget >= 0) commitSeek(); player.play(); showBar(); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (first) player.pause();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (down) nudge(-step(rc, false));
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (down) nudge(step(rc, true));
                return true;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                if (first) nudge(5 * 60000);
                return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                if (first) nudge(-5 * 60000);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_INFO:
                if (first) {
                    if (bar.getVisibility() == View.VISIBLE && player.getPlayWhenReady()) bar.setVisibility(View.GONE);
                    else showBar();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_MENU:
                if (first) menu();
                return true;
            case KeyEvent.KEYCODE_BACK:
                // Laufendes Spulen abbrechen statt den Player zu schließen
                if (first && seekTarget >= 0) {
                    h.removeCallbacks(commit);
                    seekTarget = -1;
                    tCenter.setVisibility(View.GONE);
                    swallowBackUp = true;
                    update();
                    return true;
                }
                if (!down && swallowBackUp) { swallowBackUp = false; return true; }
                return super.dispatchKeyEvent(e);
            default:
                if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) {
                    if (first) jumpPercent((k - KeyEvent.KEYCODE_0) * 10);
                    return true;
                }
                return super.dispatchKeyEvent(e);
        }
    }

    /** Schrittweite: einzeln 10 s zurück / 30 s vor; gehalten immer größer. */
    private static long step(int repeat, boolean forward) {
        if (repeat < 10) return forward ? 30000 : 10000;
        if (repeat < 40) return 30000;
        if (repeat < 80) return 60000;
        return 180000;
    }

    private long clamp(long t) {
        long dur = player.getDuration();
        if (dur != C.TIME_UNSET && dur > 0) t = Math.min(t, Math.max(0, dur - 2000));
        return Math.max(0, t);
    }

    private void nudge(long delta) {
        if (!player.isCurrentMediaItemSeekable()) {
            center("Spulen hier nicht möglich");
            h.postDelayed(() -> { if (seekTarget < 0) tCenter.setVisibility(View.GONE); }, 1500);
            return;
        }
        long base = seekTarget >= 0 ? seekTarget : player.getCurrentPosition();
        seekTarget = clamp(base + delta);
        long diff = seekTarget - player.getCurrentPosition();
        center((diff >= 0 ? "»  " : "«  ") + time(seekTarget) + "   (" + (diff >= 0 ? "+" : "−") + time(Math.abs(diff)) + ")");
        showBar();
        update();
        h.removeCallbacks(commit);
        h.postDelayed(commit, SEEK_DELAY);
    }

    private final Runnable commit = this::commitSeek;

    private void commitSeek() {
        h.removeCallbacks(commit);
        if (player == null || seekTarget < 0) return;
        player.seekTo(seekTarget);
        seekTarget = -1;
        if (player.getPlayWhenReady()) tCenter.setVisibility(View.GONE);
        else center("❚❚  Pause");
        showBar();
    }

    private void jumpPercent(int pct) {
        long dur = player.getDuration();
        if (dur == C.TIME_UNSET || dur <= 0 || !player.isCurrentMediaItemSeekable()) return;
        nudge(dur * pct / 100 - (seekTarget >= 0 ? seekTarget : player.getCurrentPosition()));
    }

    private void togglePause() {
        if (seekTarget >= 0) commitSeek();
        if (player.getPlaybackState() == androidx.media3.common.Player.STATE_ENDED) return;
        if (player.getPlayWhenReady()) player.pause();
        else {
            player.play();
            tCenter.setVisibility(View.GONE);
        }
        showBar();
    }

    // ------------------------------------------------------------------ Menü

    private void menu() {
        if (seekTarget >= 0) commitSeek();
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        List<Tracks.Group> audio = groups(C.TRACK_TYPE_AUDIO), text = groups(C.TRACK_TYPE_TEXT);
        if (count(audio) > 1) {
            names.add("Tonspur: " + selected(audio, "–") + " …");
            acts.add(() -> pickTrack(C.TRACK_TYPE_AUDIO, audio));
        }
        if (count(text) > 0) {
            names.add("Untertitel: " + selected(text, "aus") + " …");
            acts.add(() -> pickTrack(C.TRACK_TYPE_TEXT, text));
        }
        names.add("Bild: " + (frame.zoom ? "Zoom (füllt den Schirm)" : "Einpassen (ganzes Bild)") + " – umschalten");
        acts.add(() -> frame.setZoom(!frame.zoom));
        if (player.isCurrentMediaItemSeekable() && !player.isCurrentMediaItemLive()) {
            names.add("Von vorn beginnen");
            acts.add(() -> { player.seekTo(0); player.play(); showBar(); });
        }
        names.add("Mit VLC öffnen");
        acts.add(() -> {
            long pos = player.getCurrentPosition();
            if (pos > 60000 && !player.isCurrentMediaItemLive()) Prefs.setResume(this, key, pos);
            ended = true;
            Player.vlc(this, url, title, key);
            finish();
        });
        names.add("Wiedergabe beenden");
        acts.add(this::finish);
        names.add("Schließen");
        acts.add(() -> { });
        Ui.menu(this, title, names.toArray(new String[0]), i -> acts.get(i).run());
    }

    private List<Tracks.Group> groups(int type) {
        List<Tracks.Group> r = new ArrayList<>();
        if (player == null) return r;
        for (Tracks.Group g : player.getCurrentTracks().getGroups()) if (g.getType() == type) r.add(g);
        return r;
    }

    private static int count(List<Tracks.Group> gs) {
        int n = 0;
        for (Tracks.Group g : gs) for (int i = 0; i < g.length; i++) if (g.isTrackSupported(i)) n++;
        return n;
    }

    private static String selected(List<Tracks.Group> gs, String none) {
        for (Tracks.Group g : gs) for (int i = 0; i < g.length; i++) if (g.isTrackSelected(i)) return describe(g.getTrackFormat(i), -1);
        return none;
    }

    private static String describe(Format f, int n) {
        StringBuilder s = new StringBuilder();
        if (!TextUtils.isEmpty(f.label)) s.append(f.label);
        else if (!TextUtils.isEmpty(f.language) && !"und".equals(f.language))
            s.append(new Locale(f.language).getDisplayLanguage(Locale.GERMAN));
        else s.append(n >= 0 ? "Spur " + (n + 1) : "Spur");
        if ((f.roleFlags & C.ROLE_FLAG_DESCRIBES_VIDEO) != 0) s.append(" (Hörfassung)");
        if (f.channelCount == 2) s.append(" · Stereo");
        else if (f.channelCount == 6) s.append(" · 5.1");
        else if (f.channelCount > 0 && f.channelCount != 1) s.append(" · ").append(f.channelCount).append(" Kanäle");
        String m = f.sampleMimeType == null ? "" : f.sampleMimeType;
        if (m.contains("eac3")) s.append(" · E-AC-3");
        else if (m.contains("ac3")) s.append(" · AC-3");
        else if (m.contains("mpeg-L2") || m.contains("mpeg-L1")) s.append(" · MP2");
        return s.toString();
    }

    private void pickTrack(int type, List<Tracks.Group> gs) {
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        int sel = 0, n = 0;
        if (type == C.TRACK_TYPE_TEXT) {
            names.add("Aus");
            acts.add(() -> player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(type).setTrackTypeDisabled(type, true).build()));
        }
        for (Tracks.Group g : gs) {
            for (int i = 0; i < g.length; i++) {
                if (!g.isTrackSupported(i)) continue;
                if (g.isTrackSelected(i)) sel = names.size();
                names.add(describe(g.getTrackFormat(i), n++));
                final int idx = i;
                acts.add(() -> player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(type, false)
                        .setOverrideForType(new TrackSelectionOverride(g.getMediaTrackGroup(), idx)).build()));
            }
        }
        Ui.choose(this, type == C.TRACK_TYPE_AUDIO ? "Tonspur" : "Untertitel", names.toArray(new String[0]), sel,
                i -> { if (player != null) acts.get(i).run(); });
    }

    // ------------------------------------------------------------------ Bildfläche im richtigen Seitenverhältnis

    static final class AspectFrame extends FrameLayout {
        private float ratio;
        boolean zoom;

        AspectFrame(Context c) { super(c); }

        void setRatio(float r) {
            if (Math.abs(r - ratio) < 0.001f) return;
            ratio = r;
            requestLayout();
        }

        void setZoom(boolean z) {
            zoom = z;
            requestLayout();
        }

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), hgt = MeasureSpec.getSize(hs);
            if (ratio <= 0 || w == 0 || hgt == 0) { super.onMeasure(ws, hs); return; }
            int vw = w, vh = Math.round(w / ratio);
            if (zoom ? vh < hgt : vh > hgt) { vh = hgt; vw = Math.round(hgt * ratio); }
            super.onMeasure(MeasureSpec.makeMeasureSpec(vw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(vh, MeasureSpec.EXACTLY));
        }
    }
}
