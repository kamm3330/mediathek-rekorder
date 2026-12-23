package android.util;

import java.io.*;
import java.nio.file.*;
public class AtomicFile {
    private final File f, tmp;
    public AtomicFile(File f) { this.f = f; tmp = new File(f.getPath() + ".new"); }
    public File getBaseFile() { return f; }
    public FileOutputStream startWrite() throws IOException { f.getParentFile().mkdirs(); return new FileOutputStream(tmp); }
    public void finishWrite(FileOutputStream o) {
        try {
            o.flush(); o.getFD().sync(); o.close();
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { e.printStackTrace(); }
    }
    public void failWrite(FileOutputStream o) { try { if (o != null) o.close(); } catch (IOException ignored) { } tmp.delete(); }
    public byte[] readFully() throws IOException { return Files.readAllBytes(f.toPath()); }
    public FileInputStream openRead() throws FileNotFoundException { return new FileInputStream(f); }
    public void delete() { f.delete(); tmp.delete(); }
}
