package android.content;

public class ComponentName implements android.os.Parcelable {
    private final String p, c;
    public ComponentName(String p, String c) { this.p = p; this.c = c; }
    public ComponentName(Context x, Class<?> c) { p = "de.mediathek.rekorder"; this.c = c.getName(); }
    public String getPackageName() { return p; }
    public String getClassName() { return c; }
    public String flattenToString() { return p + "/" + c; }
    public String flattenToShortString() { return flattenToString(); }
}
