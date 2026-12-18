package de.mediathek.rekorder.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Leitet einen Stream direkt aus dem Internet in den Aufnahme-Ordner (SFTP-Server oder lokal).
 * Beim Netzlaufwerk liegt immer nur ein kleiner Puffer im RAM, auf dem Gerät wird nichts gespeichert.
 */
public class Uploader {
    public interface Listener { void changed(Job j, boolean persist); }

    private static final int MAX_FAILS = 20;
    private static final long RESERVE = 50L * 1024 * 1024;

    private final Job job;
    private final Store.Opener opener;
    private final Listener listener;
    private volatile boolean stop;
    private volatile Store sftp;
    private volatile HttpURLConnection http;
    private long lastPersist, speedTime, speedBytes, startDone;
    /** Wartezeit-Faktor zwischen Wiederholungen (für Tests verkürzbar). */
    public long backoffMs = 5000;

    public Uploader(Job job, SftpConfig cfg, Listener l) { this(job, () -> new Store.Net(cfg), l); }

    public Uploader(Job job, Store.Opener opener, Listener l) {
        this.job = job;
        this.opener = opener;
        this.listener = l;
    }

    /** Von außen: sofort anhalten (Teildatei bleibt liegen). */
    public void stop() {
        stop = true;
        synchronized (this) { notifyAll(); }
        new Thread(this::closeAll).start();
    }

    private void closeAll() {
        HttpURLConnection h = http;
        if (h != null) try { h.disconnect(); } catch (Exception ignored) { }
        Store s = sftp;
        if (s != null) s.close();
    }

    /** Läuft, bis fertig, angehalten oder endgültig gescheitert. Setzt job.state. */
    public void run() {
        int fails = 0;
        while (true) {
            long before = job.done;
            Throwable err = null;
            try {
                job.message = "";
                attempt();
                job.state = Job.DONE;
                job.speed = 0;
                listener.changed(job, true);
                return;
            } catch (Throwable e) {
                err = e;
            } finally {
                closeAll();
                sftp = null;
                http = null;
                job.speed = 0;
            }
            if (stop) {
                if (job.state == Job.RUNNING) job.state = Job.PAUSED;
                job.message = "";
                listener.changed(job, true);
                return;
            }
            String why = Sftp.explain(err);
            if (job.done > before + 1000000) fails = 0;
            fails++;
            if (Sftp.isFatal(err) || err instanceof Error || fails >= MAX_FAILS) {
                job.state = Job.ERROR;
                job.message = why;
                listener.changed(job, true);
                return;
            }
            long wait = Math.min(60000, backoffMs * fails);
            job.message = why + " – neuer Versuch " + fails + "/" + MAX_FAILS + " …";
            listener.changed(job, true);
            synchronized (this) {
                if (!stop) try { wait(wait); } catch (InterruptedException ignored) { }
            }
        }
    }

    private void attempt() throws Exception {
        speedTime = 0;
        sftp = opener.open();
        if (stop) throw new IOException("angehalten");
        if (!sftp.dirOk()) throw new FatalException("Zielordner fehlt: " + sftp.where() + " (Platte nicht eingehängt?)");
        if (job.hls) hls(); else direct();
    }

    /** Legt den Dateinamen fest. Rückgabe true: Film liegt bereits komplett auf dem Server. */
    private boolean chooseName(String ext, long size) throws Exception {
        if (!job.remoteName.isEmpty()) return false;
        for (int i = 1; i < 100; i++) {
            String n = job.baseName + (i > 1 ? " (" + i + ")" : "") + ext;
            long have = sftp.size(n);
            if (have >= 0 && have == size) {
                job.remoteName = n;
                job.done = have;
                job.message = "War bereits auf dem Server";
                return true;
            }
            if (have < 0 && sftp.size(n + ".part") < 0) {
                job.remoteName = n;
                listener.changed(job, true);
                return false;
            }
        }
        throw new FatalException("Kein freier Dateiname gefunden");
    }

    private void checkSpace(long needed) throws FatalException {
        long free = sftp.free();
        if (free >= 0 && needed > 0 && free < needed + RESERVE) {
            throw new FatalException("Zu wenig Platz im Zielordner: " + Fmt.bytes(free) + " frei, "
                    + Fmt.bytes(needed) + " nötig");
        }
    }

    // ------------------------------------------------------------------ MP4 direkt

    private void direct() throws Exception {
        long total = Http.size(job.url);
        if (job.remoteName.isEmpty()) {
            String path = job.url.split("[?#]")[0];
            int dot = path.lastIndexOf('.');
            String ext = dot > path.lastIndexOf('/') && path.length() - dot <= 5 ? path.substring(dot).toLowerCase(java.util.Locale.ROOT) : ".mp4";
            if (chooseName(ext, total)) return;
        }
        String part = job.partName();
        long pos = Math.max(0, sftp.size(part));
        // Quelle hat sich geändert -> von vorne
        if (job.total > 0 && total > 0 && job.total != total) pos = 0;
        if (total > 0 && pos > total) pos = 0;
        job.total = total;
        job.done = pos;
        checkSpace(total - pos);
        listener.changed(job, true);

        if (total <= 0 || pos < total) {
            http = Http.open("GET", job.url, pos > 0 ? pos : -1, -1);
            if (pos > 0 && http.getResponseCode() != 206) pos = 0;
            job.done = pos;
            try (InputStream in = http.getInputStream(); OutputStream out = sftp.write(part, pos)) {
                byte[] buf = new byte[128 * 1024];
                int n;
                while (!stop && (n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    progress(n);
                }
            }
        }
        if (stop) throw new IOException("angehalten");
        if (total > 0 && job.done < total) throw new IOException("Verbindung zur Mediathek unterbrochen");
        finish(part, total > 0 ? total : job.done);
    }

    private void finish(String part, long expect) throws Exception {
        long have = sftp.size(part);
        if (have != expect) {
            throw new IOException("Datei auf dem Server unvollständig (" + have + " statt " + expect + ")");
        }
        String target = job.remoteName;
        if (sftp.size(target) >= 0) {
            String old = job.remoteName;
            job.remoteName = "";
            int dot = old.lastIndexOf('.');
            chooseName(old.substring(dot), -2);
            target = job.remoteName;
        }
        sftp.rename(part, target);
        job.total = job.done = expect;
    }

    private void progress(int n) {
        long now = System.currentTimeMillis();
        job.done += n;
        if (speedTime == 0) {
            speedTime = now;
            speedBytes = job.done;
        } else if (now - speedTime >= 2000) {
            long v = (job.done - speedBytes) * 1000 / (now - speedTime);
            job.speed = job.speed == 0 ? v : (job.speed * 2 + v) / 3;
            speedTime = now;
            speedBytes = job.done;
            boolean persist = now - lastPersist > 15000;
            if (persist) lastPersist = now;
            listener.changed(job, persist);
        }
    }

    // ------------------------------------------------------------------ HLS

    private static class Unit {
        Hls.Seg seg;
        boolean audio;
    }

    private final Map<String, byte[]> keyCache = new HashMap<>();

    private byte[] segment(Hls.Seg s) throws Exception {
        byte[] b = Http.getBytes(s.url, s.off, s.len);
        if (s.keyUrl == null) return b;
        byte[] key = keyCache.get(s.keyUrl);
        if (key == null) {
            key = Http.getBytes(s.keyUrl, 0, -1);
            keyCache.put(s.keyUrl, key);
        }
        byte[] iv = s.iv;
        if (iv == null) {
            iv = new byte[16];
            for (int i = 0; i < 8; i++) iv[15 - i] = (byte) (s.seq >> (8 * i));
        }
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        return c.doFinal(b);
    }

    private static Hls.Media media(String url) throws Exception {
        Hls.Media m = Hls.load(url).media;
        if (m == null) throw new FatalException("Unerwartete HLS-Playlist");
        return m;
    }

    private void hls() throws Exception {
        Hls.Media v = media(job.url);
        Hls.Media a = job.audioUrl.isEmpty() ? null : media(job.audioUrl);
        if (a != null && !(a.isFmp4() && v.isFmp4())) {
            throw new FatalException("Getrennte Tonspur in diesem Format wird nicht unterstützt");
        }
        List<Unit> units = new ArrayList<>();
        for (Hls.Seg s : v.segs) { Unit u = new Unit(); u.seg = s; units.add(u); }
        if (a != null) for (Hls.Seg s : a.segs) { Unit u = new Unit(); u.seg = s; u.audio = true; units.add(u); }
        units.sort((x, y) -> Double.compare(x.seg.start, y.seg.start)); // stabil: Bild vor Ton

        long exact = v.exactSize();
        if (exact >= 0 && a != null) exact = a.exactSize() >= 0 ? exact + a.exactSize() : -1;
        if (job.remoteName.isEmpty()) chooseName(v.isFmp4() ? ".mp4" : ".ts", -2);
        String part = job.partName();

        // Wo geht es weiter? Letztes Segment, das sicher vollständig auf dem Server liegt.
        long have = sftp.size(part);
        long pos;
        synchronized (job) {
            if (job.units != units.size()) { job.unitEnds.clear(); job.index.clear(); }
            while (!job.unitEnds.isEmpty() && job.unitEnds.get(job.unitEnds.size() - 1) > have) {
                job.unitEnds.remove(job.unitEnds.size() - 1);
            }
            int n = job.unitEnds.size();
            long resume = n == 0 ? 0 : job.unitEnds.get(n - 1);
            job.index.removeIf(i -> i.pos >= resume);
            job.units = units.size();
            pos = resume;
        }
        job.done = pos;
        job.total = exact > 0 ? exact : job.total;
        checkSpace(exact > 0 ? exact - pos : 0);
        listener.changed(job, true);

        try (OutputStream out = sftp.write(part, pos)) {
            if (pos == 0 && v.isFmp4()) {
                byte[] init = Http.getBytes(v.map.url, v.map.off, v.map.len);
                if (a != null) init = Fmp4.mergeInit(init, Http.getBytes(a.map.url, a.map.off, a.map.len), v.duration);
                out.write(init);
                progress(init.length);
                pos = init.length;
            }
            for (int i = job.unitEnds.size(); i < units.size(); i++) {
                if (stop) throw new IOException("angehalten");
                Unit u = units.get(i);
                byte[] b = fetchWithRetry(u.seg);
                List<Fmp4.Idx> idx = new ArrayList<>();
                if (v.isFmp4()) b = Fmp4.fragment(b, a == null ? 0 : u.audio ? 2 : 1, i + 1, u.seg.off, pos, idx);
                out.write(b);
                pos += b.length;
                synchronized (job) {
                    job.unitEnds.add(pos);
                    job.index.addAll(idx);
                }
                if (exact <= 0) job.total = pos / (i + 1) * units.size();
                progress(b.length);
            }
            if (v.isFmp4()) {
                byte[] m = Fmp4.mfra(job.index);
                out.write(m);
                pos += m.length;
            }
        }
        // Eine frühere, abgebrochene Übertragung kann nie länger als diese gewesen sein -> Größe muss exakt passen
        finish(part, pos);
    }

    private byte[] fetchWithRetry(Hls.Seg s) throws Exception {
        for (int i = 1; ; i++) {
            try {
                return segment(s);
            } catch (IOException e) {
                if (i >= 4 || stop) throw e;
                Thread.sleep(Math.min(backoffMs, 2000) * i);
            }
        }
    }

    /** Teildatei löschen (bestmöglich). */
    public static void deletePart(Job j, Store.Opener o) throws Exception {
        if (j.remoteName.isEmpty()) return;
        try (Store s = o.open()) { s.delete(j.partName()); }
    }
}
