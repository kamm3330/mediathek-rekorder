package androidx.media3.exoplayer;

public class DefaultLoadControl { public int bytes = 48 << 20; public static class Builder { private final DefaultLoadControl l = new DefaultLoadControl(); public Builder setBufferDurationsMs(int a, int b, int c, int d) { return this; } public Builder setTargetBufferBytes(int n) { l.bytes = n; return this; } public Builder setPrioritizeTimeOverSizeThresholds(boolean b) { return this; } public DefaultLoadControl build() { return l; } } }
