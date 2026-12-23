package android.graphics;

import java.awt.image.BufferedImage;
public class Bitmap {
    public enum Config { ARGB_8888, RGB_565, ALPHA_8 }
    public enum CompressFormat { PNG, JPEG, WEBP }
    public BufferedImage img;
    private final int w, h;
    /** Verkleinerte Fassung für die Anzeige (Java2D verkleinert sonst grob). */
    private BufferedImage small;
    public Bitmap(BufferedImage i) { img = i; w = i.getWidth(); h = i.getHeight(); }
    public static Bitmap createBitmap(int w, int h, Config c) { return new Bitmap(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE)); }
    public static Bitmap createBitmap(Bitmap b, int x, int y, int w, int h, Matrix m, boolean f) {
        java.awt.geom.Rectangle2D r = m == null ? new java.awt.geom.Rectangle2D.Float(0, 0, w, h) : m.t.createTransformedShape(new java.awt.geom.Rectangle2D.Float(0, 0, w, h)).getBounds2D();
        BufferedImage o = new BufferedImage(Math.max(1, (int) Math.round(r.getWidth())), Math.max(1, (int) Math.round(r.getHeight())), b.img.getType());
        java.awt.Graphics2D g = o.createGraphics();
        Canvas.hints(g);
        g.translate(-r.getX(), -r.getY());
        if (m != null) g.transform(m.t);
        g.drawImage(b.img, -x, -y, null);
        g.dispose();
        return new Bitmap(o);
    }
    public static Bitmap createScaledBitmap(Bitmap b, int w, int h, boolean f) { return new Bitmap(scale(b.img, w, h)); }
    public boolean compress(CompressFormat f, int q, java.io.OutputStream o) {
        try { return javax.imageio.ImageIO.write(img, f == CompressFormat.PNG ? "png" : "jpg", o); } catch (java.io.IOException e) { return false; }
    }
    public void eraseColor(int c) { java.awt.Graphics2D g = img.createGraphics(); g.setComposite(java.awt.AlphaComposite.Src); g.setColor(new java.awt.Color(c, true)); g.fillRect(0, 0, w, h); g.dispose(); }
    public int getByteCount() { return w * h * 4; }
    public int getWidth() { return w; }
    public int getHeight() { return h; }
    public boolean isRecycled() { return img == null; }
    public void recycle() { img = null; small = null; }
    public int getPixel(int x, int y) { return img.getRGB(x, y); }

    /** Bild etwa in der Zielgröße (beim Verkleinern in Halbierungsschritten gerechnet, zwischengespeichert). */
    public BufferedImage near(double tw, double th) {
        if (img == null) return null;
        int a = Math.max(1, (int) Math.round(tw)), b = Math.max(1, (int) Math.round(th));
        if (a >= w || b >= h || (long) a * b > 9_000_000) return img;
        if (small == null || Math.abs(small.getWidth() - a) > 1 || Math.abs(small.getHeight() - b) > 1) small = scale(img, a, b);
        return small;
    }

    public static BufferedImage scale(BufferedImage s, int w, int h) {
        boolean alpha = s.getColorModel().hasAlpha();
        int cw = s.getWidth(), ch = s.getHeight();
        while (cw != w || ch != h) {
            int nw = cw > w ? Math.max(w, (cw + 1) / 2) : w, nh = ch > h ? Math.max(h, (ch + 1) / 2) : h;
            BufferedImage o = new BufferedImage(nw, nh, alpha ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = o.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(s, 0, 0, nw, nh, null);
            g.dispose();
            s = o; cw = nw; ch = nh;
        }
        return s;
    }
}
