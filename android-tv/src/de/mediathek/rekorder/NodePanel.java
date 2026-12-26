package de.mediathek.rekorder;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/**
 * Menü als Liste links, Infos rechts (HBV, EPG, Podcast, RSS, Programm/Timer/Aufnahmen des Receivers).
 * Optional mit Vorschaubildern; im Lesemodus (RSS) ist der Text rechts scrollbar und hat eine eigene Schriftgröße.
 */
class NodePanel extends Panel {
    interface Root { Node get() throws Exception; }

    private final String title, hint;
    private final Root rootSource;
    /** Bilder zeigen (bei HBV abschaltbar in den Einstellungen). */
    boolean images;
    /** HBV: Bilder nur wenn in den Einstellungen eingeschaltet. */
    boolean imagesFromPrefs;
    /** RSS: Text rechts scrollbar, eigene Schriftgröße. */
    boolean reader;
    /** Nach dem Starten eines Livestreams (z. B. für „Zuletzt gesehene Sender“). */
    java.util.function.Consumer<Node> onLive;
    /** Info rechts breiter (Liste 1/3, Info 2/3) – Podcast und RSS. */
    boolean wideInfo;
    /** Lesemodus trotzdem mit Vorschaubildern in der Liste (DLF). */
    boolean listImages;
    /** Radio-Livestreams im Hintergrund statt im Player (DLF). */
    boolean radioInBackground;
    /** Auswahlknopf oben links (RSS: Feed wählen). */
    Runnable picker;
    /** HBV: beim Anwählen eines Videos die ausführlichen Sendungsdaten nachladen. */
    boolean details;
    /** Breite der Liste im Verhältnis zur Info (0 = Vorgabe je nach Art). */
    float listWeight;
    /** Videos im rechten Bereich abspielen (Tagesschau, YouTube): OK startet dort, noch einmal OK = Vollbild. */
    boolean inline;
    /** Vollbild: am Textende mit ▼ zum nächsten Eintrag weiterlesen (BOOK). */
    boolean nextAtEnd;
    /** Eintrag wird angezeigt (auch noch einmal, sobald sein Text geladen ist). */
    java.util.function.Consumer<Node> onShow;
    /** Zusätzlicher Knopf vor A− und Aktion dazu, auch per OK lang (E-Mail: Löschen). */
    String extraLabel;
    java.util.function.Consumer<Node> onExtra;
    /** Knopf „Drucken“: angezeigten Artikel bzw. Eintrag drucken (Wiki, DICT, BOOK, Instapaper). */
    boolean printable;
    /** Logo der Quelle in der Hinweiszeile (KINO: TMDb), 0 = keines. */
    int logo;
    private Node fullWhenLoaded;
    private android.widget.FrameLayout stage;
    /** Eintrag, dessen Video nach dem Laden der Details starten soll. */
    private Node playWhenLoaded;
    private android.app.Dialog fullDialog;
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingMore;
    private Button pickBtn;
    private LinearLayout infoBox;

    private final List<Node> path = new ArrayList<>();
    private final List<Node> items = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private ListView list;
    private TextView crumb, iTitle, iText;
    private ImageView iImage;
    private ScrollView sv;
    private ImageView full;
    private Node infoNode;
    private int generation;
    private boolean busy, started;

    NodePanel(HomeActivity a, String title, String hint, Root root) {
        super(a);
        this.title = title;
        this.hint = hint;
        rootSource = root;
    }

    @Override String title() { return title; }

    private boolean showImages() { return images && (!imagesFromPrefs || Prefs.hbvImages(a)); }

    @Override protected View create() {
        Context c = a;
        LinearLayout p = Ui.col(c);
        LinearLayout top = Ui.row(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        if (picker != null) {
            pickBtn = Ui.button(c, "▾", picker);
            pickBtn.setTextSize(14);
            pickBtn.setMinHeight(Ui.dp(c, 34));
            pickBtn.setMinimumHeight(Ui.dp(c, 34));
            top.addView(pickBtn, Ui.lp(c, -2, -2, 0, 0, 0, 12, 0));
        }
        crumb = Ui.line(c, 15, Ui.MUTED, false);
        crumb.setEllipsize(android.text.TextUtils.TruncateAt.START);
        top.addView(crumb, Ui.lp(c, 0, -2, 1, 0, 0, 8, 0));
        if (extraLabel != null) {
            Button x = Ui.button(c, extraLabel, () -> { if (infoNode != null) onExtra.accept(infoNode); });
            x.setTextSize(13);
            x.setMinHeight(Ui.dp(c, 34));
            x.setMinimumHeight(Ui.dp(c, 34));
            top.addView(x, Ui.lp(c, -2, -2, 0, 6, 0, 6, 0));
        }
        if (printable) {
            Button x = Ui.button(c, "Drucken", this::print);
            x.setTextSize(13);
            x.setMinHeight(Ui.dp(c, 34));
            x.setMinimumHeight(Ui.dp(c, 34));
            top.addView(x, Ui.lp(c, -2, -2, 0, 6, 0, 0, 0));
        }
        if (reader) {
            Button minus = Ui.button(c, "A−", () -> rssFont(-2));
            Button plus = Ui.button(c, "A+", () -> rssFont(2));
            for (Button b : new Button[]{minus, plus}) {
                b.setTextSize(13);
                b.setMinHeight(Ui.dp(c, 34));
                b.setMinimumHeight(Ui.dp(c, 34));
                top.addView(b, Ui.lp(c, 52, -2, 0, 6, 0, 0, 0));
            }
        }
        full = FullText.button(a, this::fullscreen);
        top.addView(full, Ui.lp(c, 52, 34, 0, 6, 0, 0, 0));
        p.addView(top, Ui.lp(c, -1, -2, 0, 0, 0, 0, 6));

        LinearLayout body = Ui.row(c);
        body.setClipChildren(true);
        list = new ListView(c);
        list.setId(View.generateViewId());
        list.setAdapter(adapter);
        list.setSelector(Ui.sel(c));
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(c, 2));
        list.setVerticalFadingEdgeEnabled(true);
        list.setOnItemClickListener((l, v, i, id) -> open(i));
        list.setOnItemLongClickListener((l, v, i, id) -> i >= 0 && i < items.size()
                && (onExtra != null ? extra(items.get(i)) : inline ? mediaMenu(items.get(i)) : favorite(items.get(i))));
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) { info(i); }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
        body.addView(list, Ui.lp(c, 0, -1, listWeight > 0 ? listWeight : wideInfo ? 1f : reader ? 1.1f : 1.6f, 0, 0, 14, 0));

        LinearLayout d = Ui.col(c);
        infoBox = d;
        d.setBackground(Ui.shape(c, Ui.PANEL, 0));
        d.setClipChildren(true); // gescrollten Text nicht über Bild und Titel zeichnen
        d.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
        stage = new android.widget.FrameLayout(c);
        stage.setBackgroundColor(0xFF000000);
        stage.setVisibility(View.GONE);
        d.addView(stage, Ui.lp(c, -1, 100, 0, 0, 0, 0, 8));
        iImage = new ImageView(c);
        iImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iImage.setAdjustViewBounds(true);
        iImage.setMaxHeight(Ui.dp(c, reader ? 150 : 170));
        d.addView(iImage, Ui.lp(c, -1, -2, 0, 0, 0, 0, 8));
        iTitle = Ui.text(c, "", 17, Ui.TEXT, true);
        iTitle.setMaxLines(3);
        d.addView(iTitle, Ui.lp(c, -1, -2, 0, 0, 0, 0, 8));
        iText = Ui.text(c, "", 14, Ui.MUTED, false);
        iText.setLineSpacing(0, 1.15f);
        if (reader) {
            iText.setTextColor(Ui.TEXT);
            iText.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.rssFont(c));
            iText.setTextIsSelectable(false);
        }
        sv = new ScrollView(c);
        sv.setId(View.generateViewId());
        sv.addView(iText);
        { // ► aus der Liste: Text scrollen mit ▲▼, ◄ zurück, OK: Vollbild
            sv.setFocusable(true);
            sv.setOnClickListener(v -> fullscreen());
            full.setNextFocusDownId(sv.getId());
            // Kein Rahmen (der würde beim Scrollen mitwandern); im Text wird nur der Hintergrund etwas heller
            sv.setDefaultFocusHighlightEnabled(false);
            sv.setOnFocusChangeListener((v, f) -> d.setBackground(Ui.shape(c, f ? 0x26FFFFFF : Ui.PANEL, 0)));
            list.setNextFocusRightId(sv.getId());
            sv.setNextFocusLeftId(list.getId());
            sv.setNextFocusRightId(sv.getId());
            sv.setOnKeyListener((v, k, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int h = sv.getHeight() * 4 / 5;
                if (k == KeyEvent.KEYCODE_DPAD_UP && sv.getScrollY() == 0 && e.getRepeatCount() == 0) { full.requestFocus(); return true; }
                if (k == KeyEvent.KEYCODE_DPAD_DOWN) { sv.smoothScrollBy(0, Ui.dp(c, 60)); return true; }
                if (k == KeyEvent.KEYCODE_DPAD_UP) { sv.smoothScrollBy(0, -Ui.dp(c, 60)); return true; }
                if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) { sv.smoothScrollBy(0, h); return true; }
                if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) { sv.smoothScrollBy(0, -h); return true; }
                return false;
            });
        }
        d.addView(sv, Ui.lp(c, -1, 0, 1, 0, 0, 0, 0));
        body.addView(d, Ui.lp(c, 0, -1, wideInfo ? 2f : 1f, 0, 0, 0, 0));
        p.addView(body, Ui.lp(c, -1, 0, 1, 0, 0, 0, 0));
        TextView foot = Ui.text(c, hint + "      ► dann OK: Vollbild", 12, Ui.MUTED, false);
        if (logo == 0) {
            p.addView(foot, Ui.lp(c, -1, -2, 0, 0, 5, 0, 0));
        } else {
            LinearLayout f = Ui.row(c);
            f.addView(foot, Ui.lp(c, 0, -2, 1, 0, 0, 12, 0));
            ImageView v = new ImageView(c);
            v.setImageResource(logo);
            v.setScaleType(ImageView.ScaleType.FIT_END);
            f.addView(v, Ui.lp(c, 110, 14, 0, 0, 0, 0, 0));
            p.addView(f, Ui.lp(c, -1, -2, 0, 0, 5, 0, 0));
        }
        return p;
    }

    /** Gewählten Text drucken; steht die Auswahl auf einer Aktion (Instapaper), den Artikel derselben Liste. */
    private void print() {
        Node n = infoNode;
        if (n != null && n.kind != Node.Kind.NOTE && n.kind != Node.Kind.FOLDER)
            for (Node x : items) if (x.kind == Node.Kind.NOTE) { n = x; break; }
        String t = n == null || n.kind != Node.Kind.NOTE ? "" : n.moreText != null ? n.moreText : n.more != null ? null : n.info;
        if (t == null) { Ui.message(a, "Drucken", "Der Text wird noch geladen. Bitte gleich noch einmal versuchen."); return; }
        if (t.isEmpty()) { Ui.message(a, "Drucken", "Bitte zuerst links einen Text öffnen bzw. anwählen."); return; }
        Printing.document(a, n.title, t, null, null, n.moreImage != null ? n.moreImage : showImages() ? n.image : null);
    }

    private boolean extra(Node n) { onExtra.accept(n); return true; }

    /** Eintrag aus der angezeigten Liste nehmen; der nächste wird gewählt. */
    void remove(Node n) {
        int i = items.indexOf(n);
        if (i < 0) return;
        items.remove(i);
        if (!path.isEmpty() && path.get(path.size() - 1).children != null) path.get(path.size() - 1).children.remove(n);
        if (items.isEmpty()) items.add(Node.note("(leer)", ""));
        adapter.notifyDataSetChanged();
        int s = Math.min(i, items.size() - 1);
        list.setSelection(s);
        list.requestFocus();
        info(s);
        status(items.size() + (items.size() == 1 ? " Eintrag" : " Einträge"));
    }

    /** Vollbild: nächsten Eintrag laden und wieder im Vollbild zeigen. */
    private void nextFull(Node n) {
        int i = items.indexOf(n) + 1;
        if (i <= 0 || i >= items.size() || items.get(i).more == null) {
            Toast.makeText(a, "Ende", Toast.LENGTH_SHORT).show();
            return;
        }
        if (fullWhenLoaded != null) return; // lädt schon
        Node x = items.get(i);
        if (x.moreText == null) {
            fullWhenLoaded = x;
            Toast.makeText(a, "Lädt …", Toast.LENGTH_SHORT).show();
        }
        list.setSelection(i);
        info(i);
        if (x.moreText != null) {
            android.app.Dialog old = fullDialog;
            fullscreen();
            if (old != null) old.dismiss();
        }
    }

    /** Text (und Bild) des gewählten Eintrags im Vollbild. */
    private void fullscreen() {
        Node n = infoNode;
        if (n == null) return;
        String img = n.moreImage != null ? n.moreImage : showImages() ? n.image : null;
        stopInline();
        android.app.Dialog dlg = fullDialog = FullText.show(a, n.title, iText.getText().toString(), img, nextAtEnd && n.more != null ? () -> nextFull(n) : null);
        dlg.setOnDismissListener(d -> {
            if (fullDialog == dlg) fullDialog = null;
            if (fullDialog == null) fullWhenLoaded = null; // beim Laden geschlossen: nicht wieder öffnen
            if (reader) iText.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.rssFont(a)); // dort evtl. geändert
        });
    }

    private void rssFont(int delta) {
        Prefs.setRssFont(a, Prefs.rssFont(a) + delta);
        iText.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.rssFont(a));
        Toast.makeText(a, "RSS-Schrift: " + Prefs.rssFont(a), Toast.LENGTH_SHORT).show();
    }

    @Override void shown() {
        if (!started) {
            started = true;
            start();
        } else {
            adapter.notifyDataSetChanged(); // Bilder ggf. ein-/ausgeschaltet
            info(list.getSelectedItemPosition());
            status(items.size() + (items.size() == 1 ? " Eintrag" : " Einträge"));
        }
    }

    /** Unterordner öffnen, der nicht in der Liste steht (z. B. neue Suche); die Liste darunter wird danach neu aufgebaut. */
    void go(Node n) {
        if (!path.isEmpty()) path.get(path.size() - 1).children = null;
        enter(n);
    }

    /** Wird nicht mehr gezeigt: laufendes Laden verwerfen. */
    void close() {
        generation++;
        hidden();
        if (fullDialog != null) fullDialog.dismiss();
    }

    @Override void hidden() {
        playWhenLoaded = null;
        stopInline();
    }

    @Override void pause() { hidden(); }

    // ------------------------------------------------------------------ Wiedergabe im rechten Bereich

    private void stopInline() { if (inline) a.inline().stop(); }

    /** Erstes Video des Eintrags rechts abspielen; läuft es schon: Vollbild. */
    private void playInline(Node n, Node.Media m) {
        InlinePlayer p = a.inline();
        if (p.active() && p.media() == m) { p.setFull(true); return; }
        p.stop();
        // Größe wie 16:9, aber höchstens 60 % der Höhe, damit der Text darunter lesbar bleibt
        int w = infoBox.getWidth() - infoBox.getPaddingLeft() - infoBox.getPaddingRight();
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) stage.getLayoutParams();
        lp.height = Math.min(w * 9 / 16, infoBox.getHeight() * 6 / 10);
        stage.setLayoutParams(lp);
        stage.setVisibility(View.VISIBLE);
        iImage.setVisibility(View.GONE);
        status("▶ " + m.title + "   ·   OK: Vollbild   Zurück: Ende");
        p.start(stage, m, () -> {
            stage.setVisibility(View.GONE);
            if (infoNode != null && visible()) {
                iImage.setVisibility(infoNode.image != null || infoNode.moreImage != null ? View.VISIBLE : View.GONE);
                status(items.size() + (items.size() == 1 ? " Eintrag" : " Einträge"));
            }
        });
    }

    private static Node.Media firstVideo(Node n) {
        for (Node.Media m : n.media) if (!m.audio) return m;
        return null;
    }

    /** OK auf einen Eintrag mit eingebetteter Wiedergabe; false = nichts abzuspielen. */
    private boolean openInline(Node n) {
        if (n.more != null && n.moreText == null) { // Videos stehen erst in den Details
            playWhenLoaded = n;
            status("Lädt …");
            return true;
        }
        Node.Media v = firstVideo(n);
        if (v != null) { playInline(n, v); return true; }
        if (!n.media.isEmpty()) return mediaMenu(n);
        return false;
    }

    /** OK lang: alle Videos/Audios des Eintrags, Speichern, Merken, Text im Vollbild. */
    private boolean mediaMenu(Node n) {
        if (n.media.isEmpty() && (n.options == null || n.kind == Node.Kind.CHOICE)) return favorite(n);
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        for (Node.Media m : n.media) {
            if (m.audio) {
                names.add("♪ Anhören: " + m.title);
                acts.add(() -> { stopInline(); Player.listen(a, m.film); });
            } else {
                names.add("▶ " + (n.media.size() > 1 ? m.title : "Abspielen"));
                acts.add(() -> playInline(n, m));
            }
        }
        for (Node.Media m : n.media) {
            if (m.film == null) continue;
            String which = n.media.size() > 1 ? (m.audio ? " (Audio): " : ": ") + m.title : "";
            names.add("Speichern …" + which);
            acts.add(() -> a.startActivity(new Intent(a, DetailActivity.class).putExtra("film", m.film.toJson())));
            names.add((Merkliste.contains(a, m.film) ? "★ Aus Favoriten entfernen" : "☆ In Favoriten speichern") + which);
            acts.add(() -> Toast.makeText(a, Merkliste.toggle(a, m.film) ? "In Favoriten gespeichert" : "Aus Favoriten entfernt", Toast.LENGTH_SHORT).show());
        }
        if (n.options != null) for (Node o : n.options) {
            names.add(o.title);
            acts.add(() -> run(o));
        }
        for (Node.Media m : n.media) if (m.youtube != null) {
            boolean on = Prefs.captions(a);
            names.add("Untertitel: " + (on ? "an (OK: ausschalten)" : "aus (OK: einschalten)"));
            acts.add(() -> { a.inline().captions(!on); Toast.makeText(a, on ? "Untertitel aus" : "Untertitel an (falls vorhanden)", Toast.LENGTH_SHORT).show(); });
            break;
        }
        names.add("Text im Vollbild");
        acts.add(this::fullscreen);
        names.add("Abbrechen");
        acts.add(() -> { });
        Ui.menu(a, n.title, names.toArray(new String[0]), i -> acts.get(i).run());
        return true;
    }

    /** Audio (OK lang): in die Favoriten bzw. heraus. */
    private boolean favorite(Node n) {
        if (n.kind != Node.Kind.AUDIO) return false;
        try {
            boolean on = Merkliste.toggle(a, n.resolver.resolve()); // Audio: Adresse ist schon bekannt, kein Netzzugriff
            Toast.makeText(a, on ? "★ In Favoriten gespeichert" : "Aus Favoriten entfernt", Toast.LENGTH_SHORT).show();
            adapter.notifyDataSetChanged();
        } catch (Exception e) {
            Ui.message(a, "Nicht möglich", Sftp.explain(e));
        }
        return true;
    }

    private boolean isFavorite(Node n) {
        try { return Merkliste.contains(a, n.resolver.resolve()); } catch (Exception e) { return false; }
    }

    /** Von vorn beginnen (z. B. nach geänderter Datei oder Einstellung). */
    void restart() {
        generation++;
        path.clear();
        items.clear();
        if (created()) adapter.notifyDataSetChanged();
        started = true;
        start();
    }

    private void start() {
        Node root;
        try {
            root = rootSource.get();
        } catch (Exception e) {
            List<Node> l = new ArrayList<>();
            l.add(Node.action("↻ Erneut versuchen", "Fehler: " + Sftp.explain(e), () -> { restart(); return false; }));
            show(l, 0, false);
            return;
        }
        enter(root);
    }

    @Override void focus() {
        if (items.isEmpty()) list.requestFocus();
        else list.requestFocus();
    }

    // ------------------------------------------------------------------ Navigation

    private void enter(Node n) {
        if (!path.isEmpty()) path.get(path.size() - 1).selected = Math.max(0, list.getSelectedItemPosition());
        if (n.kind != Node.Kind.FOLDER) n.selected = -1;
        boolean deeper = !path.isEmpty();
        path.add(n);
        load(n, false, deeper);
    }

    private void load(Node n, boolean force, boolean grabFocus) {
        showCrumb();
        if (n.children != null && !force) {
            show(n.children, n.selected, grabFocus);
            return;
        }
        final int gen = ++generation;
        boolean had = list.hasFocus();
        items.clear();
        items.add(Node.note("Lädt …", "")); // Liste bleibt fokussierbar (sonst springt der Fokus in die Leiste)
        adapter.notifyDataSetChanged();
        list.setSelection(0);
        if (had) list.requestFocus();
        info(-1);
        iTitle.setText(n.title);
        iText.setText("Lädt …");
        status("Lädt …");
        new Thread(() -> {
            List<Node> r;
            String err = null;
            try {
                r = n.loader.load();
            } catch (Exception e) {
                r = null;
                err = e instanceof de.mediathek.rekorder.core.FatalException
                        ? "Seite nicht (mehr) abrufbar: " + e.getMessage().replaceFirst("^Stream ist nicht \\(mehr\\) abrufbar ", "")
                        : Sftp.explain(e);
            }
            final List<Node> res = r;
            final String error = err;
            a.runOnUiThread(() -> {
                if (gen != generation || !Ui.alive(a)) return;
                if (res == null) {
                    List<Node> e = new ArrayList<>();
                    e.add(Node.action("↻ Erneut versuchen", "Fehler: " + error, () -> { load(n, true, true); return false; }));
                    show(e, 0, grabFocus);
                    status("Fehler");
                    return;
                }
                n.children = res;
                showCrumb();
                show(res, n.selected, grabFocus);
            });
        }).start();
    }

    private void show(List<Node> nodes, int sel, boolean grabFocus) {
        items.clear();
        items.addAll(nodes);
        adapter.notifyDataSetChanged();
        if (sel < 0) {
            sel = 0;
            for (int i = 0; i < items.size(); i++) if (items.get(i).current) { sel = i; break; }
        }
        int s = Math.max(0, Math.min(sel, items.size() - 1));
        if (listImages && s > 0) list.setSelectionFromTop(s, Ui.dp(a, 56)); // Zeile darüber bleibt sichtbar
        else list.setSelection(s);
        if (grabFocus || a.inContent()) list.requestFocus();
        info(items.isEmpty() ? -1 : s);
        status(items.size() + (items.size() == 1 ? " Eintrag" : " Einträge"));
    }

    private void showCrumb() {
        StringBuilder b = new StringBuilder();
        for (int i = pickBtn != null ? 1 : 0; i < path.size(); i++) b.append(b.length() > 0 ? "  ›  " : "").append(path.get(i).title);
        crumb.setText(b);
        if (pickBtn != null && !path.isEmpty()) {
            Node r = path.get(0);
            pickBtn.setText((r.label != null ? r.label : r.title) + "  ▾");
        }
    }

    private void info(int i) {
        Node was = infoNode;
        if (inline && was != (i < 0 || i >= items.size() ? null : items.get(i))) {
            playWhenLoaded = null;
            stopInline();
        }
        infoNode = i < 0 || i >= items.size() ? null : items.get(i);
        if (i < 0 || i >= items.size()) {
            iTitle.setText("");
            iText.setText("");
            iImage.setVisibility(View.GONE);
            return;
        }
        Node n = items.get(i);
        iTitle.setText(n.title);
        String kind;
        switch (n.kind) {
            case VIDEO: kind = "Video · OK: Abspielen / Speichern"; break;
            case AUDIO: kind = "Audio · OK: Anhören / Speichern / Favoriten"; break;
            case RADIO: kind = "Radio live · OK: Anhören"; break;
            case LIVE: kind = "Live · OK: ansehen"; break;
            case FILE: kind = ""; break;
            case FOLDER: kind = reader && !listImages ? "" : "Ordner · OK: öffnen"; break;
            default: kind = !inline || n.media.isEmpty() ? "" : firstVideo(n) != null ? "▶ OK: Video abspielen · OK lang: mehr"
                    : "♪ OK: Audio anhören · OK lang: mehr";
        }
        if (pendingMore != null) h.removeCallbacks(pendingMore);
        if (details && n.kind == Node.Kind.VIDEO && n.more == null && n.resolver != null) n.more = () -> hbvDetails(n);
        if (n.moreText != null) {
            iText.setText(n.moreText + (kind.isEmpty() ? "" : "\n\n" + kind));
        } else {
            String base = n.info.isEmpty() ? kind : n.info + (kind.isEmpty() ? "" : "\n\n" + kind);
            iText.setText(n.more == null ? base : inline && !base.isEmpty() ? base : base + (base.isEmpty() ? "" : "\n\n") + "Weitere Infos werden geladen …");
            if (n.more != null) loadMore(n);
        }
        sv.scrollTo(0, 0);
        if (onShow != null) onShow.accept(n);
        String image = bigImage(n);
        if (stage.getVisibility() == View.VISIBLE) {
            iImage.setVisibility(View.GONE); // hier läuft gerade ein Video
        } else if (image != null) {
            iImage.setVisibility(View.VISIBLE);
            if (inline) { // Platz schon freihalten, sonst springt der Text, sobald das Bild da ist
                iImage.setMinimumHeight(iImage.getMaxHeight());
                for (int k = i - 1; k <= i + 2; k++) if (k >= 0 && k != i && k < items.size()) Img.preload(bigImage(items.get(k)), 640);
            }
            Img.load(iImage, image, 0, 640, ok -> { if (!ok) iImage.setVisibility(View.GONE); });
        } else {
            iImage.setVisibility(View.GONE);
        }
    }

    private String bigImage(Node n) { return n.moreImage != null ? n.moreImage : showImages() ? n.image : null; }

    /** Details des angewählten Eintrags kurz verzögert laden (beim schnellen Blättern nicht jeden). */
    private void loadMore(Node n) {
        final int gen = generation;
        pendingMore = () -> new Thread(() -> {
            String[] r;
            try {
                r = n.more.load();
            } catch (Exception e) {
                r = new String[]{(n.info.isEmpty() ? "" : n.info + "\n\n") + "(Weitere Infos nicht abrufbar: " + Sftp.explain(e) + ")", null};
            }
            final String[] res = r;
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                n.moreText = res[0] == null ? "" : res[0];
                if (res.length > 1 && res[1] != null && !res[1].isEmpty()) n.moreImage = res[1];
                if (gen == generation && infoNode == n) {
                    info(items.indexOf(n));
                    showIcon(n); // ▶ in der Liste, ohne sie neu aufzubauen (sonst flackert die Anzeige)
                    if (fullWhenLoaded == n) {
                        fullWhenLoaded = null;
                        android.app.Dialog old = fullDialog;
                        fullscreen();
                        if (old != null) old.dismiss();
                    }
                    if (playWhenLoaded == n) {
                        playWhenLoaded = null;
                        if (visible() && a.inContent()) run(n);
                    }
                }
            });
        }, "details").start();
        h.postDelayed(pendingMore, inline ? 250 : 450);
    }

    private void showIcon(Node n) {
        int i = items.indexOf(n) - list.getFirstVisiblePosition();
        View row = !inline || i < 0 ? null : list.getChildAt(i);
        if (row instanceof LinearLayout) ((TextView) ((LinearLayout) row).getChildAt(1)).setText(icon(n));
    }

    private String icon(Node n) {
        switch (n.kind) {
            case FOLDER: return "▸";
            case VIDEO: case LIVE: case FILE: return "▶";
            case AUDIO: return isFavorite(n) ? "★" : "♪";
            case RADIO: return "◉";
            case ACTION: case TASK: return "•";
            case CHOICE: return "…";
            default: return !inline || n.media.isEmpty() ? "" : firstVideo(n) != null ? "▶" : "♪";
        }
    }

    /** HBV: ausführliche Angaben aus den Stream-Daten der Sendung (dieselbe Abfrage wie beim Abspielen). */
    private static String[] hbvDetails(Node n) throws Exception {
        Film f = n.resolver.resolve();
        n.film = f;
        StringBuilder b = new StringBuilder();
        if (!n.info.isEmpty()) b.append(n.info).append("\n");
        b.append("\n──────────────\n");
        if (f.topic != null && !f.topic.isEmpty() && !f.topic.equals(n.title)) b.append("Sendung:  ").append(f.topic).append('\n');
        if (f.title != null && !f.title.isEmpty() && !f.title.equals(n.title)) b.append("Titel:  ").append(f.title).append('\n');
        if (f.channel != null && !f.channel.isEmpty()) b.append("Sender:  ").append(f.channel).append('\n');
        if (f.timestamp > 0) b.append("Sendezeit:  ").append(weekday(f.timestamp)).append(Fmt.date(f.timestamp)).append(" Uhr\n");
        if (f.duration > 0) b.append("Dauer:  ").append(Fmt.duration(f.duration)).append('\n');
        b.append("Qualität:  ").append(!f.urlHd.isEmpty() ? "HD" : "SD").append(f.urlStd.contains(".m3u8") ? " (HLS)" : "").append('\n');
        String d = f.description == null ? "" : f.description.trim();
        if (!d.isEmpty() && !n.info.contains(d)) b.append("\n").append(d);
        return new String[]{b.toString().trim(), null};
    }

    private static String weekday(long sec) {
        return new java.text.SimpleDateFormat("EEEE, ", java.util.Locale.GERMAN).format(new java.util.Date(sec * 1000));
    }

    private void open(int i) {
        if (i < 0 || i >= items.size() || busy) return;
        run(items.get(i));
    }

    private void run(Node n) {
        switch (n.kind) {
            case FOLDER:
                enter(n);
                break;
            case VIDEO:
            case AUDIO:
                resolve(n);
                break;
            case RADIO:
                if (radioInBackground) Player.listenLive(a, n.label != null ? n.label : n.title, n.url);
                else Player.radio(a, n.label != null ? n.label : n.title, n.url, "");
                break;
            case LIVE:
                Player.live(a, n.label != null ? n.label : n.title, n.url);
                if (onLive != null) onLive.accept(n);
                break;
            case FILE:
                Player.stream(a, n.label != null ? n.label : n.title, n.url);
                break;
            case CHOICE: {
                String[] t = new String[n.options.size() + 1];
                for (int k = 0; k < n.options.size(); k++) t[k] = n.options.get(k).title;
                t[t.length - 1] = "Schließen";
                Ui.menu(a, n.title, t, k -> { if (k < n.options.size()) run(n.options.get(k)); });
                break;
            }
            case TASK:
                if (n.confirm != null) {
                    Ui.confirm(a, n.title, n.confirm, "Ja", () -> task(n));
                } else {
                    task(n);
                }
                break;
            case ACTION:
                if (n.action.run() && path.size() > 1) {
                    path.remove(path.size() - 1);
                    Node parent = path.get(path.size() - 1);
                    parent.children = null;
                    load(parent, true, true);
                }
                break;
            default:
                if (inline && openInline(n)) break;
                if (n.more != null || inline && !n.info.isEmpty()) fullscreen(); // z. B. Wiki-Artikel
                break;
        }
    }

    /** Hintergrund-Aufgabe (z. B. Timer setzen), Meldung anzeigen, ggf. Liste neu laden. */
    private void task(Node n) {
        busy = true;
        status("Bitte warten …");
        new Thread(() -> {
            String msg = null, err = null;
            try {
                msg = n.task.run();
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final String m = msg, error = err;
            a.runOnUiThread(() -> {
                busy = false;
                if (!Ui.alive(a)) return;
                status(items.size() + " Einträge");
                if (error != null) {
                    Ui.message(a, "Nicht möglich", error);
                    return;
                }
                if (m != null && !m.isEmpty()) Toast.makeText(a, m, Toast.LENGTH_LONG).show();
                if (n.reload && !path.isEmpty()) {
                    Node cur = path.get(path.size() - 1);
                    cur.selected = Math.max(0, list.getSelectedItemPosition());
                    load(cur, true, true);
                }
            });
        }).start();
    }

    private void resolve(Node n) {
        if (n.film != null) { menuFor(n, n.film); return; }
        busy = true;
        status("Streams werden ermittelt …");
        new Thread(() -> {
            Film f = null;
            String err = null;
            try {
                f = n.resolver.resolve();
            } catch (Exception e) {
                err = Sftp.explain(e);
            }
            final Film film = f;
            final String error = err;
            a.runOnUiThread(() -> {
                busy = false;
                if (!Ui.alive(a)) return;
                status(items.size() + " Einträge");
                if (film == null) {
                    Ui.message(a, "Nicht verfügbar", error);
                    return;
                }
                if (details) n.film = film;
                menuFor(n, film);
            });
        }).start();
    }

    private void menuFor(Node n, Film film) {
        {
            {
                boolean audio = n.kind == Node.Kind.AUDIO;
                boolean fav = Merkliste.contains(a, film);
                List<String> names = new ArrayList<>();
                List<Runnable> acts = new ArrayList<>();
                if (audio) {
                    names.add("Anhören (im Hintergrund)");
                    acts.add(() -> Player.listen(a, film));
                    if (Prefs.resume(a, film.title) > 0) {
                        names.add("Von vorn anhören");
                        acts.add(() -> {
                            if (AudioService.active()) AudioService.stop(); // merkt evtl. noch die Stelle dieser Folge
                            Prefs.setResume(a, film.title, 0);
                            Player.listen(a, film);
                        });
                    }
                    names.add("Im Player öffnen (spulen, Diashow)");
                    acts.add(() -> Player.playFull(a, film));
                } else {
                    names.add("Abspielen");
                    acts.add(() -> Player.play(a, film));
                }
                names.add("Speichern … (Qualität wählen)");
                acts.add(() -> a.startActivity(new Intent(a, DetailActivity.class).putExtra("film", film.toJson())));
                names.add(fav ? "★ Aus Favoriten entfernen" : "☆ In Favoriten speichern");
                acts.add(() -> {
                    boolean on = Merkliste.toggle(a, film);
                    Toast.makeText(a, on ? "In Favoriten gespeichert" : "Aus Favoriten entfernt", Toast.LENGTH_SHORT).show();
                    adapter.notifyDataSetChanged();
                });
                names.add("Abbrechen");
                acts.add(() -> { });
                Ui.menu(a, film.title, names.toArray(new String[0]), i -> acts.get(i).run());
            }
        }
    }

    @Override boolean back() {
        if (inline && a.inline().active()) {
            a.inline().stop();
            return true;
        }
        if (sv.hasFocus() || full.hasFocus()) {
            list.requestFocus();
            return true;
        }
        if (path.size() > 1) {
            generation++;
            path.remove(path.size() - 1);
            Node n = path.get(path.size() - 1);
            load(n, n.fresh, true);
            return true;
        }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
        if (inline && a.inline().active() && a.inline().mediaKey(k)) return true;
        if (!items.isEmpty() && list.hasFocus()) {
            int s = list.getSelectedItemPosition();
            if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) {
                list.setSelection(Math.min(items.size() - 1, s + 8));
                return true;
            }
            if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) {
                list.setSelection(Math.max(0, s - 8));
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ Liste

    private boolean anyImage() {
        if (reader && !listImages || !showImages()) return false;
        for (Node n : items) if (n.image != null) return true;
        return false;
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = (LinearLayout) v;
            Context c = a;
            if (r == null) {
                r = Ui.row(c);
                r.setPadding(Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 12), Ui.dp(c, 6));
                ImageView img = new ImageView(c);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                r.addView(img, Ui.lp(c, 72, 40, 0, 0, 0, 8, 0));
                TextView icon = Ui.text(c, "", 15, Ui.ACCENT, true);
                icon.setGravity(Gravity.CENTER);
                r.addView(icon, Ui.lp(c, 24, -2, 0, 0, 0, 6, 0));
                TextView t = Ui.text(c, "", 16, Ui.TEXT, false);
                t.setMaxLines(listImages ? 3 : 2);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                r.addView(t, Ui.lp(c, 0, -2, 1, 0, 0, 0, 0));
            }
            Node n = items.get(i);
            ImageView img = (ImageView) r.getChildAt(0);
            if (anyImage()) {
                img.setVisibility(View.VISIBLE);
                Img.load(img, n.image, 0, 200, null);
            } else {
                img.setVisibility(View.GONE);
            }
            TextView icon = (TextView) r.getChildAt(1);
            icon.setText(icon(n));
            icon.setTextColor(Ui.kodi ? Ui.MUTED : Ui.ACCENT);
            TextView t = (TextView) r.getChildAt(2);
            t.setText(n.title);
            t.setTextColor(n.kind == Node.Kind.NOTE && !reader ? Ui.MUTED : Ui.TEXT);
            return r;
        }
    }
}
