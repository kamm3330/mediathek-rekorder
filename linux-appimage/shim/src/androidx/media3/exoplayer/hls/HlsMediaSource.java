package androidx.media3.exoplayer.hls;

import androidx.media3.common.MediaItem; import androidx.media3.datasource.DefaultHttpDataSource; import androidx.media3.exoplayer.source.MediaSource;
public class HlsMediaSource { public static class Factory { private final DefaultHttpDataSource.Factory h; public Factory(DefaultHttpDataSource.Factory h) { this.h = h; } public MediaSource createMediaSource(MediaItem i) { return new MediaSource(i.url, h.ua, true); } } }
