package android.os;

import java.io.File;
public class Environment {
    public static final String DIRECTORY_DOWNLOADS = "Download";
    public static File getExternalStorageDirectory() { return new File(System.getProperty("user.home")); }
    public static File getExternalStoragePublicDirectory(String t) {
        try {
            java.lang.Process p = new ProcessBuilder("xdg-user-dir", "DOWNLOAD").redirectErrorStream(true).start();
            String s = new String(p.getInputStream().readAllBytes()).trim();
            if (p.waitFor() == 0 && s.startsWith("/") && !new File(s).equals(getExternalStorageDirectory())) return new File(s);
        } catch (Exception ignored) { }
        return new File(getExternalStorageDirectory(), "Downloads");
    }
}
