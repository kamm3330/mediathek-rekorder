package androidx.media3.common;

public interface Player {
    int STATE_IDLE = 1, STATE_BUFFERING = 2, STATE_READY = 3, STATE_ENDED = 4, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST = 1, PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS = 2;
    interface Listener {
        default void onPlaybackStateChanged(int s) { }
        default void onIsPlayingChanged(boolean p) { }
        default void onPlayWhenReadyChanged(boolean p, int r) { }
        default void onVideoSizeChanged(VideoSize v) { }
        default void onCues(androidx.media3.common.text.CueGroup g) { }
        default void onPlayerError(PlaybackException e) { }
        default void onTracksChanged(Tracks t) { }
        default void onMetadata(Metadata m) { }
        default void onRenderedFirstFrame() { }
    }
}
