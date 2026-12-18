package de.mediathek.rekorder;

import android.content.Context;

/** Live-Sender für die Logo-Knöpfe; die Adressen sind in den Einstellungen änderbar. */
final class Live {
    static final String[] KEYS = {"ard", "zdf", "zdfneo", "zdfinfo", "3sat", "arte", "hr"};
    static final String[] NAMES = {"Das Erste", "ZDF", "ZDFneo", "ZDFinfo", "3sat", "ARTE", "hr-fernsehen"};
    static final int[] LOGOS = {R.drawable.live_ard, R.drawable.live_zdf, R.drawable.live_zdfneo, R.drawable.live_zdfinfo,
            R.drawable.live_3sat, R.drawable.live_arte, R.drawable.live_hr};
    static final String[] DEFAULTS = {
            "https://daserste-live.ard-mcdn.de/daserste/live/hls/de/master.m3u8",
            "http://zdf-hls-15.akamaized.net/hls/live/2016498/de/high/master.m3u8",
            "http://zdf-hls-16.akamaized.net/hls/live/2016499/de/high/master.m3u8",
            "http://zdf-hls-17.akamaized.net/hls/live/2016500/de/high/master.m3u8",
            "https://zdf-hls-18.akamaized.net/hls/live/2016501/dach/high/master.m3u8",
            "https://artesimulcast.akamaized.net/hls/live/2030993/artelive_de/index.m3u8",
            "https://hrhls.akamaized.net/hls/live/2024525/hrhls/master.m3u8"};

    private Live() {}

    static String url(Context c, int i) {
        String u = Prefs.sp(c).getString("live_" + KEYS[i], "").trim();
        return u.isEmpty() ? DEFAULTS[i] : u;
    }

    /** Leere Adresse = Standard wiederherstellen. */
    static void setUrl(Context c, int i, String url) {
        String u = url.trim();
        if (u.isEmpty() || u.equals(DEFAULTS[i])) Prefs.sp(c).edit().remove("live_" + KEYS[i]).apply();
        else Prefs.sp(c).edit().putString("live_" + KEYS[i], u).apply();
    }
}
