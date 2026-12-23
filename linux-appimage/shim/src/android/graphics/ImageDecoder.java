package android.graphics;

import android.util.Size;
import android.graphics.drawable.*;
import java.io.*;
import java.nio.ByteBuffer;
public class ImageDecoder {
    public static final int ALLOCATOR_SOFTWARE = 1;
    public static class Source { final byte[] d; Source(byte[] d) { this.d = d; } }
    public static class ImageInfo {
        final Size s; final boolean a;
        ImageInfo(Size s, boolean a) { this.s = s; this.a = a; }
        public Size getSize() { return s; }
        public boolean isAnimated() { return a; }
    }
    public interface OnHeaderDecodedListener { void onHeaderDecoded(ImageDecoder d, ImageInfo i, Source s); }
    private int sample = 1;
    public void setAllocator(int a) { }
    public void setTargetSampleSize(int n) { sample = n; }
    public static Source createSource(File f) { try { return new Source(java.nio.file.Files.readAllBytes(f.toPath())); } catch (IOException e) { return new Source(new byte[0]); } }
    public static Source createSource(ByteBuffer b) { byte[] d = new byte[b.remaining()]; b.duplicate().get(d); return new Source(d); }
    public static Drawable decodeDrawable(Source s, OnHeaderDecodedListener l) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(s.d, 0, s.d.length, o);
        if (o.outWidth <= 0) throw new IOException("Kein lesbares Bild");
        AnimatedImageDrawable a = s.d.length > 6 && s.d[0] == 'G' && s.d[1] == 'I' && s.d[2] == 'F' ? AnimatedImageDrawable.gif(s.d) : null;
        ImageDecoder d = new ImageDecoder();
        l.onHeaderDecoded(d, new ImageInfo(new Size(o.outWidth, o.outHeight), a != null), s);
        if (a != null) return a;
        BitmapFactory.Options p = new BitmapFactory.Options();
        p.inSampleSize = d.sample;
        Bitmap b = BitmapFactory.decodeByteArray(s.d, 0, s.d.length, p);
        if (b == null) throw new IOException("Bild nicht lesbar");
        return new BitmapDrawable(null, b);
    }
}
