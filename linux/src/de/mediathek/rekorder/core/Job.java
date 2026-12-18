package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Ein Speicherauftrag. */
public class Job {
    public static final int WAITING = 0, RUNNING = 1, PAUSED = 2, DONE = 3, ERROR = 4;

    public long id;
    public String title = "", channel = "", quality = "", url = "", audioUrl = "", baseName = "";
    public boolean hls;
    /** Ziel ist der lokale Download-Ordner statt des Netzlaufwerks. */
    public boolean local;

    /** Endgültiger Dateiname auf dem Server; leer, bis der Auftrag erstmals gestartet wurde. */
    public volatile String remoteName = "", message = "";
    public volatile int state = WAITING;
    /** Gesamtgröße (bei HLS geschätzt) oder -1, und bereits auf dem Server liegende Bytes. */
    public volatile long total = -1, done;

    /** Nur HLS: Dateiposition nach jedem fertigen Segment, dazu Suchindex. */
    public final List<Long> unitEnds = new ArrayList<>();
    public final List<Fmp4.Idx> index = new ArrayList<>();
    public int units;

    // nur zur Anzeige
    public volatile long speed;

    public String partName() { return remoteName + ".part"; }

    public int percent() {
        if (state == DONE) return 100;
        if (hls) synchronized (this) { return units > 0 ? (int) Math.min(99, 100L * unitEnds.size() / units) : 0; }
        return total > 0 ? (int) Math.min(99, done * 100 / total) : 0;
    }

    public synchronized JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("title", title).put("channel", channel).put("quality", quality).put("url", url)
                .put("audioUrl", audioUrl).put("baseName", baseName).put("hls", hls).put("local", local).put("remoteName", remoteName)
                .put("message", message).put("state", state).put("total", total).put("done", done).put("units", units);
        JSONArray e = new JSONArray(), x = new JSONArray();
        if (state != DONE) {
            for (Long l : unitEnds) e.put(l.longValue());
            for (Fmp4.Idx i : index) x.put(i.track).put(i.time).put(i.pos);
        }
        return o.put("unitEnds", e).put("index", x);
    }

    public static Job fromJson(JSONObject o) throws JSONException {
        Job j = new Job();
        j.id = o.getLong("id");
        j.title = o.getString("title");
        j.channel = o.optString("channel");
        j.quality = o.optString("quality");
        j.url = o.getString("url");
        j.audioUrl = o.optString("audioUrl");
        j.baseName = o.getString("baseName");
        j.hls = o.getBoolean("hls");
        j.local = o.optBoolean("local");
        j.remoteName = o.optString("remoteName");
        j.message = o.optString("message");
        j.state = o.getInt("state");
        j.total = o.getLong("total");
        j.done = o.getLong("done");
        j.units = o.optInt("units");
        JSONArray e = o.getJSONArray("unitEnds"), x = o.getJSONArray("index");
        for (int i = 0; i < e.length(); i++) j.unitEnds.add(e.getLong(i));
        for (int i = 0; i + 2 < x.length(); i += 3) j.index.add(new Fmp4.Idx(x.getInt(i), x.getLong(i + 1), x.getLong(i + 2)));
        return j;
    }
}
