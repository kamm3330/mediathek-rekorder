package android.provider;

public class Settings {
    public static final String ACTION_ACCESSIBILITY_SETTINGS = "a11y";
    public static class Secure {
        public static final String ENABLED_ACCESSIBILITY_SERVICES = "x";
        public static String getString(android.content.ContentResolver r, String k) { return ""; }
    }
}
