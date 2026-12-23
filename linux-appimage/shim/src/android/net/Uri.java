package android.net;

public class Uri implements android.os.Parcelable {
    private final String s;
    private Uri(String s) { this.s = s; }
    public static Uri parse(String s) { return new Uri(s); }
    public static Uri fromFile(java.io.File f) { return new Uri(f.toURI().toString()); }
    public String getHost() { try { return java.net.URI.create(s).getHost(); } catch (Exception e) { return null; } }
    public String getScheme() { int i = s.indexOf(':'); return i < 0 ? null : s.substring(0, i); }
    public String getPath() { try { return java.net.URI.create(s).getPath(); } catch (Exception e) { return null; } }
    public String getLastPathSegment() { String p = getPath(); return p == null ? null : p.substring(p.lastIndexOf('/') + 1); }
    public static String encode(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return s; }
    }
    @Override public String toString() { return s; }
}
