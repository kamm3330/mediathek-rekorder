package android.content.pm;

public class ResolveInfo {
    public final ActivityInfo activityInfo = new ActivityInfo();
    private final linux.Desktop d;
    public ResolveInfo(linux.Desktop d) { this.d = d; activityInfo.packageName = d.id; activityInfo.name = "start"; }
    public CharSequence loadLabel(PackageManager p) { return d.name; }
    public android.graphics.drawable.Drawable loadIcon(PackageManager p) { return d.icon(); }
}
