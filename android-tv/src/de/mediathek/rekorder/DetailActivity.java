package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Hls;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Job;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Filmdetails und Auswahl der Qualität. */
public class DetailActivity extends BaseActivity {
    private static class Option {
        String label, url, audioUrl = "", info = "", error;
        boolean hls;
    }

    private Film film;
    private LinearLayout options;
    private TextView target;
    private EditText name;
    private Button back, watch;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            film = Film.fromJson(new JSONObject(getIntent().getStringExtra("film")));
        } catch (JSONException e) {
            finish();
            return;
        }
        LinearLayout p = Ui.page(this, null);
        LinearLayout body = Ui.row(this);

        LinearLayout left = Ui.col(this);
        TextView t = Ui.text(this, film.title, 26, Ui.TEXT, true);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        left.addView(t);
        left.addView(Ui.text(this, FilmList.meta(film, " · "), 15, Ui.ACCENT, false), Ui.lp(this, -1, -2, 0, 0, 8, 0, 12));
        TextView d = Ui.text(this, film.description.isEmpty() ? "(keine Beschreibung)" : film.description, 17, Ui.MUTED, false);
        d.setLineSpacing(0, 1.15f);
        ScrollView ds = new ScrollView(this);
        ds.addView(d);
        ds.setFocusable(false);
        left.addView(ds, Ui.lp(this, -1, 0, 1, 0, 0, 0, 10));
        left.addView(Ui.text(this, Prefs.local(this) ? "Dateiname (lokal)" : "Dateiname auf dem Netzlaufwerk", 14, Ui.MUTED, false));
        name = Ui.edit(this, "Dateiname", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        name.setText(Fmt.fileName(film.title));
        name.setTextSize(16);
        left.addView(name, Ui.lp(this, -1, -2, 0, 0, 2, 0, 8));
        target = Ui.text(this, "", 14, Ui.MUTED, false);
        left.addView(target);
        body.addView(left, Ui.lp(this, 0, -1, 1.25f, 0, 0, 28, 0));

        LinearLayout right = Ui.col(this);
        right.addView(Ui.text(this, "Qualität wählen und speichern", 18, Ui.TEXT, true), Ui.lp(this, -1, -2, 0, 4, 0, 0, 10));
        options = Ui.col(this);
        ScrollView os = new ScrollView(this);
        os.setClipChildren(false);
        os.setClipToPadding(false);
        os.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        os.addView(options);
        right.addView(os, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        LinearLayout bottom = Ui.row(this);
        watch = Ui.button(this, "", this::toggleWatch);
        bottom.addView(watch, Ui.lp(this, 0, -2, 1, 0, 0, 10, 0));
        back = Ui.button(this, "Zurück zur Liste", this::finish);
        bottom.addView(back, Ui.lp(this, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(watch, back);
        right.addView(bottom, Ui.lp(this, -1, -2, 0, 6, 10, 6, 0));
        showWatch();
        body.addView(right, Ui.lp(this, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));

        back.post(back::requestFocus); // erst nach dem Einhängen, sonst gilt noch der Touch-Modus
        options.addView(Ui.text(this, "Verfügbare Streams werden geprüft …", 16, Ui.MUTED, false));
        new Thread(() -> {
            List<Option> o = probe();
            runOnUiThread(() -> { if (Ui.alive(this)) show(o); });
        }).start();
    }

    private void showWatch() {
        watch.setText(Merkliste.contains(this, film) ? "★ Gemerkt – entfernen" : "☆ Merken");
    }

    private void toggleWatch() {
        boolean on = Merkliste.toggle(this, film);
        android.widget.Toast.makeText(this, on ? "★ Auf die Merkliste gesetzt" : "Von der Merkliste entfernt",
                android.widget.Toast.LENGTH_SHORT).show();
        showWatch();
    }

    @Override protected void onResume() {
        super.onResume();
        if (Prefs.local(this)) {
            java.io.File dir = Prefs.localDir();
            dir.mkdirs();
            long free = dir.getUsableSpace();
            target.setText("Ziel: Lokal " + dir.getAbsolutePath() + (free > 0 ? "  –  " + Fmt.bytes(free) + " frei" : ""));
            return;
        }
        SftpConfig c = Prefs.config(this);
        target.setText(c.isComplete() ? "Ziel: " + c.display() : "Ziel: noch nicht eingerichtet");
        if (!c.isComplete()) return;
        new Thread(() -> {
            String x;
            try (Sftp s = Sftp.open(c)) {
                long f = s.free(c.cleanDir());
                x = !s.isDir(c.cleanDir()) ? "  –  Ordner nicht vorhanden!" : f < 0 ? "" : "  –  " + Fmt.bytes(f) + " frei";
            } catch (Exception e) {
                x = "  –  " + Sftp.explain(e);
            }
            String y = x;
            runOnUiThread(() -> target.setText("Ziel: " + c.display() + y));
        }).start();
    }

    /** Ermittelt alle wählbaren Streams samt Größe. */
    private List<Option> probe() {
        List<Option> r = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        probe(r, seen, "HD", film.urlHd);
        probe(r, seen, "Standard (vorgegeben)", film.urlStd);
        probe(r, seen, "Niedrig", film.urlLow);
        return r;
    }

    private void probe(List<Option> r, Set<String> seen, String label, String url) {
        if (url.isEmpty() || !seen.add(url)) return;
        Option o = new Option();
        o.label = label;
        o.url = url;
        o.hls = url.split("[?#]")[0].toLowerCase(java.util.Locale.ROOT).endsWith(".m3u8");
        try {
            if (!o.hls) {
                long s = Http.size(url);
                String path = url.split("[?#]")[0].toLowerCase(java.util.Locale.ROOT);
                o.info = (path.endsWith(".mp3") ? "MP3" : path.endsWith(".m4a") || path.endsWith(".aac") ? "Audio" : "MP4")
                        + (s > 0 ? " · " + Fmt.bytes(s) : "");
                r.add(o);
                return;
            }
            Hls.Playlist p = Hls.load(url);
            if (p.media != null) {
                o.info = "HLS-Stream";
                r.add(o);
                return;
            }
            for (Hls.Variant v : p.variants) {
                if (!seen.add(v.url)) continue;
                Option x = new Option();
                x.hls = true;
                x.url = v.url;
                x.audioUrl = v.audioUrl;
                String q = v.height >= 720 ? "HD" : v.height >= 432 ? "Standard" : "Niedrig";
                x.label = v.height > 0 ? q + " " + v.height + "p" + (v.isHevc() ? " (H.265)" : "") : label;
                long est = v.bandwidth * film.duration / 8;
                x.info = "HLS-Stream" + (est > 0 ? " · ca. " + Fmt.bytes(est) : "");
                r.add(x);
            }
        } catch (Exception e) {
            o.error = Sftp.explain(e);
            r.add(o);
        }
    }

    private void show(List<Option> list) {
        options.removeAllViews();
        Button first = null;
        for (Option o : list) {
            Button b = Ui.button(this, o.label + "\n" + (o.error != null ? o.error : o.info), () -> start(o));
            b.setSingleLine(false);
            b.setMaxLines(3);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            b.setEnabled(o.error == null);
            b.setFocusable(o.error == null);
            options.addView(b, Ui.lp(this, -1, -2, 0, 0, 3, 0, 5));
            if (first == null && o.error == null) first = b;
        }
        if (list.isEmpty()) options.addView(Ui.text(this, "Kein Stream verfügbar.", 16, Ui.BAD, false));
        if (first != null && back.isFocused()) first.requestFocus();
    }

    private void start(Option o) {
        if (!Prefs.targetReady(this)) {
            Ui.show(new AlertDialog.Builder(this).setTitle("Netzlaufwerk fehlt")
                    .setMessage("Bitte zuerst das SFTP-Netzlaufwerk einrichten.")
                    .setPositiveButton("Einrichten", (x, w) -> startActivity(new Intent(this, ConfigActivity.class)))
                    .setNegativeButton("Abbrechen", null));
            return;
        }
        for (Job x : Jobs.get(this).all()) {
            if (x.url.equals(o.url) && x.state != Job.DONE) {
                Ui.message(this, "Schon in der Liste", "Dieser Film ist bereits unter „Aufnahmen“ eingetragen.");
                return;
            }
        }
        Job j = new Job();
        j.title = film.title;
        j.channel = film.channel;
        j.quality = o.label;
        j.url = o.url;
        j.audioUrl = o.audioUrl;
        j.hls = o.hls;
        j.local = Prefs.local(this);
        j.baseName = Fmt.fileName(name.getText().toString());
        Jobs.get(this).add(j);
        Jobs.get(this).save();
        RecordService.kick(this);
        Ui.show(new AlertDialog.Builder(this).setTitle("Aufnahme gestartet")
                .setMessage("„" + film.title + "“ wird " + (j.local ? "lokal im Download-Ordner" : "direkt auf dem Netzlaufwerk")
                        + " gespeichert.\n"
                        + "Du kannst weitersuchen oder die App verlassen – die Übertragung läuft weiter.")
                .setPositiveButton("Weitersuchen", (x, w) -> finish())
                .setNegativeButton("Aufnahmen anzeigen", (x, w) -> {
                    startActivity(new Intent(this, HomeActivity.class).putExtra(HomeActivity.SECTION, HomeActivity.VIDEO1));
                    finish();
                })
                .setOnCancelListener(x -> finish()));
    }
}
