package android.os;

public class PowerManager {
    public static final int PARTIAL_WAKE_LOCK = 1;
    public WakeLock newWakeLock(int f, String t) { return new WakeLock(); }
    public static class WakeLock {
        private boolean held;
        public void acquire() { held = true; }
        public void acquire(long ms) { held = true; }
        public void release() { held = false; }
        public boolean isHeld() { return held; }
        public void setReferenceCounted(boolean b) { }
    }
}
