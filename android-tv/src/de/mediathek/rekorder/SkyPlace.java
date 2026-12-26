package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Sftp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Standort für „SKY“: Ortssuche (open-meteo.com) oder Koordinaten. */
final class SkyPlace {
    private SkyPlace() {}

    static final String NAME = "skyName", LAT = "skyLat", LON = "skyLon";

    static String name(Context c) { return Prefs.sp(c).getString(NAME, "Frankfurt am Main"); }

    static double lat(Context c) { return num(Prefs.sp(c).getString(LAT, ""), 50.11, 90); }

    static double lon(Context c) { return num(Prefs.sp(c).getString(LON, ""), 8.68, 180); }

    private static double num(String s, double def, double max) {
        try {
            double d = Double.parseDouble(s.trim().replace(',', '.'));
            return Math.abs(d) <= max ? d : def;
        } catch (NumberFormatException e) { return def; }
    }

    static void save(Context c, String name, double lat, double lon) {
        Prefs.sp(c).edit().putString(NAME, name).putString(LAT, String.format(Locale.ROOT, "%.4f", lat))
                .putString(LON, String.format(Locale.ROOT, "%.4f", lon)).apply();
    }

    static String coords(Context c) {
        double a = lat(c), o = lon(c);
        return String.format(Locale.GERMAN, "%.2f° %s, %.2f° %s", Math.abs(a), a < 0 ? "S" : "N", Math.abs(o), o < 0 ? "W" : "O");
    }

    static void ask(Activity a, Runnable done) {
        Ui.menu(a, "Standort: " + name(a) + " (" + coords(a) + ")", new String[]{"Ort suchen …", "Koordinaten eingeben …", "Abbrechen"}, i -> {
            if (i == 0) search(a, done); else if (i == 1) coordinates(a, done);
        });
    }

    private static void search(Activity a, Runnable done) {
        TilesPanel.ask(a, "Ort suchen (open-meteo.com)", "Ort, z. B. Kassel", "Suchen", q -> {
            new Thread(() -> {
                JSONArray r = null;
                String err = null;
                try {
                    r = new JSONObject(Http.getText("https://geocoding-api.open-meteo.com/v1/search?count=10&language=de&format=json&name="
                            + java.net.URLEncoder.encode(q, "UTF-8"))[1]).optJSONArray("results");
                } catch (Exception ex) { err = Sftp.explain(ex); }
                final JSONArray res = r;
                final String error = err;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a)) return;
                    if (error != null) { Ui.message(a, "Suche nicht möglich", error); return; }
                    if (res == null || res.length() == 0) { Ui.message(a, "Nichts gefunden", "„" + q + "“ wurde nicht gefunden."); return; }
                    String[] t = new String[res.length()];
                    for (int i = 0; i < t.length; i++) {
                        JSONObject o = res.optJSONObject(i);
                        t[i] = o.optString("name") + "  ·  " + (o.optString("admin1").isEmpty() ? "" : o.optString("admin1") + ", ") + o.optString("country");
                    }
                    Ui.menu(a, "Welcher Ort?", t, i -> {
                        JSONObject o = res.optJSONObject(i);
                        save(a, o.optString("name"), o.optDouble("latitude"), o.optDouble("longitude"));
                        done.run();
                    });
                });
            }, "ort").start();
        });
    }

    private static void coordinates(Activity a, Runnable done) {
        int type = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
        EditText la = Ui.edit(a, "Breite, z. B. 51.32 (Süden mit −)", type), lo = Ui.edit(a, "Länge, z. B. 9.50 (Westen mit −)", type);
        la.setText(String.format(Locale.ROOT, "%.4f", lat(a)));
        lo.setText(String.format(Locale.ROOT, "%.4f", lon(a)));
        LinearLayout box = Ui.col(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        box.addView(Ui.text(a, "Breite in Grad (Norden +, Süden −)", 13, Ui.MUTED, false));
        box.addView(la);
        box.addView(Ui.text(a, "Länge in Grad (Osten +, Westen −)", 13, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        box.addView(lo);
        AlertDialog d = new AlertDialog.Builder(a).setTitle("Koordinaten").setView(box).setPositiveButton("Speichern", null).setNegativeButton("Abbrechen", null).create();
        d.show();
        Button ok = d.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setOnClickListener(v -> {
            double x = num(la.getText().toString(), 999, 90), y = num(lo.getText().toString(), 999, 180);
            if (x == 999 || y == 999) { Ui.message(a, "Ungültig", "Breite −90 bis 90, Länge −180 bis 180 Grad."); return; }
            save(a, "Eigener Standort", x, y);
            d.dismiss();
            done.run();
        });
        la.requestFocus();
    }
}
