package de.mediathek.rekorder.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Kursverläufe (Yahoo-Finance-Chartdaten, öffentlich): Indizes, Rohstoff-Futures, Devisen.
 * Rohstoffe in US-Dollar werden mit dem Euro-Kurs des jeweiligen Zeitpunkts in Euro umgerechnet.
 */
public final class Quotes {
    private static final String URL = "https://query1.finance.yahoo.com/v8/finance/chart/";
    /** Ein vollständiger Browser-Kennung wird ohne Cookies mit HTTP 429 abgewiesen, eine einfache nicht. */
    private static final String UA = "MediathekRekorder/1.0 (Android TV)";

    /** Ein Wert in der Liste links. */
    public static final class Item {
        public final String name, symbol, unit;
        /** USD-Preis × factor / EURUSD (0 = nicht umrechnen). */
        public final double factor;
        public final int decimals;

        public Item(String name, String symbol, String unit, double factor, int decimals) {
            this.name = name; this.symbol = symbol; this.unit = unit; this.factor = factor; this.decimals = decimals;
        }

        /** Vom Nutzer hinzugefügter Wert: Nachkommastellen und Währung ergeben sich aus den Kursen. */
        public Item(String name, String symbol) { this(name, symbol, "", 0, -1); }

        public boolean own() { return decimals < 0; }

        public int decimals(double price) { return decimals >= 0 ? decimals : Math.abs(price) < 2 ? 4 : 2; }
    }

    public static final Item[] ITEMS = {
            new Item("DAX", "^GDAXI", "Punkte", 0, 2),
            new Item("MDAX", "^MDAXI", "Punkte", 0, 2),
            new Item("Euro Stoxx 50", "^STOXX50E", "Punkte", 0, 2),
            new Item("Heizöl", "HO=F", "€ je 100 l (Börse New York, ohne Steuern/Transport)", 100 / 3.785411784, 2),
            new Item("Rohöl Brent", "BZ=F", "€ je Barrel", 1, 2),
            new Item("Rohöl WTI", "CL=F", "€ je Barrel", 1, 2),
            new Item("Erdgas", "NG=F", "€ je MMBtu (Henry Hub)", 1, 3),
            new Item("Gold", "GC=F", "€ je Feinunze", 1, 2),
            new Item("Silber", "SI=F", "€ je Feinunze", 1, 3),
            new Item("Platin", "PL=F", "€ je Feinunze", 1, 2),
            new Item("Kupfer", "HG=F", "€ je kg", 2.20462262, 3),
            new Item("Euro / US-Dollar", "EURUSD=X", "US-Dollar je Euro", 0, 4),
            new Item("Bitcoin", "BTC-EUR", "€ je Bitcoin (rund um die Uhr gehandelt)", 0, 0),
    };

    /** Zeitraum: Beschriftung, Yahoo-Bereich, Intervall. */
    public static final String[][] RANGES = {
            {"1T", "1d", "5m", "1 Tag"}, {"1W", "5d", "30m", "1 Woche"}, {"1M", "1mo", "60m", "1 Monat"}, {"3M", "3mo", "1d", "3 Monate"},
            {"6M", "6mo", "1d", "6 Monate"}, {"1J", "1y", "1d", "1 Jahr"}, {"2J", "2y", "1d", "2 Jahre"}};

    public static final class Series {
        public long[] t;   // Sekunden
        public double[] v;
        /** Letzter Kurs und Veränderung zum Vortag in Prozent (NaN = unbekannt). */
        public double last = Double.NaN, dayPct = Double.NaN;
        /** Vergleichswert für die Veränderung: beim Tagesverlauf der Schlusskurs des Vortags, sonst der erste Kurs. */
        public double base = Double.NaN;

        public double base() { return Double.isNaN(base) ? v[0] : base; }
        public long time;
        /** Währung laut Kursdienst ("" = unbekannt). */
        public String currency = "";
    }

    private Quotes() {}

    /** Werte nach Name, WKN/ISIN oder Kürzel suchen: {Name, Kürzel, Börse und Art}. */
    public static List<String[]> search(String q) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://query2.finance.yahoo.com/v1/finance/search?quotesCount=20&newsCount=0&lang=de-DE&region=DE&q="
                + URLEncoder.encode(q, "UTF-8")).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json");
        List<String[]> r = new ArrayList<>();
        try {
            if (c.getResponseCode() != 200) throw new java.io.IOException("Kursdienst antwortet mit HTTP " + c.getResponseCode());
            JSONArray a;
            try (java.io.InputStream in = c.getInputStream()) { a = new JSONObject(new String(Http.readAll(in, 2 * 1024 * 1024), "UTF-8")).optJSONArray("quotes"); }
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String s = o.optString("symbol");
                if (s.isEmpty() || !o.optBoolean("isYahooFinance", true)) continue;
                r.add(new String[]{o.optString("longname", o.optString("shortname", s)).replaceAll("\\s+", " ").trim(), s,
                        (o.optString("exchDisp") + " " + o.optString("typeDisp")).trim()});
            }
        } finally {
            c.disconnect();
        }
        return r;
    }

    public static Series load(Item it, String range, String interval) throws Exception {
        if (range.equals("1d")) return day(it, interval);
        // Börsen haben 5 Handelstage je Woche, Bitcoin wird an 7 Tagen gehandelt
        return convert(it, range.equals("5d") && interval.equals("30m") && it.symbol.startsWith("BTC") ? "7d" : range, interval);
    }

    /** Tagesverlauf; vor Handelsbeginn (noch keine Kurse) der letzte Handelstag. */
    private static Series day(Item it, String interval) throws Exception {
        Series s = null;
        try { s = convert(it, "1d", interval); } catch (NoData ignored) { }
        if (s != null && s.v.length >= 2) return s;
        Series w = convert(it, "5d", interval);
        int end = w.t.length;
        java.util.function.LongUnaryOperator dayOf = t -> java.time.Instant.ofEpochSecond(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay();
        while (end > 0) {
            int from = end - 1;
            while (from > 0 && dayOf.applyAsLong(w.t[from - 1]) == dayOf.applyAsLong(w.t[end - 1])) from--;
            if (end - from >= 2) {
                Series r = new Series();
                r.t = java.util.Arrays.copyOfRange(w.t, from, end);
                r.v = java.util.Arrays.copyOfRange(w.v, from, end);
                r.last = r.v[r.v.length - 1];
                r.time = r.t[r.t.length - 1];
                if (from > 0) r.base = w.v[from - 1];
                return r;
            }
            end = from;
        }
        throw new NoData();
    }

    private static final class NoData extends java.io.IOException {
        NoData() { super("Keine Kursdaten für diesen Zeitraum"); }
    }

    private static Series convert(Item it, String range, String interval) throws Exception {
        Series s = raw(it.symbol, range, interval);
        if (it.factor > 0) {
            Series fx = raw("EURUSD=X", range, interval);
            if (fx.t.length == 0) throw new java.io.IOException("Kein Euro-Kurs für die Umrechnung");
            int j = 0;
            for (int i = 0; i < s.t.length; i++) {
                while (j + 1 < fx.t.length && fx.t[j + 1] <= s.t[i]) j++;
                s.v[i] = s.v[i] * it.factor / fx.v[j];
            }
            double fxLast = fx.v[fx.v.length - 1];
            if (!Double.isNaN(s.last)) s.last = s.last * it.factor / fxLast;
            if (!Double.isNaN(s.base)) s.base = s.base * it.factor / fx.base();
        }
        return s;
    }

    private static Series raw(String symbol, String range, String interval) throws Exception {
        try {
            return raw(URL, symbol, range, interval);
        } catch (java.io.IOException e) {
            if (!String.valueOf(e.getMessage()).contains("HTTP")) throw e;
            return raw(URL.replace("query1", "query2"), symbol, range, interval); // zweiter Server
        }
    }

    private static Series raw(String url, String symbol, String range, String interval) throws Exception {
        String u = url + URLEncoder.encode(symbol, "UTF-8") + "?range=" + range + "&interval=" + interval + "&includePrePost=false";
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json");
        int code = c.getResponseCode();
        if (code != 200) {
            c.disconnect();
            throw new java.io.IOException("Kursdienst antwortet mit HTTP " + code);
        }
        String body;
        try (java.io.InputStream in = c.getInputStream()) {
            body = new String(Http.readAll(in, 8 * 1024 * 1024), "UTF-8");
        } finally {
            c.disconnect();
        }
        JSONObject chart = new JSONObject(body).getJSONObject("chart");
        JSONArray res = chart.optJSONArray("result");
        if (res == null || res.length() == 0) {
            JSONObject err = chart.optJSONObject("error");
            throw new java.io.IOException("Keine Kursdaten" + (err != null ? ": " + err.optString("description") : ""));
        }
        JSONObject r = res.getJSONObject(0);
        JSONObject meta = r.optJSONObject("meta");
        JSONArray ts = r.optJSONArray("timestamp");
        JSONArray close = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).optJSONArray("close");
        List<long[]> tl = new ArrayList<>();
        List<Double> vl = new ArrayList<>();
        if (ts != null && close != null) {
            for (int i = 0; i < ts.length() && i < close.length(); i++) {
                if (close.isNull(i)) continue;
                double v = close.optDouble(i, Double.NaN);
                if (Double.isNaN(v) || v <= 0) continue;
                tl.add(new long[]{ts.getLong(i)});
                vl.add(v);
            }
        }
        Series s = new Series();
        s.t = new long[tl.size()];
        s.v = new double[vl.size()];
        for (int i = 0; i < s.t.length; i++) { s.t[i] = tl.get(i)[0]; s.v[i] = vl.get(i); }
        if (meta != null) {
            s.currency = meta.optString("currency", "");
            s.last = meta.optDouble("regularMarketPrice", Double.NaN);
            s.time = meta.optLong("regularMarketTime", 0);
            double pct = meta.optDouble("regularMarketChangePercent", Double.NaN);
            if (range.equals("1d")) s.base = meta.optDouble("previousClose", meta.optDouble("chartPreviousClose", Double.NaN));
            double prev = meta.optDouble("previousClose", meta.optDouble("chartPreviousClose", Double.NaN));
            s.dayPct = !Double.isNaN(pct) ? pct : !Double.isNaN(prev) && !Double.isNaN(s.last) && prev > 0 ? (s.last / prev - 1) * 100 : Double.NaN;
        }
        if (Double.isNaN(s.last) && s.v.length > 0) s.last = s.v[s.v.length - 1];
        if (s.v.length == 0) throw new NoData();
        return s;
    }
}
