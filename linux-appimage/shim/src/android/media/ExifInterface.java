package android.media;

import java.io.*;
/** Nur die Drehung (Orientation) aus JPEG-Bildern. */
public class ExifInterface {
    public static final String TAG_ORIENTATION = "Orientation";
    public static final int ORIENTATION_UNDEFINED = 0, ORIENTATION_NORMAL = 1, ORIENTATION_FLIP_HORIZONTAL = 2, ORIENTATION_ROTATE_180 = 3, ORIENTATION_FLIP_VERTICAL = 4,
            ORIENTATION_TRANSPOSE = 5, ORIENTATION_ROTATE_90 = 6, ORIENTATION_TRANSVERSE = 7, ORIENTATION_ROTATE_270 = 8;
    private int o = -1;
    public ExifInterface(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(new BufferedInputStream(in));
        try {
            if (d.readUnsignedShort() != 0xFFD8) return;
            while (true) {
                int m = d.readUnsignedShort(), n = d.readUnsignedShort() - 2;
                if (m == 0xFFDA || (m & 0xFF00) != 0xFF00) return;
                byte[] b = new byte[n];
                d.readFully(b);
                if (m == 0xFFE1 && n > 14 && b[0] == 'E' && b[1] == 'x' && b[2] == 'i' && b[3] == 'f') { parse(b); return; }
            }
        } catch (EOFException | IndexOutOfBoundsException ignored) { }
    }
    private void parse(byte[] b) {
        java.nio.ByteBuffer t = java.nio.ByteBuffer.wrap(b, 6, b.length - 6).slice();
        t.order(t.get(0) == 'I' ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
        int p = t.getInt(4), n = t.getShort(p) & 0xFFFF;
        for (int i = 0; i < n; i++) if ((t.getShort(p + 2 + i * 12) & 0xFFFF) == 0x0112) o = t.getShort(p + 2 + i * 12 + 8);
    }
    public int getAttributeInt(String k, int d) { return TAG_ORIENTATION.equals(k) && o >= 0 ? o : d; }
}
