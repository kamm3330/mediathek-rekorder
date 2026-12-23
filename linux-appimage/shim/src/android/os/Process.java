package android.os;

public class Process {
    public static final int THREAD_PRIORITY_BACKGROUND = 10, THREAD_PRIORITY_LOWEST = 19, THREAD_PRIORITY_DEFAULT = 0;
    public static void setThreadPriority(int p) { Thread.currentThread().setPriority(p > 0 ? Thread.MIN_PRIORITY + 1 : Thread.NORM_PRIORITY); }
}
