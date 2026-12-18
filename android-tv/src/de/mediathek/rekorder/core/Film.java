package de.mediathek.rekorder.core;

import org.json.JSONException;
import org.json.JSONObject;

/** Ein Treffer von MediathekViewWeb. */
public class Film {
    public String channel, topic, title, description, urlHd, urlStd, urlLow;
    public long timestamp, duration, size;
    /** Zwischengespeicherter Merkliste-Schlüssel (nur zur Laufzeit). */
    public transient String key;

    public static Film fromJson(JSONObject o) {
        Film f = new Film();
        f.channel = str(o, "channel");
        f.topic = str(o, "topic");
        f.title = str(o, "title");
        f.description = str(o, "description");
        f.urlHd = str(o, "url_video_hd");
        f.urlStd = str(o, "url_video");
        f.urlLow = str(o, "url_video_low");
        f.timestamp = o.optLong("timestamp", 0);
        f.duration = o.optLong("duration", 0);
        f.size = o.optLong("size", 0);
        return f;
    }

    public String toJson() {
        try {
            return new JSONObject().put("channel", channel).put("topic", topic).put("title", title)
                    .put("description", description).put("url_video_hd", urlHd).put("url_video", urlStd)
                    .put("url_video_low", urlLow).put("timestamp", timestamp).put("duration", duration)
                    .put("size", size).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String str(JSONObject o, String k) {
        return o.isNull(k) ? "" : o.optString(k, "").trim();
    }

    /** Hörfassung / Gebärdensprache usw. */
    public boolean isAccessibleVersion() {
        String t = (title + " " + topic).toLowerCase(java.util.Locale.GERMAN);
        return t.contains("audiodeskription") || t.contains("hörfassung") || t.contains("gebärdensprache")
                || t.contains("klare sprache") || t.contains("(ad)") || t.contains("mit ad)");
    }

    public boolean isTrailer() {
        String t = title.toLowerCase(java.util.Locale.GERMAN);
        return t.startsWith("trailer") || t.contains("(trailer)") || t.endsWith("trailer");
    }
}
