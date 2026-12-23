package android.graphics;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Iterator;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
public class BitmapFactory {
    static { ImageIO.setUseCache(false); }
    public static class Options { public boolean inJustDecodeBounds, inPurgeable, inMutable; public int inSampleSize = 1, outWidth = -1, outHeight = -1; public Bitmap.Config inPreferredConfig; public String outMimeType; }
    public static Bitmap decodeByteArray(byte[] d, int o, int n) { return decodeByteArray(d, o, n, null); }
    public static Bitmap decodeByteArray(byte[] d, int off, int n, Options o) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(d, off, n))) {
            if (o != null) o.outWidth = o.outHeight = -1;
            Iterator<ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return null;
            ImageReader r = it.next();
            try {
                r.setInput(in, true, true);
                int w = r.getWidth(0), h = r.getHeight(0);
                if (o != null) {
                    o.outWidth = w; o.outHeight = h;
                    if (o.inJustDecodeBounds) return null;
                }
                ImageReadParam p = r.getDefaultReadParam();
                int s = o == null ? 1 : Math.max(1, o.inSampleSize);
                // Halb verkleinert lesen, den Rest glatt rechnen: schneller und ohne grobe Kanten
                int rough = s >= 4 ? s / 2 : 1;
                if (rough > 1) p.setSourceSubsampling(rough, rough, 0, 0);
                BufferedImage b = r.read(0, p);
                if (s > rough) b = Bitmap.scale(b, Math.max(1, w / s), Math.max(1, h / s));
                return new Bitmap(plain(b));
            } finally { r.dispose(); }
        } catch (Exception | LinkageError e) { return null; }
    }
    public static Bitmap decodeFile(String f) { return decodeFile(f, null); }
    public static Bitmap decodeFile(String f, Options o) {
        try { byte[] d = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)); return decodeByteArray(d, 0, d.length, o); } catch (java.io.IOException e) { return null; }
    }
    public static Bitmap decodeStream(java.io.InputStream in) { try { byte[] d = in.readAllBytes(); return decodeByteArray(d, 0, d.length); } catch (java.io.IOException e) { return null; } }
    /** In ein Format, das Java2D schnell zeichnet. */
    public static BufferedImage plain(BufferedImage b) {
        int t = b.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB;
        if (b.getType() == t) return b;
        BufferedImage o = new BufferedImage(b.getWidth(), b.getHeight(), t);
        java.awt.Graphics2D g = o.createGraphics();
        g.drawImage(b, 0, 0, null);
        g.dispose();
        return o;
    }
}
