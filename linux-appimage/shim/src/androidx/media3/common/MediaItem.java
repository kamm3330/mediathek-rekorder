package androidx.media3.common;

public class MediaItem { public final String url; private MediaItem(String u) { url = u; } public static MediaItem fromUri(String u) { return new MediaItem(u); } }
