package android.graphics.drawable;

import android.graphics.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.imageio.*;
import javax.imageio.metadata.*;
import org.w3c.dom.*;
/** Animiertes GIF. */
public class AnimatedImageDrawable extends Drawable implements Animatable {
    private final List<Bitmap> frames = new ArrayList<>();
    private final List<Integer> delays = new ArrayList<>();
    private int pos;
    private boolean run;
    private final android.os.Handler h = new android.os.Handler();
    private final Runnable next = () -> { if (!run) return; pos = (pos + 1) % frames.size(); invalidateSelf(); plan(); };
    /** null, wenn das Bild nicht animiert (oder zu groß) ist. */
    public static AnimatedImageDrawable gif(byte[] d) {
        try (javax.imageio.stream.ImageInputStream in = ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(d))) {
            ImageReader r = ImageIO.getImageReadersByFormatName("gif").next();
            r.setInput(in, false);
            int n = r.getNumImages(true);
            if (n < 2) return null;
            AnimatedImageDrawable a = new AnimatedImageDrawable();
            BufferedImage full = null;
            for (int i = 0; i < n; i++) {
                BufferedImage f = r.read(i);
                int x = 0, y = 0, delay = 100; String disp = "none";
                NodeList l = r.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0").getChildNodes();
                for (int k = 0; k < l.getLength(); k++) {
                    if (!(l.item(k) instanceof Element)) continue;
                    Element e = (Element) l.item(k);
                    if (e.getNodeName().equals("ImageDescriptor")) { x = Integer.parseInt(e.getAttribute("imageLeftPosition")); y = Integer.parseInt(e.getAttribute("imageTopPosition")); }
                    if (e.getNodeName().equals("GraphicControlExtension")) { delay = Integer.parseInt(e.getAttribute("delayTime")) * 10; disp = e.getAttribute("disposalMethod"); }
                }
                if (full == null) {
                    full = new BufferedImage(Math.max(r.getWidth(0), f.getWidth() + x), Math.max(r.getHeight(0), f.getHeight() + y), BufferedImage.TYPE_INT_ARGB_PRE);
                    if ((long) full.getWidth() * full.getHeight() * 4 * n > 300L << 20) return null;
                }
                BufferedImage before = disp.equals("restoreToPrevious") ? copy(full) : null;
                java.awt.Graphics2D g = full.createGraphics();
                g.drawImage(f, x, y, null);
                a.frames.add(new Bitmap(copy(full)));
                a.delays.add(delay < 20 ? 100 : delay);
                if (disp.equals("restoreToBackgroundColor")) { g.setComposite(java.awt.AlphaComposite.Clear); g.fillRect(x, y, f.getWidth(), f.getHeight()); }
                g.dispose();
                if (before != null) full = before;
            }
            r.dispose();
            return a;
        } catch (Exception e) { return null; }
    }
    private static BufferedImage copy(BufferedImage s) { BufferedImage o = new BufferedImage(s.getWidth(), s.getHeight(), s.getType()); s.copyData(o.getRaster()); return o; }
    private void plan() { h.removeCallbacks(next); h.postDelayed(next, delays.get(pos)); }
    @Override public void start() { if (!run) { run = true; plan(); } }
    @Override public void stop() { run = false; h.removeCallbacks(next); }
    @Override public boolean isRunning() { return run; }
    @Override public int getIntrinsicWidth() { return frames.get(0).getWidth(); }
    @Override public int getIntrinsicHeight() { return frames.get(0).getHeight(); }
    @Override public void draw(Canvas c) {
        java.awt.geom.AffineTransform t = c.g.getTransform();
        BufferedImage i = frames.get(pos).near(b.width() * t.getScaleX(), b.height() * t.getScaleY());
        c.g.drawImage(i, b.left, b.top, b.width(), b.height(), null);
    }
}
