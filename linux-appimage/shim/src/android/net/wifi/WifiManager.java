package android.net.wifi;

public class WifiManager {
    public static final int WIFI_MODE_FULL_HIGH_PERF = 3;
    public MulticastLock createMulticastLock(String t) { return new MulticastLock(); }
    public WifiLock createWifiLock(int m, String t) { return new WifiLock(); }
    public static class MulticastLock {
        public void acquire() { } public void release() { } public void setReferenceCounted(boolean b) { }
    }
    public static class WifiLock {
        private boolean h;
        public void acquire() { h = true; } public void release() { h = false; } public boolean isHeld() { return h; } public void setReferenceCounted(boolean b) { }
    }
}
