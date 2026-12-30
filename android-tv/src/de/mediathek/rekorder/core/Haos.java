package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Home Assistant (REST-API): Geräte lesen und schalten. Die App spricht selbst mit dem Server, der Token steht nur im
 * Kopf der Anfragen. Die Adresse darf auch ein vorgeschalteter Proxy mit eigenem Pfad sein (…/pfad/api).
 */
public final class Haos {
    /** Gerätearten, die sich ein- und ausschalten bzw. auslösen lassen. Schlösser und Alarmanlagen fehlen mit Absicht. */
    public static final List<String> DOMAINS = Arrays.asList("light", "switch", "input_boolean", "fan", "cover", "climate", "humidifier",
            "media_player", "vacuum", "siren", "group", "automation", "scene", "script", "button", "input_button");
    public static final List<String> DOMAIN_NAMES = Arrays.asList("Licht", "Schalter", "Schalter (Helfer)", "Ventilator", "Rollladen", "Heizung/Klima", "Luftbefeuchter",
            "Mediengerät", "Staubsauger", "Sirene", "Gruppe", "Automation", "Szene", "Skript", "Taste", "Taste (Helfer)");

    public static final class Entity {
        public String id = "", name = "", state = "", area = "";
        public boolean hidden;
        /** 0–100 oder -1 (nur Licht). */
        public int brightness = -1;
        public boolean dimmable;

        public String domain() { return id.substring(0, Math.max(0, id.indexOf('.'))); }

        /** Nur auslösen, kein Ein/Aus. */
        public boolean trigger() { return Arrays.asList("scene", "script", "button", "input_button").contains(domain()); }

        public boolean available() { return !state.equals("unavailable"); }

        public boolean on() {
            switch (domain()) {
                case "cover": return state.equals("open") || state.equals("opening");
                case "vacuum": return state.equals("cleaning") || state.equals("returning");
                case "climate": case "media_player": return available() && !state.equals("off") && !state.equals("standby") && !state.equals("unknown");
                default: return state.equals("on");
            }
        }

        public String stateText() {
            if (!available()) return "nicht erreichbar";
            switch (domain()) {
                case "scene": case "button": case "input_button": return "OK: auslösen";
                case "script": return state.equals("on") ? "läuft" : "OK: starten";
                case "cover": return state.equals("open") ? "offen" : state.equals("closed") ? "zu" : state.equals("opening") ? "öffnet …" : state.equals("closing") ? "schließt …" : "?";
                case "vacuum": return state.equals("cleaning") ? "saugt" : state.equals("docked") ? "in der Station" : state.equals("returning") ? "fährt zurück" : state;
                default:
                    if (state.equals("unknown")) return "unbekannt";
                    return on() ? "EIN" + (brightness >= 0 ? " · " + brightness + " %" : "") : "AUS";
            }
        }
    }

    private final String base, token;

    public Haos(String address, String token) {
        base = normalize(address);
        this.token = token.trim();
    }

    /** „http://homeassistant.local:8123/home/overview“ → „http://homeassistant.local:8123“; „…/pfad/api“ → „…/pfad“ (Proxy). "" = ungültig. */
    public static String normalize(String s) {
        String u = s.trim();
        if (u.isEmpty()) return "";
        if (!u.matches("(?i)https?://.*")) u = "http://" + u;
        Matcher m = Pattern.compile("(?i)(https?://(?:[\\w.-]+|\\[[0-9a-f:]+\\])(?::\\d{1,5})?)(/[^?#\\s]*)?(?:[?#]\\S*)?").matcher(u);
        if (!m.matches()) return "";
        String path = m.group(2) == null ? "" : m.group(2);
        Matcher api = Pattern.compile("^(.*?)/api(/.*)?$").matcher(path);
        return m.group(1) + (api.matches() ? api.group(1) : "");
    }

    /** Adresse und Token aus HAOS.txt: „Adresse=…“ und „Token=…“, oder der Token allein in einer Zeile. {Adresse, Token}, fehlend = "". */
    public static String[] parseFile(String text) {
        String url = "", tok = "";
        for (String line : text.replace("\uFEFF", "").split("\\R")) {
            String l = line.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            Matcher m = Pattern.compile("(?i)(adresse|url|server|token|schlüssel)\\s*[=:]\\s*(.+)").matcher(l);
            if (m.matches()) {
                String k = m.group(1).toLowerCase(java.util.Locale.ROOT), v = m.group(2).trim().replaceAll("^[\"']|[\"']$", "");
                if (k.equals("token") || k.equals("schlüssel")) tok = v; else url = v;
            } else if (l.matches("(?i)https?://\\S+")) url = l;
            else if (l.matches("[\\w-]+\\.[\\w-]+\\.[\\w-]+") && l.length() > 60) tok = l;
        }
        return new String[]{url, tok};
    }

    /** Zugang prüfen; Rückgabe: Name und Version. */
    public String test() throws IOException {
        JSONObject o = object(request("GET", "/api/config", null));
        if (!o.has("version")) throw new IOException("Unter dieser Adresse antwortet kein Home Assistant");
        return o.optString("location_name", "Home Assistant") + " (Version " + o.optString("version") + ")";
    }

    /** Alle schaltbaren Geräte, dazu Raum und „ausgeblendet“ (nur mit dem Token eines Administrators abrufbar). */
    public List<Entity> load() throws IOException {
        List<Entity> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(request("GET", "/api/states", null));
            for (int i = 0; i < a.length(); i++) {
                Entity e = entity(a.getJSONObject(i));
                if (DOMAINS.contains(e.domain())) r.add(e);
            }
        } catch (JSONException e) {
            throw new IOException("Unerwartete Antwort von Home Assistant");
        }
        return r;
    }

    static Entity entity(JSONObject o) {
        Entity e = new Entity();
        JSONObject at = o.optJSONObject("attributes");
        if (at == null) at = new JSONObject();
        e.id = o.optString("entity_id");
        e.state = o.optString("state");
        e.name = at.optString("friendly_name", e.id);
        if (e.domain().equals("light")) {
            JSONArray modes = at.optJSONArray("supported_color_modes");
            for (int i = 0; modes != null && i < modes.length(); i++) if (!modes.optString(i).equals("onoff")) e.dimmable = true;
            int b = at.optInt("brightness", -1);
            if (b >= 0 && e.state.equals("on")) e.brightness = Math.max(1, Math.round(b / 2.55f));
        }
        return e;
    }

    private static final String TEMPLATE = "{% for s in states if s.domain in [%D] %}{{ s.entity_id }}|{{ is_hidden_entity(s.entity_id) }}|{{ area_name(s.entity_id) or '' }}{{ '\\n' }}{% endfor %}";

    /** Zeilen „entity_id|True/False|Raum“. */
    public String areas() throws IOException {
        StringBuilder d = new StringBuilder();
        for (String x : DOMAINS) d.append(d.length() == 0 ? "'" : ",'").append(x).append('\'');
        try {
            return request("POST", "/api/template", new JSONObject().put("template", TEMPLATE.replace("%D", d)).toString());
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    public static void applyAreas(List<Entity> l, String areas) {
        java.util.Map<String, String[]> m = new java.util.HashMap<>();
        for (String line : areas.split("\\R")) {
            String[] p = line.trim().split("\\|", 3);
            if (p.length == 3) m.put(p[0], p);
        }
        for (Entity e : l) {
            String[] p = m.get(e.id);
            if (p == null) continue;
            e.hidden = p[1].equalsIgnoreCase("true");
            e.area = p[2].trim();
        }
    }

    /** Ein- oder ausschalten (ausdrücklich, nicht „umschalten“: doppeltes Drücken schadet nicht) bzw. auslösen. */
    public void set(Entity e, boolean on) throws IOException {
        switch (e.domain()) {
            case "cover": call("cover", on ? "open_cover" : "close_cover", e.id, null, 0); break;
            case "vacuum": call("vacuum", on ? "start" : "return_to_base", e.id, null, 0); break;
            case "button": case "input_button": call(e.domain(), "press", e.id, null, 0); break;
            case "group": call("homeassistant", on ? "turn_on" : "turn_off", e.id, null, 0); break;
            case "scene": call("scene", "turn_on", e.id, null, 0); break;
            default: call(e.domain(), on ? "turn_on" : "turn_off", e.id, null, 0);
        }
    }

    public void stopCover(Entity e) throws IOException { call("cover", "stop_cover", e.id, null, 0); }

    public void brightness(Entity e, int percent) throws IOException { call("light", "turn_on", e.id, "brightness_pct", percent); }

    private void call(String domain, String service, String id, String key, int value) throws IOException {
        try {
            JSONObject o = new JSONObject().put("entity_id", id);
            if (key != null) o.put(key, value);
            request("POST", "/api/services/" + domain + "/" + service, o.toString());
        } catch (JSONException x) {
            throw new IOException(x);
        }
    }

    private static JSONObject object(String s) throws IOException {
        try { return new JSONObject(s); } catch (JSONException e) { throw new IOException("Unter dieser Adresse antwortet kein Home Assistant"); }
    }

    /** Weiterleitungen werden nicht verfolgt, damit der Token nie an einen anderen Server geht. */
    private String request(String method, String path, String body) throws IOException {
        if (base.isEmpty()) throw new IOException("Adresse von Home Assistant fehlt oder ist ungültig");
        if (token.isEmpty() || !token.matches("[\\x21-\\x7E]+")) throw new IOException("Der Token fehlt oder enthält ungültige Zeichen");
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(6000);
            c.setReadTimeout(15000);
            c.setUseCaches(false);
            c.setRequestMethod(method);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Content-Type", "application/json");
            if (body != null) {
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(b.length);
                try (OutputStream o = c.getOutputStream()) { o.write(b); }
            }
            int code = c.getResponseCode();
            if (code == 401) throw new IOException("Home Assistant lehnt den Token ab – bitte einen neuen anlegen und eintragen");
            if (code == 403) throw new IOException("Home Assistant verweigert den Zugriff (HTTP 403)");
            if (code == 404) throw new IOException("Home Assistant kennt diese Adresse nicht (HTTP 404)");
            if (code >= 300 && code < 400) throw new IOException("Der Server leitet weiter nach " + c.getHeaderField("Location") + " – bitte diese Adresse eintragen");
            if (code != 200 && code != 201) throw new IOException("Home Assistant meldet Fehler HTTP " + code + (code == 500 || code == 400 ? " (Gerät reagiert nicht oder kann das nicht)" : ""));
            try (InputStream in = c.getInputStream()) { return new String(Http.readAll(in, 32 * 1024 * 1024), StandardCharsets.UTF_8); }
        } catch (ConnectException e) {
            throw new FatalIo("Home Assistant nicht erreichbar: " + base);
        } finally {
            c.disconnect();
        }
    }

    /** ConnectException würde sonst als SSH-Fehler erklärt. */
    private static final class FatalIo extends IOException { FatalIo(String m) { super(m); } }
}
