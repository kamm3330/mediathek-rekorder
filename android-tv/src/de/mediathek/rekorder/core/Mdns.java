package de.mediathek.rekorder.core;

import java.io.ByteArrayOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/** IPv4-Adresse zu einem Namen „rechner.local“ (Multicast-DNS, einmalige Anfrage nach RFC 6762, 5.1). */
public final class Mdns {
    private Mdns() {}

    /** null = keine Antwort. Dauert höchstens etwa 2 s. */
    public static String ipv4(String host) {
        try (DatagramSocket s = new DatagramSocket()) {
            ByteArrayOutputStream q = new ByteArrayOutputStream();
            q.write(new byte[]{0x4D, 0x52, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0});
            for (String l : host.replaceAll("\\.$", "").split("\\.")) {
                byte[] b = l.getBytes(StandardCharsets.UTF_8);
                if (b.length == 0 || b.length > 63) return null;
                q.write(b.length);
                q.write(b);
            }
            q.write(new byte[]{0, 0, 1, 0, 1}); // Typ A, Klasse IN
            byte[] req = q.toByteArray(), buf = new byte[4096];
            for (int attempt = 0; attempt < 2; attempt++) {
                s.send(new DatagramPacket(req, req.length, InetAddress.getByAddress(new byte[]{(byte) 224, 0, 0, (byte) 251}), 5353));
                long end = System.nanoTime() + 1_000_000_000L;
                for (long left; (left = (end - System.nanoTime()) / 1_000_000) > 0; ) {
                    s.setSoTimeout((int) left);
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    try { s.receive(p); } catch (SocketTimeoutException e) { break; }
                    String ip = answer(buf, p.getLength(), host.replaceAll("\\.$", ""));
                    if (ip != null) return ip;
                }
            }
        } catch (Exception ignored) { /* kein Netz */ }
        return null;
    }

    private static int u16(byte[] b, int i) { return (b[i] & 255) << 8 | b[i + 1] & 255; }

    private static int skipName(byte[] b, int i) {
        while (b[i] != 0) {
            if ((b[i] & 0xC0) == 0xC0) return i + 2;
            i += (b[i] & 63) + 1;
        }
        return i + 1;
    }

    private static String name(byte[] b, int i) {
        StringBuilder r = new StringBuilder();
        for (int hops = 0; b[i] != 0 && hops < 64; hops++) {
            if ((b[i] & 0xC0) == 0xC0) { i = u16(b, i) & 0x3FFF; continue; }
            int n = b[i] & 63;
            r.append(r.length() > 0 ? "." : "").append(new String(b, i + 1, n, StandardCharsets.UTF_8));
            i += n + 1;
        }
        return r.toString();
    }

    private static String answer(byte[] b, int len, String host) {
        try {
            int i = 12, records = u16(b, 6) + u16(b, 8) + u16(b, 10);
            for (int n = u16(b, 4); n > 0; n--) i = skipName(b, i) + 4;
            for (; records > 0 && i < len; records--) {
                String who = name(b, i);
                i = skipName(b, i);
                int type = u16(b, i), size = u16(b, i + 8);
                i += 10;
                if (type == 1 && size == 4 && i + 4 <= len && who.equalsIgnoreCase(host)) return (b[i] & 255) + "." + (b[i + 1] & 255) + "." + (b[i + 2] & 255) + "." + (b[i + 3] & 255);
                i += size;
            }
        } catch (IndexOutOfBoundsException ignored) { /* kaputtes Paket */ }
        return null;
    }
}
