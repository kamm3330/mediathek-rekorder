package android.os;

public class Build {
    public static class VERSION { public static final int SDK_INT = 30; public static final String RELEASE = "Linux"; }
    public static class VERSION_CODES { public static final int M = 23, N = 24, O = 26, P = 28, Q = 29, R = 30, S = 31, TIRAMISU = 33; }
    public static final String MODEL = System.getProperty("os.arch"), MANUFACTURER = "Linux", DEVICE = "linux";
}
