package android.content.res;

import android.graphics.drawable.*;
public class Resources {
    private static final java.util.Map<Integer, android.graphics.Bitmap> CACHE = new java.util.HashMap<>();
    private final Configuration cfg; private final android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
    public Resources(Configuration c) {
        cfg = c;
        dm.widthPixels = linux.App.W; dm.heightPixels = linux.App.H; dm.density = linux.App.density; dm.scaledDensity = dm.density * c.fontScale;
    }
    public Configuration getConfiguration() { return cfg; }
    public android.util.DisplayMetrics getDisplayMetrics() { return dm; }
    public String getString(int id) { return "Mediathek Rekorder"; }
    /** R.drawable-Nummer → Bilddatei gleichen Namens. */
    public Drawable getDrawable(int id, Object theme) {
        android.graphics.Bitmap b = CACHE.get(id);
        if (b == null && !CACHE.containsKey(id)) {
            try {
                for (java.lang.reflect.Field f : Class.forName("de.mediathek.rekorder.R$drawable").getDeclaredFields()) {
                    if (f.getType() != int.class) continue;
                    f.setAccessible(true);
                    if (f.getInt(null) != id) continue;
                    java.io.InputStream in = Resources.class.getResourceAsStream("/res/" + f.getName() + ".png");
                    if (in != null) b = android.graphics.BitmapFactory.decodeStream(in);
                }
            } catch (ReflectiveOperationException ignored) { }
            CACHE.put(id, b);
        }
        // Die Symbole liegen in xhdpi (2 Pixel je dp)
        android.graphics.Bitmap m = b;
        return m == null ? null : new BitmapDrawable(this, m) {
            @Override public int getIntrinsicWidth() { return Math.round(m.getWidth() * dm.density / 2); }
            @Override public int getIntrinsicHeight() { return Math.round(m.getHeight() * dm.density / 2); }
        };
    }
    public Drawable getDrawable(int id) { return getDrawable(id, null); }
}
