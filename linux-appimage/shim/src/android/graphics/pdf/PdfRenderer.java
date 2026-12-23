package android.graphics.pdf;

import android.graphics.*;
import java.awt.Graphics2D;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.*;
/** PDF-Anzeige über PDFBox. */
public class PdfRenderer implements AutoCloseable {
    private final PDDocument doc;
    private final org.apache.pdfbox.rendering.PDFRenderer r;
    public PdfRenderer(android.os.ParcelFileDescriptor f) throws IOException {
        try { doc = PDDocument.load(f.file, org.apache.pdfbox.io.MemoryUsageSetting.setupMixed(64L << 20)); }
        catch (org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException e) { throw new SecurityException("password required"); }
        r = new org.apache.pdfbox.rendering.PDFRenderer(doc);
        r.setSubsamplingAllowed(true);
    }
    public int getPageCount() { return doc.getNumberOfPages(); }
    public Page openPage(int i) { return new Page(i); }
    @Override public void close() { try { doc.close(); } catch (IOException ignored) { } }
    public class Page implements AutoCloseable {
        public static final int RENDER_MODE_FOR_DISPLAY = 1;
        private final int i, w, h;
        Page(int i) {
            this.i = i;
            PDPage p = doc.getPage(i);
            org.apache.pdfbox.pdmodel.common.PDRectangle b = p.getCropBox();
            boolean turn = p.getRotation() % 180 != 0;
            w = Math.max(1, Math.round(turn ? b.getHeight() : b.getWidth()));
            h = Math.max(1, Math.round(turn ? b.getWidth() : b.getHeight()));
        }
        public int getWidth() { return w; }
        public int getHeight() { return h; }
        public void render(Bitmap b, Rect clip, Matrix m, int mode) {
            Graphics2D g = b.img.createGraphics();
            Canvas.hints(g);
            try { r.renderPageToGraphics(i, g, (float) b.getWidth() / w, (float) b.getHeight() / h); }
            catch (IOException e) { throw new IllegalStateException(e.getMessage(), e); }
            finally { g.dispose(); }
        }
        @Override public void close() { }
    }
}
