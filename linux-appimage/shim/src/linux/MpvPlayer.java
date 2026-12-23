package linux;

import android.os.Handler;
import android.view.SurfaceView;
import androidx.media3.common.*;
import androidx.media3.common.text.*;
import androidx.media3.exoplayer.source.MediaSource;
import java.awt.Canvas;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** Player-Funktionen von ExoPlayer, soweit die App sie benutzt; Bild und Ton macht ein eigener mpv-Prozess (JSON-IPC). */
public class MpvPlayer {
    private static int count;
    private static final boolean TRACE = System.getenv("MR_TRACE") != null;
    private static final List<MpvPlayer> ALL = new ArrayList<>();
    static { Runtime.getRuntime().addShutdownHook(new Thread(() -> { synchronized (ALL) { for (MpvPlayer p : ALL) { if (p.proc != null) p.proc.destroy(); p.clean(); } } }));
        // Reste abgestürzter Läufe entfernen
        for (File d : new File[]{App.runtime().toFile(), new File("/dev/shm")}) {
            File[] l = d.listFiles((x, n) -> n.matches("(mpv|mr|hls|ut)-\\d+-.*"));
            if (l != null) for (File f : l) if (ProcessHandle.of(Long.parseLong(f.getName().split("-")[1])).isEmpty()) f.delete();
        } }

    private final Handler h = new Handler();
    private final List<Player.Listener> ls = new ArrayList<>();
    private final int bytes, no = ++count;
    private final Path sock = App.runtime().resolve("mpv-" + ProcessHandle.current().pid() + "-" + no), shm = Paths.get(Files.isWritable(Paths.get("/dev/shm")) ? "/dev/shm" : App.runtime().toString(), "mr-" + ProcessHandle.current().pid() + "-" + no + "-");
    private java.lang.Process proc;
    private SocketChannel ch;
    private int gen;
    private boolean released;

    private MediaSource src;
    private long startMs = -1;
    private int state = Player.STATE_IDLE;
    private boolean play, isPlaying, loaded, seekable, cachePause, seeking, sawError;
    private double time, dur, cacheTime;
    private int crashes;
    private long lastCrash;
    private Tracks tracks = new Tracks(Collections.emptyList());
    private JSONArray rawTracks = new JSONArray();
    private TrackSelectionParameters params = new TrackSelectionParameters();
    private int vw, vh, dw, dh;
    private String icy;

    /** Livestream (HLS): Fenster und wo darin mpv begonnen hat. */
    private LiveHls live;
    private LiveHls hls;
    private double liveBase, liveFirst = Double.NaN;

    private SurfaceView surface;
    private Canvas canvas;
    private boolean picture;
    private int slot;
    private boolean overlayOn;

    protected MpvPlayer(int bytes) { this.bytes = bytes; synchronized (ALL) { ALL.add(this); } }

    // ---------------------------------------------------------------- Schnittstelle wie ExoPlayer

    public void addListener(Player.Listener l) { ls.add(l); }
    public void setWakeMode(int m) { }
    public void setVideoSurfaceView(SurfaceView v) { surface = v; v.player = this; App.players.add(this); }
    public void setMediaSource(MediaSource s) { src = s; startMs = -1; }
    public void setMediaSource(MediaSource s, long pos) { src = s; startMs = pos; }
    public void setVolume(float v) { }
    public int getPlaybackState() { return state; }
    public boolean getPlayWhenReady() { return play; }
    public boolean isPlaying() { return isPlaying; }
    public void play() { setPlayWhenReady(true); }
    public void pause() { setPlayWhenReady(false); }
    public void setPlayWhenReady(boolean p) {
        if (play == p) return;
        play = p;
        if (loaded) cmd("set_property", "pause", !p);
        for (Player.Listener l : copy()) l.onPlayWhenReadyChanged(p, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST);
        playing();
    }
    public TrackSelectionParameters getTrackSelectionParameters() { return params; }
    public void setTrackSelectionParameters(TrackSelectionParameters p) { params = p; if (loaded) applyTracks(false); }
    public Tracks getCurrentTracks() { return tracks; }
    public boolean isCurrentMediaItemLive() { return live != null && live.live || src != null && !src.hls && loaded && dur <= 0; }
    public boolean isCurrentMediaItemSeekable() { return live != null && live.live ? live.window > 3 * live.target + 10 : loaded && seekable && dur > 0; }

    private double sinceLoad() { return (System.nanoTime() - live.at) / 1e9; }
    /** Weglaufen des Fensteranfangs seit dem Laden der Liste. */
    private double slid() { return live.event ? 0 : sinceLoad(); }

    public long getCurrentPosition() {
        if (live != null && live.live) {
            double p = liveBase + (Double.isNaN(liveFirst) ? 0 : time - liveFirst) - slid();
            return Math.round(Math.max(0, Math.min(liveLen(), p)) * 1000);
        }
        return loaded || state == Player.STATE_ENDED ? Math.round(time * 1000) : Math.max(0, startMs);
    }
    private double liveLen() { return live.window + (live.event ? sinceLoad() : 0); }
    public long getDuration() { return live != null && live.live ? Math.round(liveLen() * 1000) : dur > 0 ? Math.round(dur * 1000) : C.TIME_UNSET; }
    public long getBufferedPosition() { return live != null && live.live ? getCurrentPosition() : Math.max(getCurrentPosition(), Math.round(cacheTime * 1000)); }

    public void seekTo(long ms) {
        if (live != null && live.live) { startMs = ms; prepare(); return; }
        if (!loaded) { startMs = ms; if (state == Player.STATE_ENDED) prepare(); return; }
        time = ms / 1000.0;
        seeking = true;
        state(Player.STATE_BUFFERING);
        cmd("seek", ms / 1000.0, "absolute+exact");
    }
    public void seekToDefaultPosition() { startMs = -1; time = 0; live = null; }

    /** Laden (auch erneut nach einem Fehler, dann an derselben Stelle). */
    public void prepare() {
        if (released || src == null) return;
        if (state == Player.STATE_IDLE && startMs < 0 && time > 1 && live == null) startMs = Math.round(time * 1000);
        final int g = ++gen;
        settled = false;
        loaded = false;
        state(Player.STATE_BUFFERING);
        if (!src.hls) { live = hls = null; begin(g, -1); return; }
        final long want = startMs;
        new Thread(() -> {
            LiveHls l = null;
            try { l = LiveHls.load(src.url, src.ua); } catch (Exception ignored) { /* mpv meldet den Fehler */ }
            final LiveHls r = l;
            h.post(() -> {
                if (g != gen || released) return;
                live = r != null && r.live ? r : null;
                hls = r;
                liveFirst = Double.NaN;
                int seg = -1;
                if (live != null) {
                    double[] at = {0};
                    if (want >= 0) {
                        seg = Math.min(live.index(Math.min(want / 1000.0, live.window), at), Math.max(0, live.seg.size() - 3));
                        double x = 0;
                        for (int i = 0; i < seg; i++) x += live.seg.get(i);
                        liveBase = x;
                    } else {
                        liveBase = 0;
                        for (int i = 0; i < live.seg.size() - 3; i++) liveBase += live.seg.get(i);
                    }
                }
                begin(g, seg);
            });
        }, "hls").start();
    }

    public void release() {
        if (released) return;
        released = true;
        gen++;
        h.removeCallbacksAndMessages(null);
        App.players.remove(this);
        final java.lang.Process p = proc;
        final SocketChannel c = ch;
        if (p != null) {
            cmd("quit");
            new Thread(() -> {
                try { if (!p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) p.destroy(); if (!p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly(); } catch (InterruptedException ignored) { }
                try { if (c != null) c.close(); } catch (IOException ignored) { }
                clean();
                synchronized (ALL) { ALL.remove(this); }
            }, "mpv-ende").start();
        }
        picture = false;
        // Fenster erst wegnehmen, wenn mpv es nicht mehr benutzt
        final Canvas k = canvas;
        canvas = null;
        if (k != null) { k.setBounds(-10, -10, 1, 1); App.later(() -> App.frame.remove(k), 2500); }
        if (surface != null) { surface.player = null; surface.invalidate(); }
    }
    private void clean() { for (String s : new String[]{sock.toString(), shm + "0", shm + "1"}) try { Files.deleteIfExists(Paths.get(s)); } catch (IOException ignored) { } }

    // ---------------------------------------------------------------- mpv

    private List<Player.Listener> copy() { return new ArrayList<>(ls); }

    private void state(int s) {
        if (state == s) return;
        state = s;
        for (Player.Listener l : copy()) { if (released) return; l.onPlaybackStateChanged(s); }
        playing();
    }
    private void playing() {
        boolean p = state == Player.STATE_READY && play;
        if (p == isPlaying) return;
        isPlaying = p;
        for (Player.Listener l : copy()) { if (released) return; l.onIsPlayingChanged(p); }
    }
    private void ready() { if (loaded && !seeking && !cachePause) state(Player.STATE_READY); }

    private void fail(String m, int code) {
        loaded = false;
        state = Player.STATE_IDLE;
        if (isPlaying) playing();
        PlaybackException e = new PlaybackException(m, code);
        for (Player.Listener l : copy()) { if (released) return; l.onPlayerError(e); }
    }

    private void begin(int g, int liveSeg) {
        if (proc == null || !proc.isAlive() || ch == null) {
            try { launch(); } catch (Exception e) { e.printStackTrace(); h.post(() -> { if (g == gen) fail("mpv lässt sich nicht starten: " + e.getMessage(), PlaybackException.ERROR_CODE_DECODER_INIT_FAILED); }); return; }
        }
        dur = 0; seekable = false; cachePause = seeking = sawError = false; cacheTime = 0;
        double at = live == null && startMs > 0 ? startMs / 1000.0 : 0;
        time = at;
        cmd("set_property", "pause", true);
        cmd("set_property", "start", at > 0 ? String.format(Locale.ROOT, "%.3f", at) : "none");
        cmd("set_property", "user-agent", src.ua == null ? "Mozilla/5.0" : src.ua);
        String url = src.url;
        Map<String, String> lavf = new LinkedHashMap<>();
        if (liveSeg >= 0) lavf.put("live_start_index", "" + liveSeg);
        if (hls != null && hls.single != null) url = hls.single;
        else if (hls != null && hls.master != null) try {
            Path f = App.runtime().resolve("hls-" + ProcessHandle.current().pid() + "-" + no + ".m3u8");
            Files.write(f, hls.master.getBytes(StandardCharsets.UTF_8));
            f.toFile().deleteOnExit();
            url = f.toString();
            lavf.put("protocol_whitelist", "file,http,https,tcp,tls,crypto,data,httpproxy");
        } catch (IOException ignored) { }
        cmd("set_property", "demuxer-lavf-o", new JSONObject(lavf));
        // Bei Dateien im Netz nach Aussetzern selbst neu verbinden
        cmd("set_property", "stream-lavf-o", src.hls || !src.url.startsWith("http") ? "" : "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5");
        cmd("set_property", "aid", "auto");
        cmd("set_property", "sid", "no");
        cmd("loadfile", url, "replace");
    }

    private void launch() throws Exception {
        if (ch != null) try { ch.close(); } catch (IOException ignored) { }
        Files.deleteIfExists(sock);
        List<String> c = new ArrayList<>(Arrays.asList(System.getProperty("app.mpv", "mpv"), "--idle=yes", "--no-config", "--no-terminal", "--input-ipc-server=" + sock, "--no-input-default-bindings", "--input-vo-keyboard=no",
                "--no-input-cursor", "--cursor-autohide=no", "--load-scripts=no", "--osc=no", "--osd-level=0", "--ytdl=no", "--audio-display=no", "--force-window=no", "--keep-open=no", "--sub-visibility=no", "--sid=no", "--sub-auto=no",
                "--cache=yes", "--demuxer-readahead-secs=40", "--demuxer-max-bytes=" + bytes, "--demuxer-max-back-bytes=" + bytes / 3, "--network-timeout=30", "--hls-bitrate=max", "--audio-channels=stereo", "--hr-seek=yes",
                "--alang=de,deu,ger", "--audio-client-name=Mediathek Rekorder", "--title=Mediathek Rekorder", "--stop-screensaver=yes"));
        for (String ca : new String[]{"/etc/ssl/certs/ca-certificates.crt", "/etc/pki/tls/certs/ca-bundle.crt", "/etc/ssl/ca-bundle.pem", "/etc/ssl/cert.pem"})
            if (Files.isReadable(Paths.get(ca))) { c.add("--tls-ca-file=" + ca); c.add("--tls-verify=yes"); break; }
        if (surface != null) {
            canvas();
            c.add("--wid=" + App.xid(canvas));
            c.add("--vo=" + App.setting("vo", "gpu,xv,x11"));
            c.add("--gpu-context=" + App.setting("gpu-context", "x11egl"));
            c.add("--hwdec=" + App.setting("hwdec", "auto-safe"));
            c.addAll(Arrays.asList("--framedrop=vo", "--scale=bilinear", "--cscale=bilinear", "--dscale=bilinear", "--correct-downscaling=no", "--linear-downscaling=no", "--sigmoid-upscaling=no", "--dither-depth=no")); // schlank: reicht am Fernseher, entlastet den Raspi
        } else c.add("--vid=no");
        for (String s : App.setting("mpv-optionen", "").trim().split("\\s+")) if (!s.isEmpty()) c.add(s);
        ProcessBuilder b = new ProcessBuilder(c).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(App.log("mpv.log")));
        String libs = System.getProperty("app.mpvlibs", "");
        if (!libs.isEmpty()) b.environment().put("LD_LIBRARY_PATH", libs);
        proc = b.start();
        final java.lang.Process p = proc;
        SocketChannel s = null;
        for (int i = 0; ; i++) {
            try { s = SocketChannel.open(StandardProtocolFamily.UNIX); s.connect(UnixDomainSocketAddress.of(sock)); break; }
            catch (IOException e) {
                if (s != null) s.close();
                if (!p.isAlive()) throw new IOException("beendet mit Code " + p.exitValue() + " (siehe " + App.log("mpv.log") + ")");
                if (i > 500) { p.destroy(); throw new IOException("keine Verbindung"); }
                Thread.sleep(10);
            }
        }
        ch = s;
        Thread t = new Thread(() -> read(ch, p), "mpv-ipc");
        t.setDaemon(true);
        t.start();
        int i = 1;
        for (String n : new String[]{"time-pos", "duration", "demuxer-cache-time", "paused-for-cache", "seekable", "partially-seekable", "track-list", "video-out-params", "metadata", "sub-text", "vo-configured"}) cmd("observe_property", i++, n);
        cmd("request_log_messages", "error");
    }

    private void cmd(Object... a) {
        SocketChannel c = ch;
        if (c == null) return;
        try {
            JSONArray j = new JSONArray();
            if (TRACE) System.err.println("> " + Arrays.toString(a));
            for (Object o : a) j.put(o);
            ByteBuffer b = ByteBuffer.wrap((new JSONObject().put("command", j) + "\n").getBytes(StandardCharsets.UTF_8));
            synchronized (c) { while (b.hasRemaining()) c.write(b); }
        } catch (IOException | JSONException ignored) { /* Ende von mpv meldet der Lese-Thread */ }
    }

    private void read(SocketChannel c, java.lang.Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Channels.newInputStream(c), StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (TRACE) System.err.println("< " + l.substring(0, Math.min(400, l.length()))); try { JSONObject o = new JSONObject(l); if (o.has("event")) h.post(() -> { if (!released && proc == p) event(o); }); } catch (JSONException ignored) { }
            }
        } catch (IOException ignored) { }
        h.post(() -> {
            if (released || proc != p) return;
            proc = null;
            ch = null;
            picture = false;
            // Abgestürzt: an derselben Stelle neu starten, aber nicht endlos
            long now = System.currentTimeMillis();
            if (now - lastCrash > 60000) crashes = 0;
            lastCrash = now;
            System.err.println("mpv unerwartet beendet");
            if (++crashes > 2) { fail("mpv wurde unerwartet beendet", PlaybackException.ERROR_CODE_DECODING_FAILED); return; }
            startMs = live != null ? startMs : Math.round(time * 1000);
            prepare();
        });
    }

    private void event(JSONObject o) {
        String e = o.optString("event");
        switch (e) {
            case "file-loaded":
                loaded = true;
                applyTracks(true);
                if (hls != null && hls.single != null) { boolean one = true; for (String[] a : hls.audio) { cmd("audio-add", a[2], one ? "select" : "auto", a[1], a[0]); one = false; } }
                subtitles();
                cmd("set_property", "pause", !play);
                break;
            case "playback-restart":
                if (!settled) { settled = true; tracks(); }
                seeking = false;
                h.removeCallbacks(deint);
                h.postDelayed(deint, 1200);
                ready();
                break;
            case "seek": seeking = true; break;
            case "log-message": {
                String t = o.optString("text").trim();
                if (t.contains("HTTP error 4") || t.contains("HTTP error 5")) sawError = true;
                break;
            }
            case "end-file": {
                String why = o.optString("reason");
                if (why.equals("eof")) {
                    boolean early = src != null && dur > 30 && time < dur - 15 && live == null;
                    if (early) { startMs = Math.round(time * 1000); fail("Die Verbindung brach ab.", PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED); }
                    else if (live != null) fail("Der Livestream brach ab.", PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED);
                    else { if (dur > 0) time = dur; loaded = false; state(Player.STATE_ENDED); }
                } else if (why.equals("error")) {
                    String m = o.optString("file_error", o.optString("error", ""));
                    startMs = live != null ? startMs : time > 1 ? Math.round(time * 1000) : startMs;
                    fail(m, sawError ? PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS : m.contains("unrecognized") ? PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                            : m.contains("audio output") ? PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED : m.contains("no audio or video") ? PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                            : m.contains("video output") ? PlaybackException.ERROR_CODE_DECODER_INIT_FAILED : PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED);
                }
                break;
            }
            case "property-change": prop(o.optString("name"), o.opt("data")); break;
            default:
        }
    }

    /** Untertitel aus HLS-Listen lädt die App selbst (bei Filmen; ffmpeg kann sie nicht). */
    private void subtitles() {
        final LiveHls l = hls;
        final int g = gen;
        if (l == null || l.live || l.subs.isEmpty() || surface == null) return;
        final String ua = src.ua;
        new Thread(() -> {
            int i = 0;
            for (String[] s : l.subs) {
                if (i >= 6) return;
                try {
                    String t = LiveHls.vtt(s[2], ua);
                    if (t == null) continue;
                    Path f = App.runtime().resolve("ut-" + ProcessHandle.current().pid() + "-" + no + "-" + i++ + ".vtt");
                    Files.write(f, t.getBytes(StandardCharsets.UTF_8));
                    f.toFile().deleteOnExit();
                    h.post(() -> { if (g == gen && !released) cmd("sub-add", f.toString(), "auto", s[1], s[0] == null ? "" : s[0]); });
                } catch (Exception e) { System.err.println("Untertitel: " + e); }
            }
        }, "untertitel").start();
    }

    private void prop(String n, Object v) {
        if (v == JSONObject.NULL) v = null;
        double d = v instanceof Number ? ((Number) v).doubleValue() : 0;
        switch (n) {
            case "time-pos":
                if (v == null || !loaded && live == null || seeking) break;
                if (live != null && Double.isNaN(liveFirst)) liveFirst = d;
                time = d;
                break;
            case "duration": dur = live != null ? 0 : d; break;
            case "demuxer-cache-time": cacheTime = d; break;
            case "seekable": seekable = Boolean.TRUE.equals(v); break;
            case "paused-for-cache":
                cachePause = Boolean.TRUE.equals(v);
                if (!loaded) break;
                if (cachePause) state(Player.STATE_BUFFERING); else ready();
                break;
            case "track-list": rawTracks = v instanceof JSONArray ? (JSONArray) v : new JSONArray(); if (loaded) tracks(); break;
            case "video-out-params": {
                if (!(v instanceof JSONObject)) break;
                JSONObject p = (JSONObject) v;
                int w = p.optInt("w"), hh = p.optInt("h"), a = p.optInt("dw", w), b = p.optInt("dh", hh);
                if (w <= 0 || hh <= 0 || w == vw && hh == vh && a == dw && b == dh) break;
                vw = w; vh = hh; dw = a; dh = b;
                VideoSize s = new VideoSize(w, hh, (float) a / b * hh / w);
                for (Player.Listener l : copy()) l.onVideoSizeChanged(s);
                break;
            }
            case "vo-configured": {
                boolean on = Boolean.TRUE.equals(v);
                if (on == picture) break;
                picture = on;
                overlayOn = false;
                place();
                if (surface != null) surface.invalidate();
                if (on) for (Player.Listener l : copy()) l.onRenderedFirstFrame();
                break;
            }
            case "video-frame-info": if (v instanceof JSONObject) frameInfo((JSONObject) v); break;
            case "sub-text": {
                List<Cue> l = new ArrayList<>();
                if (v instanceof String && !((String) v).trim().isEmpty() && !params.off.contains(C.TRACK_TYPE_TEXT)) l.add(new Cue(((String) v).trim()));
                for (Player.Listener x : copy()) x.onCues(new CueGroup(l));
                break;
            }
            case "metadata": {
                String t = v instanceof JSONObject ? ((JSONObject) v).optString("icy-title", null) : null;
                if (t == null || t.equals(icy)) break;
                icy = t;
                for (Player.Listener l : copy()) l.onMetadata(new Metadata(new androidx.media3.extractor.metadata.icy.IcyInfo(t)));
                break;
            }
            default:
        }
    }

    /** Halbbilder (DVB-Aufnahmen, SD-Sender) entflechten; die Antwort kommt als Eigenschaft „video-frame-info“. */
    private final Runnable deint = () -> { if (!released && surface != null) cmd("observe_property", 99, "video-frame-info"); };
    private boolean deintOn;
    private void frameInfo(JSONObject o) {
        cmd("unobserve_property", 99);
        boolean i = o.optBoolean("interlaced");
        if (i != deintOn) { deintOn = i; cmd("set_property", "deinterlace", i); }
    }

    // ---------------------------------------------------------------- Spuren

    private static String mime(String c) {
        switch (c) {
            case "mp2": return MimeTypes.AUDIO_MPEG_L2;
            case "mp3": return MimeTypes.AUDIO_MPEG;
            case "aac": case "aac_latm": return MimeTypes.AUDIO_AAC;
            case "ac3": return MimeTypes.AUDIO_AC3;
            case "eac3": return MimeTypes.AUDIO_E_AC3;
            default: return "audio/" + c;
        }
    }
    private static String lang(String l) {
        if (l == null) return null;
        try { for (String s : Locale.getISOLanguages()) if (new Locale(s).getISO3Language().equals(l)) return s; } catch (MissingResourceException ignored) { }
        return l.equals("ger") ? "de" : l.equals("fre") ? "fr" : l;
    }
    private static boolean picSub(String c) { return c.contains("dvb_sub") || c.contains("pgs") || c.contains("dvd_sub") || c.contains("xsub"); }

    private List<Tracks.Group> groups() {
        List<Tracks.Group> l = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < rawTracks.length(); i++) {
            JSONObject t = rawTracks.optJSONObject(i);
            if (t == null || t.optBoolean("albumart") || t.optBoolean("image")) continue;
            int type = t.optString("type").equals("audio") ? C.TRACK_TYPE_AUDIO : t.optString("type").equals("video") ? C.TRACK_TYPE_VIDEO : C.TRACK_TYPE_TEXT;
            Format f = new Format();
            f.label = t.optString("title", null);
            f.language = lang(t.optString("lang", null));
            String codec = t.optString("codec");
            f.sampleMimeType = type == C.TRACK_TYPE_AUDIO ? mime(codec) : type == C.TRACK_TYPE_VIDEO ? "video/" + codec : picSub(codec) ? "image/" + codec : "text/" + codec;
            f.channelCount = t.optInt("demux-channel-count", -1);
            if (t.optBoolean("visual-impaired") || type == C.TRACK_TYPE_AUDIO && f.label != null && f.label.toLowerCase(Locale.ROOT).matches(".*(hörfassung|audiodeskription|audio description).*")) f.roleFlags = C.ROLE_FLAG_DESCRIBES_VIDEO;
            boolean sel = t.optBoolean("selected");
            // HLS bietet dieselbe Spur je Bildqualität einmal an
            String k = src != null && src.hls ? type + "|" + (type == C.TRACK_TYPE_VIDEO ? "" : f.language + "|" + f.label + "|" + codec + "|" + f.channelCount) : "" + i;
            Tracks.Group g = new Tracks.Group(new TrackGroup(type, t.optInt("id"), f), sel);
            Integer old = seen.get(k);
            if (old == null) { seen.put(k, l.size()); l.add(g); } else if (sel) l.set(old, g);
        }
        return l;
    }
    /** Während mpv Spuren umschaltet, ist kurz keine gewählt: erst danach melden. */
    private void tracks() { h.removeCallbacks(tell); if (settled) h.postDelayed(tell, 300); }
    private boolean settled;
    private final Runnable tell = () -> {
        if (released) return;
        tracks = new Tracks(groups());
        for (Player.Listener l : copy()) l.onTracksChanged(tracks);
    };

    /** Spurwahl der App umsetzen (Deutsch, Stereo, MP2 vor AC-3 …). */
    private void applyTracks(boolean first) {
        List<Tracks.Group> all = groups();
        TrackGroup a = params.over.get(C.TRACK_TYPE_AUDIO), t = params.over.get(C.TRACK_TYPE_TEXT);
        if (a != null && !first) cmd("set_property", "aid", a.id);
        else if (first) {
            Tracks.Group best = null, cur = null;
            for (Tracks.Group g : all) if (g.getType() == C.TRACK_TYPE_AUDIO) { if (g.isSelected()) cur = g; if (best == null || rank(g) > rank(best)) best = g; }
            if (best != null && (cur == null || rank(best) > rank(cur))) cmd("set_property", "aid", best.getMediaTrackGroup().id);
        }
        boolean on = t != null && !params.off.contains(C.TRACK_TYPE_TEXT) && !first;
        cmd("set_property", "sub-visibility", on && t.f.sampleMimeType.startsWith("image/"));
        cmd("set_property", "sid", on ? (Object) t.id : "no");
        if (!on) prop("sub-text", "");
        if (first) tracks();
    }
    private int rank(Tracks.Group g) {
        Format f = g.getTrackFormat(0);
        int r = params.lang != null && params.lang.equals(f.language) ? 1000 : 0;
        if (f.roleFlags != 0) r -= 500;
        if (f.channelCount <= params.maxCh) r += 100;
        int i = params.mimes.indexOf(f.sampleMimeType);
        return i >= 0 ? r + 50 - i : r;
    }

    // ---------------------------------------------------------------- Bild

    public boolean hasPicture() { return picture; }

    private void canvas() {
        if (canvas != null) return;
        canvas = new Canvas();
        canvas.setBackground(java.awt.Color.BLACK);
        canvas.setFocusable(false);
        canvas.setBounds(0, 0, 1, 1);
        canvas.addMouseListener(App.MOUSE);
        canvas.addMouseMotionListener(App.MOUSE);
        App.frame.add(canvas, 0);
        place();
    }

    /** mpv-Fenster genau auf die Videofläche legen (vor dem ersten Bild 1×1). */
    public void place() {
        if (canvas == null || surface == null) return;
        java.awt.Rectangle r = area();
        if (r == null) r = new java.awt.Rectangle(0, 0, 1, 1);
        r.translate(App.originX(), App.originY());
        if (!r.equals(canvas.getBounds())) { canvas.setBounds(r); overlayOn = false; App.dirty(0, 0, App.W, App.H); }
    }
    java.awt.Rectangle area() {
        if (!picture || surface == null || !surface.isShown() || surface.getWidth() < 2 || surface.getHeight() < 2) return null;
        int[] o = new int[2];
        surface.getLocationOnScreen(o);
        return new java.awt.Rectangle(o[0], o[1], surface.getWidth(), surface.getHeight());
    }

    /** Alles, was über dem Video liegt (Leiste, Menü, Untertitel), als Einblendung an mpv geben. */
    void overlay(java.awt.image.BufferedImage img) {
        java.awt.Rectangle a = canvas == null ? null : area();
        if (a == null) return;
        java.awt.Rectangle v = a.intersection(new java.awt.Rectangle(0, 0, App.W, App.H));
        if (v.isEmpty()) return;
        int[] px = ((java.awt.image.DataBufferInt) img.getRaster().getDataBuffer()).getData();
        int W = img.getWidth(), x0 = Integer.MAX_VALUE, x1 = -1, y0 = -1, y1 = -1;
        for (int y = v.y; y < v.y + v.height; y++) {
            int s = y * W + v.x, e = s + v.width, i = s, k = e - 1;
            while (i < e && px[i] >>> 24 == 0) i++;
            if (i == e) continue;
            while (px[k] >>> 24 == 0) k--;
            if (y0 < 0) y0 = y;
            y1 = y;
            x0 = Math.min(x0, i - y * W);
            x1 = Math.max(x1, k - y * W);
        }
        if (y0 < 0) { if (overlayOn) cmd("overlay-remove", 0); overlayOn = false; return; }
        int w = x1 - x0 + 1, hh = y1 - y0 + 1;
        slot = 1 - slot;
        Path f = Paths.get(shm + "" + slot);
        try (FileChannel c = FileChannel.open(f, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            MappedByteBuffer m = c.map(FileChannel.MapMode.READ_WRITE, 0, (long) w * hh * 4);
            IntBuffer b = m.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            for (int y = y0; y <= y1; y++) b.put(px, y * W + x0, w);
        } catch (IOException e) { return; }
        cmd("overlay-add", 0, x0 - a.x, y0 - a.y, f.toString(), 0, "bgra", w, hh, w * 4);
        overlayOn = true;
    }
}
