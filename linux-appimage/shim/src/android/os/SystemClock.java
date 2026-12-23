package android.os;

public final class SystemClock {
    private static final long T0 = System.nanoTime() - 1_000_000_000L * 60;
    public static long uptimeMillis() { return (System.nanoTime() - T0) / 1_000_000; }
    public static long elapsedRealtime() { return uptimeMillis(); }
}
