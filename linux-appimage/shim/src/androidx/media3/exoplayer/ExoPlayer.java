package androidx.media3.exoplayer;

/** Der Player der App; unter Linux dekodiert mpv (Androids MediaCodec gibt es hier nicht). */
public class ExoPlayer extends linux.MpvPlayer {
    private ExoPlayer(int bytes) { super(bytes); }
    public static class Builder {
        private int bytes = 48 << 20;
        public Builder(android.content.Context c, DefaultRenderersFactory f) { }
        public Builder setLoadControl(DefaultLoadControl l) { bytes = l.bytes; return this; }
        public Builder setAudioAttributes(androidx.media3.common.AudioAttributes a, boolean f) { return this; }
        public ExoPlayer build() { return new ExoPlayer(bytes); }
    }
}
