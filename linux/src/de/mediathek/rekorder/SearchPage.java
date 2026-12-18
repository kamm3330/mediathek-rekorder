package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.MvwApi;
import de.mediathek.rekorder.core.Sftp;

import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Startseite: Suchmaske und Trefferliste. */
final class SearchPage extends App.Page {
    private static final String[] CHANNELS = {"", "ARD", "ZDF", "ARTE.DE", "3Sat", "ZDFneo", "ZDFinfo", "ONE", "BR", "HR",
            "MDR", "NDR", "RBB", "SR", "SWR", "WDR", "KiKA", "PHOENIX", "ARD-alpha", "tagesschau24", "Funk.net", "ORF", "SRF"};
    private static final int MAX_HITS = 150;
    private static final int[] MINUTES = {0, 20, 45, 60, 80, 100};
    static final String[] SORTS = {"Neueste zuerst", "Älteste zuerst", "Längste zuerst"};

    private final Ui.Field query;

    /** Bildschirmtastatur für die Suche öffnen (Such-Taste der Fernbedienung). */
    void openSearch() { Keyboard.edit(query, () -> startSearch(true)); }
    private final Ui.Button bChannel, bMin, bWatch, bJobs;
    private final FilmList fl;
    private final List<Film> films;
    private final Ui.Label status;
    private final Runnable jobListener = this::showJobs;
    private final Runnable watchListener = this::watchChanged;
    private int generation, offset;
    private boolean loading, more, focusList;
    private long total;
    private String channel;
    private int minutes, sort;
    private boolean hideAd;
    private boolean welcomed;

    SearchPage() {
        channel = Prefs.str("channel", "");
        minutes = Prefs.integer("minutes", 60);
        sort = Prefs.integer("sort", 0);
        hideAd = Prefs.hideAd();

        Lin top = Lin.row();
        top.add(new Img("logo.png"), 40, 40, 0, 0, 0, 12, 0);
        query = new Ui.Field("Film, Thema oder Sendung suchen …", false);
        query.title = "Suche";
        query.setValue(Prefs.str("query", ""));
        query.onEnter = () -> startSearch(true);
        top.add(query, 0, -2, 1, 0, 0, 10, 0);
        top.add(new Ui.Button("⌨", 18, () -> Keyboard.edit(query, () -> startSearch(true))), 56, -2, 0, 0, 0, 10, 0);
        bChannel = new Ui.Button("", 15, this::pickChannel);
        top.add(bChannel, 132, -2, 0, 0, 0, 10, 0);
        top.add(new Ui.Button("Suchen", 15, () -> startSearch(true)), -2, -2, 0, 0, 0, 10, 0);
        top.add(new Ui.Button("Verlauf", 15, this::history), -2, -2, 0, 0, 0, 18, 0);
        bJobs = new Ui.Button("Aufnahmen", 15, () -> App.push(new DownloadsPage()));
        top.add(bJobs, -2, -2, 0, 0, 0, 10, 0);
        top.add(new Ui.Button("Einstellungen", 15, () -> App.push(new ConfigPage(false))), -2, -2);
        add(top, -1, -2, 0, 0, 0, 0, 8);

        Lin filter = Lin.row();
        bMin = new Ui.Button("", 14, this::pickMinutes);
        bWatch = new Ui.Button("Merkliste", 14, () -> App.push(new MerklistePage()));
        Ui.Button bHbv = new Ui.Button("HBV", 14, () -> App.push(new MdkPage("hbv", false)));
        Ui.Button bEpg = new Ui.Button("EPG", 14, () -> App.push(new MdkPage("epg", false)));
        Ui.Button bE2 = new Ui.Button("E2", 14, () -> App.push(new MdkPage("e2", false)));
        for (Ui.Button x : new Ui.Button[]{bMin, bWatch, bHbv, bEpg, bE2}) filter.add(x, -2, -2, 0, 0, 0, 10, 0);
        for (int i = 0; i < Live.KEYS.length; i++) {
            final int n = i;
            filter.add(new Ui.LogoButton(Live.LOGOS[i], Live.NAMES[i] + " live", () -> Player.live(Live.NAMES[n], Live.url(n))),
                    42, 42, 0, i == 0 ? 6 : 0, 0, 5, 0);
        }
        status = new Ui.Label("", 14, Ui.MUTED, false);
        status.right = true;
        filter.add(status, 0, -2, 1, 6, 0, 0, 0);
        add(filter, -1, -2, 0, 0, 0, 0, 10);

        fl = new FilmList();
        films = fl.films;
        fl.list.nearEnd = () -> { if (more && !loading) load(); };
        add(fl.body, -1, 0, 1, 0, 0, 0, 0);
        add(new Ui.Label("OK: Speichern      ► dann OK (oder P): Abspielen      OK lang (oder M): ★ Merkliste      Zurück: zur Suchmaske",
                13, Ui.MUTED, false), -1, -2, 0, 0, 6, 0, 0);
        startSearch(false);
    }

    @Override Component firstFocus() { return query; }

    @Override void shown() {
        Jobs.listen(jobListener);
        TxtSync.listen(watchListener);
        showJobs();
        Recorder.kick();
        int newSort = Prefs.integer("sort", 0);
        if (Prefs.hideAd() != hideAd || newSort != sort) {
            hideAd = Prefs.hideAd();
            sort = newSort;
            startSearch(false);
        }
        watchChanged();
        TxtSync.syncIfDue();
        if (!welcomed && !Prefs.targetReady()) {
            welcomed = true;
            Ui.later(() -> Dialogs.ask("Willkommen!", "Bitte zuerst das Netzlaufwerk (SFTP) einrichten, auf dem die Filme gespeichert werden sollen.",
                    new String[]{"Jetzt einrichten", "Später"}, new Runnable[]{() -> App.push(new ConfigPage(false)), null}, 0));
        }
    }

    @Override void hidden() {
        Jobs.unlisten(jobListener);
        TxtSync.unlisten(watchListener);
    }

    private void watchChanged() {
        int n = Merkliste.size();
        bWatch.setText(n > 0 ? "★ Merkliste (" + n + ")" : "Merkliste");
        fl.refresh();
    }

    private void showJobs() {
        int n = Jobs.open();
        bJobs.setText(n > 0 ? "Aufnahmen (" + n + ")" : "Aufnahmen");
    }

    // ------------------------------------------------------------------ Filter

    private void pickChannel() {
        String[] names = CHANNELS.clone();
        names[0] = "Alle Sender";
        Dialogs.choose("Sender", names, Arrays.asList(CHANNELS).indexOf(channel), i -> { channel = CHANNELS[i]; startSearch(false); });
    }

    private void pickMinutes() {
        String[] n = new String[MINUTES.length];
        int cur = 0;
        for (int i = 0; i < n.length; i++) {
            n[i] = MINUTES[i] == 0 ? "Beliebig lang" : "Mindestens " + MINUTES[i] + " Minuten";
            if (MINUTES[i] == minutes) cur = i;
        }
        Dialogs.choose("Länge", n, cur, i -> { minutes = MINUTES[i]; startSearch(false); });
    }

    private void history() {
        List<String> h = Prefs.history();
        boolean own = Prefs.hasHistory();
        if (own) h.add(0, "✕  Verlauf leeren …");
        String[] items = h.toArray(new String[0]);
        Dialogs.menu(own ? "Letzte Suchen und Vorschläge" : "Vorschläge", items, own ? 1 : 0, i -> {
            if (own && i == 0) {
                Dialogs.confirm("Verlauf leeren?", "Alle gespeicherten Suchen werden gelöscht. Die Vorschläge bleiben erhalten.", "Leeren", () -> {
                    Prefs.clearHistory();
                    query.setValue("");
                    Prefs.remove("query");
                    status.setText("Verlauf geleert");
                    query.requestFocusInWindow();
                });
                return;
            }
            query.setValue(items[i]);
            startSearch(true);
        });
    }

    private void showFilters() {
        bChannel.setText("Sender: " + (channel.isEmpty() ? "alle" : channel));
        bMin.setText(minutes == 0 ? "Länge: alle" : "Länge: ab " + minutes + " Min");
    }

    // ------------------------------------------------------------------ Suche

    private void startSearch(boolean toList) {
        showFilters();
        String q = query.value().trim();
        Prefs.set("query", q, "channel", channel, "minutes", minutes, "sort", sort);
        if (toList) Prefs.addHistory(q);
        generation++;
        offset = 0;
        total = 0;
        fl.list.setItems(List.of(), 0);
        fl.refresh();
        loading = false;
        more = true;
        focusList = toList;
        load();
    }

    private void load() {
        loading = true;
        status.setText("Suche läuft …");
        final int gen = generation, off = offset;
        final String q = query.value().trim(), ch = channel;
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
            Ui.later(() -> { if (gen == generation && alive) loaded(res, error); });
        }).start();
    }

    private void loaded(MvwApi.Result r, String error) {
        loading = false;
        if (r == null) {
            more = false;
            status.setText("Fehler: " + error);
            return;
        }
        offset += r.rawCount;
        total = r.total;
        more = r.rawCount > 0 && offset < Math.min(total, 9900);
        boolean wasEmpty = films.isEmpty();
        for (Film f : r.films) {
            if (hideAd && f.isAccessibleVersion()) continue;
            if (films.size() >= MAX_HITS) break;
            films.add(f);
        }
        if (films.size() >= MAX_HITS) more = false;
        if (wasEmpty && !films.isEmpty()) fl.list.select(0);
        fl.refresh();
        status.setText(films.isEmpty() && !more ? "Keine Treffer" : String.format(Locale.GERMAN, "%,d Treffer", total)
                + (films.size() >= MAX_HITS && total > MAX_HITS ? " · " + MAX_HITS + " angezeigt" : "")
                + (sort != 0 ? " · " + SORTS[sort] : ""));
        if (focusList && !films.isEmpty()) {
            focusList = false;
            fl.list.select(0);
            fl.list.requestFocusInWindow();
        }
        if (films.size() < 10 && more) load();
    }

    @Override boolean back() {
        if (fl.list.isFocusOwner()) {
            query.requestFocusInWindow();
            return true;
        }
        return false;
    }

    @Override boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.VK_CONTEXT_MENU || k == KeyEvent.VK_F2) { App.push(new ConfigPage(false)); return true; }
        if (k == KeyEvent.VK_F3 || (k == KeyEvent.VK_F && e.isControlDown())) { query.requestFocusInWindow(); return true; }
        return false;
    }

    /** Bild (Logo). */
    static final class Img extends JComponent {
        private final Image img;

        Img(String name) { img = Ui.image(name); }

        @Override protected void paintComponent(Graphics g) {
            ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            if (img != null) g.drawImage(img, 0, 0, getWidth(), getHeight(), null);
        }
    }
}
