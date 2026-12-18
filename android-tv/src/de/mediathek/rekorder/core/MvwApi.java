package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Suche bei mediathekviewweb.de. Versteht dieselbe Suchsyntax wie die Webseite. */
public final class MvwApi {
    public static final int PAGE = 50;

    public static class Result {
        public final List<Film> films = new ArrayList<>();
        public long total;
        public int rawCount;
    }

    private MvwApi() {}

    /**
     * !Sender  #Thema  +Titel  *Beschreibung  &gt;Minuten  &lt;Minuten; alles andere: Thema oder Titel.
     */
    static JSONObject buildQuery(String text, String channel, int minMinutes, String sortBy, boolean desc, int offset)
            throws JSONException {
        JSONArray queries = new JSONArray();
        StringBuilder generic = new StringBuilder();
        int durMin = minMinutes * 60, durMax = -1;
        for (String tok : text.trim().split("\\s+")) {
            if (tok.isEmpty()) continue;
            char c = tok.charAt(0);
            String rest = tok.substring(1);
            if ("!#+*<>".indexOf(c) >= 0 && !rest.isEmpty()) {
                if (c == '>' || c == '<') {
                    try {
                        int m = Integer.parseInt(rest);
                        if (c == '>') durMin = Math.max(durMin, m * 60); else durMax = m * 60;
                        continue;
                    } catch (NumberFormatException ignored) { /* normaler Suchtext */ }
                } else {
                    String field = c == '!' ? "channel" : c == '#' ? "topic" : c == '+' ? "title" : "description";
                    for (String part : rest.split(",")) {
                        if (!part.isEmpty()) queries.put(query(part, field));
                    }
                    continue;
                }
            }
            generic.append(generic.length() > 0 ? " " : "").append(tok);
        }
        if (generic.length() > 0) queries.put(query(generic.toString(), "topic", "title"));
        if (channel != null && !channel.isEmpty()) queries.put(query(channel, "channel"));
        JSONObject o = new JSONObject();
        o.put("queries", queries);
        o.put("sortBy", sortBy);
        o.put("sortOrder", desc ? "desc" : "asc");
        o.put("future", false);
        o.put("offset", offset);
        o.put("size", PAGE);
        if (durMin > 0) o.put("duration_min", durMin);
        if (durMax > 0) o.put("duration_max", durMax);
        return o;
    }

    private static JSONObject query(String q, String... fields) throws JSONException {
        JSONArray f = new JSONArray();
        for (String s : fields) f.put(s);
        return new JSONObject().put("fields", f).put("query", q);
    }

    public static Result search(String text, String channel, int minMinutes, String sortBy, boolean desc, int offset)
            throws IOException, JSONException {
        byte[] body = buildQuery(text, channel, minMinutes, sortBy, desc, offset).toString()
                .getBytes(StandardCharsets.UTF_8);
        HttpURLConnection c = (HttpURLConnection) new URL("https://mediathekviewweb.de/api/query").openConnection();
        try {
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/plain");
            c.setRequestProperty("User-Agent", "MediathekRekorder/1.0 (Android TV)");
            try (OutputStream os = c.getOutputStream()) { os.write(body); }
            int code = c.getResponseCode();
            InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
            String txt = in == null ? "" : new String(Http.readAll(in, 16 * 1024 * 1024), StandardCharsets.UTF_8);
            if (code >= 400) throw new IOException("MediathekViewWeb antwortet mit HTTP " + code);
            JSONObject root = new JSONObject(txt);
            JSONObject res = root.optJSONObject("result");
            if (res == null) throw new IOException("MediathekViewWeb: " + root.opt("err"));
            Result r = new Result();
            JSONArray a = res.getJSONArray("results");
            r.rawCount = a.length();
            for (int i = 0; i < a.length(); i++) {
                Film f = Film.fromJson(a.getJSONObject(i));
                if (!f.urlStd.isEmpty() || !f.urlHd.isEmpty() || !f.urlLow.isEmpty()) r.films.add(f);
            }
            JSONObject qi = res.optJSONObject("queryInfo");
            r.total = qi == null ? r.films.size() : qi.optLong("totalResults", r.films.size());
            return r;
        } finally {
            c.disconnect();
        }
    }
}
