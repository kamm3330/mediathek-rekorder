package android.content.pm;

import android.content.Intent;
import java.util.*;
public class PackageManager {
    public static final int PERMISSION_GRANTED = 0, PERMISSION_DENIED = -1, MATCH_DEFAULT_ONLY = 0x10000, MATCH_ALL = 0x20000;
    public static class NameNotFoundException extends Exception { }
    public PackageInfo getPackageInfo(String p, int f) throws NameNotFoundException { if (!p.equals("de.mediathek.rekorder")) throw new NameNotFoundException(); return new PackageInfo(); }
    public List<ResolveInfo> queryIntentActivities(Intent i, int f) {
        List<ResolveInfo> r = new ArrayList<>();
        boolean web = Intent.ACTION_VIEW.equals(i.getAction());
        if (!web && !i.hasCategory(Intent.CATEGORY_LAUNCHER)) return r;
        for (linux.Desktop d : linux.Desktop.all()) if (web ? d.browser : d.visible) r.add(new ResolveInfo(d));
        return r;
    }
    public ResolveInfo resolveActivity(Intent i, int f) { linux.Desktop d = linux.Desktop.defaultBrowser(); return d == null ? null : new ResolveInfo(d); }
    public Intent getLaunchIntentForPackage(String p) { return null; }
}
