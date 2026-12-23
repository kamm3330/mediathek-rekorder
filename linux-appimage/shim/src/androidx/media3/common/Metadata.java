package androidx.media3.common;

public class Metadata { public interface Entry { } private final Entry[] e; public Metadata(Entry... e) { this.e = e; } public int length() { return e.length; } public Entry get(int i) { return e[i]; } }
