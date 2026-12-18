package de.mediathek.rekorder.core;

public class SftpConfig {
    public String host = "", user = "", pass = "", dir = "", hostKey = "";
    public int port = 22;

    public boolean isComplete() {
        return !host.isEmpty() && !user.isEmpty() && !dir.isEmpty() && port > 0 && port < 65536;
    }

    /** Zielordner ohne Schrägstrich am Ende. */
    public String cleanDir() {
        String d = dir.trim();
        while (d.length() > 1 && d.endsWith("/")) d = d.substring(0, d.length() - 1);
        return d;
    }

    public String path(String name) {
        String d = cleanDir();
        return d.equals("/") ? "/" + name : d + "/" + name;
    }

    public String display() { return user + "@" + host + (port == 22 ? "" : ":" + port) + ":" + cleanDir(); }
}
