package de.mediathek.rekorder.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Fügt getrennte fMP4-Bild- und Tonspuren (z. B. ARTE) im Vorbeiströmen zu einer
 * einzigen MP4-Datei zusammen - ohne Zwischenspeicherung und ohne ffmpeg.
 */
public final class Fmp4 {
    /** Eintrag für den Suchindex am Dateiende. */
    public static class Idx {
        public final int track;
        public final long time, pos;
        public Idx(int track, long time, long pos) { this.track = track; this.time = time; this.pos = pos; }
    }

    interface Visitor { void box(String type, int start, int hdr, int end) throws FatalException; }

    private Fmp4() {}

    static void walk(byte[] b, int from, int to, Visitor v) throws FatalException {
        ByteBuffer bb = ByteBuffer.wrap(b);
        int p = from;
        while (p + 8 <= to) {
            long size = bb.getInt(p) & 0xffffffffL;
            int hdr = 8;
            if (size == 1) {
                if (p + 16 > to) break;
                size = bb.getLong(p + 8);
                hdr = 16;
            } else if (size == 0) size = to - p;
            if (size < hdr || p + size > to) throw new FatalException("Beschädigtes MP4-Segment");
            v.box(new String(b, p + 4, 4, StandardCharsets.ISO_8859_1), p, hdr, (int) (p + size));
            p += (int) size;
        }
    }

    private static byte[] slice(byte[] b, int s, int e) { return java.util.Arrays.copyOfRange(b, s, e); }

    private static byte[] box(String type, byte[]... parts) {
        int n = 8;
        for (byte[] p : parts) n += p.length;
        ByteBuffer o = ByteBuffer.allocate(n);
        o.putInt(n).put(type.getBytes(StandardCharsets.ISO_8859_1));
        for (byte[] p : parts) o.put(p);
        return o.array();
    }

    private static class Init {
        byte[] ftyp, mvhd, trak, trex;
        int traks;
    }

    private static Init parseInit(byte[] b) throws FatalException {
        Init in = new Init();
        walk(b, 0, b.length, (t, s, h, e) -> {
            if (t.equals("ftyp")) in.ftyp = slice(b, s, e);
            if (t.equals("moov")) walk(b, s + h, e, (t2, s2, h2, e2) -> {
                if (t2.equals("mvhd")) in.mvhd = slice(b, s2, e2);
                if (t2.equals("pssh")) throw new FatalException("Kopiergeschützter Stream");
                if (t2.equals("trak")) { in.trak = slice(b, s2, e2); in.traks++; }
                if (t2.equals("mvex")) walk(b, s2 + h2, e2, (t3, s3, h3, e3) -> {
                    if (t3.equals("trex")) in.trex = slice(b, s3, e3);
                });
            });
        });
        if (in.mvhd == null || in.trak == null || in.trex == null) throw new FatalException("Unbekanntes MP4-Format");
        return in;
    }

    private static void setTrackId(byte[] trak, int id) throws FatalException {
        walk(trak, 8, trak.length, (t, s, h, e) -> {
            if (t.equals("tkhd")) ByteBuffer.wrap(trak).putInt(s + h + (trak[s + h] == 1 ? 20 : 12), id);
        });
    }

    /** Gemeinsamer Dateikopf für Bild (Spur 1) und Ton (Spur 2). */
    public static byte[] mergeInit(byte[] video, byte[] audio, double seconds) throws FatalException {
        Init v = parseInit(video), a = parseInit(audio);
        if (v.traks != 1 || a.traks != 1) throw new FatalException("Unerwartete Spuranzahl im Stream");
        setTrackId(v.trak, 1);
        setTrackId(a.trak, 2);
        ByteBuffer.wrap(v.trex).putInt(12, 1);
        ByteBuffer.wrap(a.trex).putInt(12, 2);
        ByteBuffer mv = ByteBuffer.wrap(v.mvhd);
        boolean v1 = v.mvhd[8] == 1;
        long scale = mv.getInt(v1 ? 28 : 20) & 0xffffffffL;
        mv.putInt(v.mvhd.length - 4, 3);
        ByteBuffer d = ByteBuffer.allocate(12);
        d.putInt(0x01000000).putLong(Math.round(seconds * scale));
        byte[] mvex = box("mvex", box("mehd", d.array()), v.trex, a.trex);
        byte[] moov = box("moov", v.mvhd, v.trak, a.trak, mvex);
        byte[] ftyp = v.ftyp != null ? v.ftyp : box("ftyp", "iso6\0\0\0\0iso6mp41".getBytes(StandardCharsets.ISO_8859_1));
        return concat(ftyp, moov);
    }

    private static byte[] concat(byte[]... x) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : x) o.write(b, 0, b.length);
        return o.toByteArray();
    }

    /**
     * Passt ein Segment an seine neue Position an.
     * @param track  neue Spurnummer oder 0 = unverändert lassen
     * @param srcPos Position des Segments in der Quelldatei
     * @param dstPos Position in der Zieldatei
     */
    public static byte[] fragment(byte[] seg, int track, int seq, long srcPos, long dstPos, List<Idx> index)
            throws FatalException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(seg.length);
        boolean[] first = {true};
        walk(seg, 0, seg.length, (t, s, h, e) -> {
            if (t.equals("moof")) {
                long newPos = dstPos + out.size();
                byte[] m = slice(seg, s, e);
                ByteBuffer mb = ByteBuffer.wrap(m);
                walk(m, h, m.length, (t2, s2, h2, e2) -> {
                    if (t2.equals("mfhd")) mb.putInt(s2 + h2 + 4, seq);
                    if (t2.equals("traf")) {
                        int[] id = {0};
                        long[] time = {-1};
                        walk(m, s2 + h2, e2, (t3, s3, h3, e3) -> {
                            int p = s3 + h3;
                            if (t3.equals("tfhd")) {
                                if (track > 0) mb.putInt(p + 4, track);
                                id[0] = mb.getInt(p + 4);
                                if ((mb.getInt(p) & 1) != 0) {
                                    mb.putLong(p + 8, mb.getLong(p + 8) - (srcPos + s) + newPos);
                                }
                            }
                            if (t3.equals("tfdt")) time[0] = m[p] == 1 ? mb.getLong(p + 4) : mb.getInt(p + 4) & 0xffffffffL;
                        });
                        if (first[0] && time[0] >= 0) index.add(new Idx(id[0], time[0], newPos));
                    }
                });
                first[0] = false;
                out.write(m, 0, m.length);
            } else if (t.equals("mdat")) {
                out.write(seg, s, e - s);
            }
        });
        return out.toByteArray();
    }

    /** Suchindex (mfra) für das Dateiende, damit Player schnell spulen können. */
    public static byte[] mfra(List<Idx> index) {
        java.util.TreeMap<Integer, java.util.ArrayList<Idx>> byTrack = new java.util.TreeMap<>();
        for (Idx i : index) byTrack.computeIfAbsent(i.track, k -> new java.util.ArrayList<>()).add(i);
        ByteArrayOutputStream tf = new ByteArrayOutputStream();
        for (java.util.Map.Entry<Integer, java.util.ArrayList<Idx>> en : byTrack.entrySet()) {
            ByteBuffer b = ByteBuffer.allocate(16 + en.getValue().size() * 19);
            b.putInt(0x01000000).putInt(en.getKey()).putInt(0).putInt(en.getValue().size());
            for (Idx i : en.getValue()) b.putLong(i.time).putLong(i.pos).put((byte) 1).put((byte) 1).put((byte) 1);
            byte[] x = box("tfra", b.array());
            tf.write(x, 0, x.length);
        }
        byte[] body = tf.toByteArray();
        byte[] mfro = box("mfro", ByteBuffer.allocate(8).putInt(0).putInt(8 + body.length + 16).array());
        return box("mfra", body, mfro);
    }
}
