package de.mediathek.rekorder.core;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Aufnahme-Ordner: entweder auf dem Netzlaufwerk (SFTP) oder lokal auf dem Gerät. Namen sind immer relativ zum Ordner. */
public interface Store extends Closeable {
    /** Öffnet eine Verbindung bzw. den Ordner. */
    interface Opener { Store open() throws Exception; }

    /** Ordner zur Anzeige. */
    String where();

    /** Gibt es den Ordner? */
    boolean dirOk() throws Exception;

    /** Größe oder -1, wenn nicht vorhanden. */
    long size(String name) throws Exception;

    /** Änderungszeit in Sekunden oder -1. */
    long mtime(String name) throws Exception;

    /** Freier Platz in Bytes oder -1. */
    long free();

    void rename(String from, String to) throws Exception;

    /** Löschen; fehlende Datei ist kein Fehler. */
    void delete(String name) throws Exception;

    /** Schreibstrom ab Position pos (0 = neu anlegen). */
    OutputStream write(String name, long pos) throws Exception;

    InputStream read(String name, long pos) throws Exception;

    /** Alle .mp4/.ts-Dateien, neueste zuerst. */
    List<Sftp.Video> videos() throws Exception;

    /** Unterordner anlegen, falls es ihn nicht gibt. */
    void mkdir(String name) throws Exception;

    /** Namen der Dateien in einem Unterordner ("" = dieser Ordner). */
    List<String> names(String sub) throws Exception;

    @Override void close();

    static boolean isVideo(String name) {
        String l = name.toLowerCase(Locale.ROOT);
        return !name.startsWith(".") && (l.endsWith(".mp4") || l.endsWith(".ts") || l.endsWith(".mp3"));
    }

    // ------------------------------------------------------------------ Netzlaufwerk

    final class Net implements Store {
        public final Sftp sftp;
        private final SftpConfig cfg;

        public Net(SftpConfig cfg) throws Exception {
            this.cfg = cfg;
            sftp = Sftp.open(cfg);
        }

        @Override public String where() { return cfg.cleanDir(); }
        @Override public boolean dirOk() throws Exception { return sftp.isDir(cfg.cleanDir()); }
        @Override public long size(String n) throws Exception { return sftp.size(cfg.path(n)); }
        @Override public long mtime(String n) throws Exception { return sftp.mtime(cfg.path(n)); }
        @Override public long free() { return sftp.free(cfg.cleanDir()); }
        @Override public void rename(String a, String b) throws Exception { sftp.rename(cfg.path(a), cfg.path(b)); }
        @Override public void delete(String n) throws Exception { sftp.delete(cfg.path(n)); }
        @Override public OutputStream write(String n, long pos) throws Exception { return sftp.write(cfg.path(n), pos); }
        @Override public InputStream read(String n, long pos) throws Exception { return sftp.ch.get(Sftp.esc(cfg.path(n)), null, pos); }
        @Override public List<Sftp.Video> videos() throws Exception { return sftp.videos(cfg.cleanDir()); }
        @Override public void mkdir(String n) throws Exception {
            if (sftp.isDir(cfg.path(n))) return;
            try {
                sftp.ch.mkdir(Sftp.esc(cfg.path(n)));
            } catch (com.jcraft.jsch.SftpException e) {
                if (!sftp.isDir(cfg.path(n))) throw e; // sonst war ein anderes Gerät schneller
            }
        }
        @Override public List<String> names(String sub) throws Exception {
            List<String> r = new ArrayList<>();
            for (com.jcraft.jsch.ChannelSftp.LsEntry e : sftp.ch.ls(Sftp.esc(sub.isEmpty() ? cfg.cleanDir() : cfg.path(sub)))) if (!e.getAttrs().isDir()) r.add(e.getFilename());
            return r;
        }
        @Override public void close() { sftp.close(); }
    }

    // ------------------------------------------------------------------ Lokal

    final class Local implements Store {
        private final File dir;

        public Local(File dir) { this.dir = dir; }

        private File f(String n) { return new File(dir, n); }

        @Override public String where() { return dir.getAbsolutePath(); }

        @Override public boolean dirOk() {
            if (!dir.isDirectory()) dir.mkdirs();
            return dir.isDirectory();
        }

        @Override public long size(String n) { File x = f(n); return x.isFile() ? x.length() : -1; }
        @Override public long mtime(String n) { File x = f(n); return x.isFile() ? x.lastModified() / 1000 : -1; }

        @Override public long free() {
            long u = dir.getUsableSpace();
            return u > 0 ? u : -1;
        }

        @Override public void rename(String a, String b) throws IOException {
            if (!f(a).renameTo(f(b))) throw new IOException("Umbenennen fehlgeschlagen: " + a);
        }

        @Override public void delete(String n) throws IOException {
            File x = f(n);
            if (x.exists() && !x.delete()) throw new IOException("Löschen nicht erlaubt: " + x.getAbsolutePath());
        }

        @Override public OutputStream write(String n, long pos) throws IOException {
            dirOk();
            RandomAccessFile r = new RandomAccessFile(f(n), "rw");
            r.setLength(Math.max(0, pos));
            r.seek(Math.max(0, pos));
            return new OutputStream() {
                @Override public void write(int b) throws IOException { r.write(b); }
                @Override public void write(byte[] b, int o, int l) throws IOException { r.write(b, o, l); }
                @Override public void close() throws IOException { r.close(); }
            };
        }

        @Override public InputStream read(String n, long pos) throws IOException {
            FileInputStream in = new FileInputStream(f(n));
            if (pos > 0 && in.skip(pos) != pos) { in.close(); throw new IOException("Datei kürzer als erwartet"); }
            return in;
        }

        @Override public List<Sftp.Video> videos() throws FileNotFoundException {
            List<Sftp.Video> r = new ArrayList<>();
            File[] all = dir.listFiles();
            if (all == null) return r;
            for (File x : all) {
                if (!x.isFile() || !isVideo(x.getName())) continue;
                Sftp.Video v = new Sftp.Video();
                v.name = x.getName();
                v.size = x.length();
                v.mtime = x.lastModified() / 1000;
                v.local = true;
                r.add(v);
            }
            r.sort((a, b) -> Long.compare(b.mtime, a.mtime));
            return r;
        }

        @Override public void mkdir(String n) throws IOException {
            if (!f(n).isDirectory() && !f(n).mkdirs()) throw new IOException("Ordner nicht anlegbar: " + f(n));
        }

        @Override public List<String> names(String sub) {
            List<String> r = new ArrayList<>();
            File[] all = f(sub).listFiles();
            if (all != null) for (File x : all) if (x.isFile()) r.add(x.getName());
            return r;
        }

        @Override public void close() { }
    }

    // ------------------------------------------------------------------ Unterordner „config“

    /**
     * Ordner „config“ im Aufnahme-Ordner für alle Text- und Einstellungsdateien. Dateien, die noch aus älteren Versionen direkt im
     * Aufnahme-Ordner liegen, werden beim ersten Zugriff hierher kopiert; das Original bleibt für Geräte mit alter Version liegen.
     */
    final class Config implements Store {
        public static final String DIR = "config";
        private final Store s;

        public Config(Store s) throws Exception {
            this.s = s;
            try {
                if (!s.dirOk()) throw new FatalException("Aufnahme-Ordner fehlt: " + s.where()); // Platte nicht eingehängt? Dann nichts anlegen
                s.mkdir(DIR);
            } catch (Exception e) {
                s.close();
                throw e;
            }
        }

        private static String n(String name) { return DIR + "/" + name; }

        private void adopt(String name) throws Exception {
            if (name.contains("/") || s.mtime(n(name)) >= 0 || s.mtime(name) < 0) return;
            byte[] b;
            try (InputStream in = s.read(name, 0)) { b = Http.readAll(in, 16 * 1024 * 1024); }
            String part = n("." + name + ".part"); // erst fertig schreiben, dann umbenennen
            try (OutputStream o = s.write(part, 0)) { o.write(b); }
            s.rename(part, n(name));
        }

        @Override public String where() { return s.where().replaceAll("/+$", "") + "/" + DIR; }
        @Override public boolean dirOk() { return true; }
        @Override public long size(String name) throws Exception { return s.size(n(name)); }
        @Override public long mtime(String name) throws Exception { adopt(name); return s.mtime(n(name)); }
        @Override public long free() { return s.free(); }
        @Override public void rename(String a, String b) throws Exception { s.rename(n(a), n(b)); }
        @Override public void delete(String name) throws Exception { s.delete(n(name)); }
        @Override public OutputStream write(String name, long pos) throws Exception { return s.write(n(name), pos); }
        @Override public InputStream read(String name, long pos) throws Exception {
            adopt(name);
            return s.read(name.contains("/") && s.mtime(n(name)) < 0 ? name : n(name), pos); // Unterordner werden nicht kopiert
        }
        @Override public List<Sftp.Video> videos() { return new ArrayList<>(); }
        @Override public void mkdir(String name) throws Exception { s.mkdir(n(name)); }
        @Override public List<String> names(String sub) throws Exception { return s.names(sub.isEmpty() ? DIR : n(sub)); }
        @Override public void close() { s.close(); }
    }
}
