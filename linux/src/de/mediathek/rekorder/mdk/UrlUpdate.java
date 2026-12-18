package de.mediathek.rekorder.mdk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vergleicht die Adressen aus mdk-urls.txt mit dem aktuellen Quelltext des Kodi-Addons ARDundZDF (GitHub) und
 * übernimmt geänderte Werte. Jede Regel sucht die Stelle im Addon über den umgebenden Text (Titel, Variablenname),
 * nicht über die Adresse selbst – so wird auch eine geänderte Adresse gefunden.
 */
public final class UrlUpdate {
    private UrlUpdate() {}

    /** Schlüssel, Datei im Addon, Suchmuster (Gruppe 1 = Wert). */
    static final String[][] RULES = {
            {"ARD_API", "resources/lib/ARDnew.py", "\"(https://api\\.ardmediathek\\.de/page-gateway/)pages/ard/home\\?embedded=true\""},
            {"ZDF_HBBTV", "ardundzdf.py", "ZDF_HBBTVBase\\s*=\\s*\"(https://[^\"]+/)curated-collection\\?id=\""},
            {"ZDF_START", "ardundzdf.py", "title = 'Startseite'[\\s\\S]{0,300}?coll_id = \"([0-9a-f-]{36})\""},
            {"ZDF_SPORT", "ardundzdf.py", "title = \"ZDF-Sportstudio\"[\\s\\S]{0,300}?coll_id = \"([0-9a-f-]{36})\""},
            {"ZDF_BARRIEREARM", "ardundzdf.py", "def ZDF_Barrierearm[\\s\\S]{0,300}?coll_id = \"([0-9a-f-]{36})\""},
            {"ZDF_NACHRICHTEN", "ardundzdf.py", "'nachrichten-politik' in canon:\\s*\\n\\s*coll_id = \"([0-9a-f-]{36})\""},
            {"ZDF_TIVI", "resources/lib/childs.py", "title='tivi_Startseite'[\\s\\S]{0,200}?coll_id = \"([0-9a-f-]{36})\""},
            {"SAT3_HBBTV", "resources/lib/my3Sat.py", "DreiSat_HBBTV\\s*=\\s*\"([^\"]+)\""},
            {"SAT3_START", "resources/lib/my3Sat.py", "DreiSat_HBBTV \\+ \"([^\"]+)\""},
            {"SAT3_VERPASST", "resources/lib/my3Sat.py", "DreiSat_Verpasst\\s*=\\s*\"[^\"]*id=([^\"]+)\""},
            {"SAT3_THEMEN", "resources/lib/my3Sat.py", "title = \"Themen\"\\s*\\n\\s*path = '[^']*id=([^']+)'"},
            {"SAT3_RUBRIKEN", "resources/lib/my3Sat.py", "title = \"Rubriken\"\\s*\\n\\s*path = '[^']*id=([^']+)'"},
            {"ARTE_HBBTV", "resources/lib/arte.py", "HBBTV_BASE\\s*=\\s*\"([^\"]+)\""},
            {"EPG_API", "resources/lib/EPG.py", "api_base = \"(https://www\\.tvtoday\\.de/api/)broadcasts\\?"},
    };

    public static final class Result {
        /** Lesbarer Bericht, eine Zeile je Schlüssel. */
        public final List<String> report = new ArrayList<>();
        /** Gefundene neue Werte (noch nicht gespeichert). */
        public final Map<String, String> changes = new LinkedHashMap<>();
        public int same, missing;
    }

    /** Lädt die Addon-Dateien und vergleicht (Hintergrund-Thread). */
    public static Result check() throws Exception {
        Result r = new Result();
        String raw = Urls.get("ADDON_RAW");
        Map<String, String> files = new HashMap<>();
        for (String[] rule : RULES) {
            String key = rule[0], file = rule[1];
            String src = files.get(file);
            if (src == null) {
                src = Net.text(raw + file);
                files.put(file, src);
            }
            Matcher m = Pattern.compile(rule[2]).matcher(src);
            String cur = Urls.get(key);
            if (!m.find()) {
                r.missing++;
                r.report.add("?  " + key + ": im Addon (" + file + ") nicht mehr gefunden – bleibt " + cur);
                continue;
            }
            String found = m.group(1).trim();
            if (found.equals(cur)) {
                r.same++;
                r.report.add("✓  " + key);
            } else {
                r.changes.put(key, found);
                r.report.add("NEU  " + key + ":\n      alt: " + cur + "\n      neu: " + found);
            }
        }
        return r;
    }

    /** Neue Werte dauerhaft übernehmen. */
    public static void apply(Result r) throws Exception { Urls.store(r.changes); }
}
