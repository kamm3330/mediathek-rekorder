package android.util;

public class Log {
    public static int e(String t, String m) { System.err.println(t + ": " + m); return 0; }
    public static int e(String t, String m, Throwable x) { System.err.println(t + ": " + m); x.printStackTrace(); return 0; }
    public static int w(String t, String m) { return e(t, m); }
    public static int w(String t, String m, Throwable x) { return e(t, m, x); }
    public static int i(String t, String m) { return e(t, m); }
    public static int d(String t, String m) { return 0; }
}
