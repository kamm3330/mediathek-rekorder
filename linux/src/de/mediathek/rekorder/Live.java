package de.mediathek.rekorder;

/** Live-Sender für die Logo-Knöpfe; die Adressen sind in den Einstellungen änderbar. */
final class Live {
    static final String[] KEYS = {"ard", "zdf", "zdfneo", "zdfinfo", "3sat", "arte", "hr"};
    static final String[] NAMES = {"Das Erste", "ZDF", "ZDFneo", "ZDFinfo", "3sat", "ARTE", "hr-fernsehen"};
    static final String[] LOGOS = {"live_ard.png", "live_zdf.png", "live_zdfneo.png", "live_zdfinfo.png", "live_3sat.png",
            "live_arte.png", "live_hr.png"};
    static final String[] DEFAULTS = {
            "https://daserste-live.ard-mcdn.de/daserste/live/hls/de/master.m3u8",
            "http://zdf-hls-15.akamaized.net/hls/live/2016498/de/high/master.m3u8",
            "http://zdf-hls-16.akamaized.net/hls/live/2016499/de/high/master.m3u8",
            "http://zdf-hls-17.akamaized.net/hls/live/2016500/de/high/master.m3u8",
            "https://zdf-hls-18.akamaized.net/hls/live/2016501/dach/high/master.m3u8",
            "https://artesimulcast.akamaized.net/hls/live/2030993/artelive_de/index.m3u8",
            "https://hrhls.akamaized.net/hls/live/2024525/hrhls/master.m3u8"};

    private Live() {}

    static String url(int i) {
        String u = Prefs.str("live_" + KEYS[i], "").trim();
        return u.isEmpty() ? DEFAULTS[i] : u;
    }

    /** Leere Adresse = Standard wiederherstellen. */
    static void setUrl(int i, String url) {
        String u = url.trim();
        if (u.isEmpty() || u.equals(DEFAULTS[i])) Prefs.remove("live_" + KEYS[i]);
        else Prefs.set("live_" + KEYS[i], u);
    }
}
