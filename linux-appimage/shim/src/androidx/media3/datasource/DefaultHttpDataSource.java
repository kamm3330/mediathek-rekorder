package androidx.media3.datasource;

public class DefaultHttpDataSource { public static class Factory { public String ua; public Factory setAllowCrossProtocolRedirects(boolean b) { return this; } public Factory setConnectTimeoutMs(int n) { return this; } public Factory setReadTimeoutMs(int n) { return this; } public Factory setUserAgent(String s) { ua = s; return this; } } }
