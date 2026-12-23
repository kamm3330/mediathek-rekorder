package android.os;

public class ParcelFileDescriptor implements java.io.Closeable {
    public static final int MODE_READ_ONLY = 0x10000000;
    public final java.io.File file;
    private ParcelFileDescriptor(java.io.File f) { file = f; }
    public static ParcelFileDescriptor open(java.io.File f, int mode) throws java.io.FileNotFoundException {
        if (!f.exists()) throw new java.io.FileNotFoundException(f.getPath());
        return new ParcelFileDescriptor(f);
    }
    @Override public void close() { }
}
