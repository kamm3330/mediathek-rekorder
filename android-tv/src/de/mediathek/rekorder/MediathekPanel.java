package de.mediathek.rekorder;

import android.content.SharedPreferences;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.MvwApi;
import de.mediathek.rekorder.core.Sftp;

import java.util.List;

/** Mediathek-Suche: oben Suchfeld und „Länge: ab“, darunter Treffer (2/3) und Infos (1/3). */
final class MediathekPanel extends Panel {
    static final String[] CHANNELS = {"", "ARD", "ZDF", "ARTE.DE", "3Sat", "ZDFneo", "ZDFinfo", "ONE", "BR", "HR",
            "MDR", "NDR", "RBB", "SR", "SWR", "WDR", "KiKA", "PHOENIX", "ARD-alpha", "tagesschau24", "Funk.net", "ORF", "SRF"};
    static final String[] SORTS = {"Neueste zuerst", "Älteste zuerst", "Längste zuerst"};
    private static final int MAX_HITS = 150;
    private static final int[] MINUTES = {0, 20, 45, 60, 80, 100};

    private EditText query;
    private Button bMin;
    private FilmList fl;
    private List<Film> films;
    private SharedPreferences sp;
    private int generation, offset;
    private boolean loading, more, started, focusList;
    private long total;
    private String channel;
    private int minutes, sort;
    private boolean hideAd;
    private final Runnable watchListener = () -> { if (fl != null) fl.refresh(); };

    MediathekPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Mediathek"; }

    @Override protected View create() {
        sp = Prefs.sp(a);
        channel = Prefs.channel(a);
        minutes = sp.getInt("minutes", 60);
        sort = sp.getInt("sort", 0);
        hideAd = Prefs.hideAd(a);

        LinearLayout p = Ui.col(a);
        LinearLayout top = Ui.row(a);
        query = Ui.edit(a, "Film, Thema oder Sendung suchen …", InputType.TYPE_CLASS_TEXT);
        query.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_SEARCH);
        query.setText(sp.getString("query", ""));
        query.setSelection(query.length());
        query.setOnEditorActionListener((v, act, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            startSearch(true);
            return true;
        });
        top.addView(query, Ui.lp(a, 0, -2, 1, 0, 0, 10, 0));
        bMin = Ui.button(a, "", this::pickMinutes);
        top.addView(bMin, Ui.lp(a, -2, -2, 0, 0, 0, 0, 0));
        bMin.setId(View.generateViewId());
        bMin.setNextFocusRightId(bMin.getId());
        p.addView(top, Ui.lp(a, -1, -2, 0, 0, 0, 0, 8));

        fl = new FilmList(a, 2f);
        films = fl.films;
        fl.nearEnd = () -> { if (more && !loading) load(); };
        p.addView(fl.body, Ui.lp(a, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(a, "OK: Speichern      ► dann OK: Abspielen      ►►: Vollbild-Text      OK lang: ★ Favoriten      Zurück: zum Suchfeld      Sender-Filter: Einstellungen",
                12, Ui.MUTED, false), Ui.lp(a, -1, -2, 0, 0, 5, 0, 0));
        return p;
    }

    @Override void shown() {
        TxtSync.listen(watchListener);
        if (!started) {
            started = true;
            startSearch(false);
        } else {
            resume();
        }
    }

    @Override void hidden() { TxtSync.unlisten(watchListener); }

    @Override void resume() {
        // Sender, Hörfassungen und Sortierung werden in den Einstellungen geändert
        int newSort = sp.getInt("sort", 0);
        if (Prefs.hideAd(a) != hideAd || newSort != sort || !Prefs.channel(a).equals(channel)) {
            hideAd = Prefs.hideAd(a);
            sort = newSort;
            channel = Prefs.channel(a);
            startSearch(false);
        } else {
            fl.refresh();
            status(statusText());
        }
    }

    @Override void focus() {
        if (!films.isEmpty()) fl.list.requestFocus();
        else query.requestFocus();
    }

    void focusQuery() { query.requestFocus(); }

    /** Suche von außen (Verlauf). */
    void search(String q) {
        query.setText(q);
        query.setSelection(query.length());
        started = true;
        startSearch(true);
    }

    private void pickMinutes() {
        String[] n = new String[MINUTES.length];
        int cur = 0;
        for (int i = 0; i < n.length; i++) {
            n[i] = MINUTES[i] == 0 ? "Beliebig lang" : "Mindestens " + MINUTES[i] + " Minuten";
            if (MINUTES[i] == minutes) cur = i;
        }
        Ui.choose(a, "Länge", n, cur, i -> { minutes = MINUTES[i]; startSearch(false); });
    }

    private void startSearch(boolean toList) {
        Ui.hideKeyboard(query);
        bMin.setText(minutes == 0 ? "Länge: alle" : "Länge: ab " + minutes + " Min");
        String q = query.getText().toString().trim();
        sp.edit().putString("query", q).putInt("minutes", minutes).apply();
        if (toList) Prefs.addHistory(a, q);
        generation++;
        offset = 0;
        total = 0;
        films.clear();
        fl.refresh();
        loading = false;
        more = true;
        focusList = toList;
        load();
    }

    private void load() {
        loading = true;
        status("Suche läuft …");
        final int gen = generation, off = offset;
        final String q = query.getText().toString().trim(), ch = channel;
        final int min = minutes, so = sort;
        new Thread(() -> {
            MvwApi.Result r = null;
            String err = null;
            try {
                r = MvwApi.search(q, ch, min, so == 2 ? "duration" : "timestamp", so != 1, off);
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final MvwApi.Result res = r;
            final String error = err;
            a.runOnUiThread(() -> { if (gen == generation && Ui.alive(a)) loaded(res, error); });
        }).start();
    }

    private String statusText() {
        if (loading) return "Suche läuft …";
        return (films.isEmpty() && !more ? "Keine Treffer" : String.format(java.util.Locale.GERMAN, "%,d Treffer", total))
                + (films.size() >= MAX_HITS && total > MAX_HITS ? " · " + MAX_HITS + " angezeigt" : "")
                + " · Sender: " + (channel.isEmpty() ? "alle" : channel)
                + (sort != 0 ? " · " + SORTS[sort] : "");
    }

    private void loaded(MvwApi.Result r, String error) {
        loading = false;
        if (r == null) {
            more = false;
            status("Fehler: " + error);
            return;
        }
        offset += r.rawCount;
        total = r.total;
        more = r.rawCount > 0 && offset < Math.min(total, 9900);
        for (Film f : r.films) {
            if (hideAd && f.isAccessibleVersion()) continue;
            if (films.size() >= MAX_HITS) break;
            films.add(f);
        }
        if (films.size() >= MAX_HITS) more = false;
        fl.refresh();
        status(statusText());
        if (focusList && !films.isEmpty()) {
            focusList = false;
            fl.list.setSelection(0);
            fl.list.requestFocus();
        }
        if (films.size() < 10 && more) load();
    }

    @Override boolean back() {
        if (fl.list.hasFocus()) {
            query.requestFocus();
            return true;
        }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_SEARCH) { query.requestFocus(); return true; }
        return fl.key(k);
    }
}
