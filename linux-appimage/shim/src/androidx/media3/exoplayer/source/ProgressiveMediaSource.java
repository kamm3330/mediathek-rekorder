package androidx.media3.exoplayer.source;

import androidx.media3.common.MediaItem; import androidx.media3.datasource.DefaultHttpDataSource;
public class ProgressiveMediaSource { public static class Factory { private final DefaultHttpDataSource.Factory h; public Factory(DefaultHttpDataSource.Factory h, androidx.media3.extractor.DefaultExtractorsFactory e) { this.h = h; } public MediaSource createMediaSource(MediaItem i) { return new MediaSource(i.url, h.ua, false); } } }
