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
    /** Auswahlknopf oben links (RSS: Feed wählen). */
    Runnable picker;
    private Button pickBtn;
    private LinearLayout infoBox;

    private final List<Node> path = new ArrayList<>();
    private final List<Node> items = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private ListView list;
    private TextView crumb, iTitle, iText;
    private ImageView iImage;
    private ScrollView sv;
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
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) { info(i); }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
        body.addView(list, Ui.lp(c, 0, -1, wideInfo ? 1f : reader ? 1.1f : 1.6f, 0, 0, 14, 0));

        LinearLayout d = Ui.col(c);
        infoBox = d;
        d.setBackground(Ui.shape(c, Ui.PANEL, 0));
        d.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 14), Ui.dp(c, 12));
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
        if (reader) { // ► aus der Liste: Text scrollen mit ▲▼, ◄ zurück
            sv.setFocusable(true);
            // Kein Rahmen (der würde beim Scrollen mitwandern); im Text wird nur der Hintergrund etwas heller
            sv.setDefaultFocusHighlightEnabled(false);
            sv.setOnFocusChangeListener((v, f) -> d.setBackground(Ui.shape(c, f ? 0x26FFFFFF : Ui.PANEL, 0)));
            list.setNextFocusRightId(sv.getId());
            sv.setNextFocusLeftId(list.getId());
            sv.setNextFocusRightId(sv.getId());
            sv.setOnKeyListener((v, k, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int h = sv.getHeight() * 4 / 5;
                if (k == KeyEvent.KEYCODE_DPAD_DOWN) { sv.smoothScrollBy(0, Ui.dp(c, 60)); return true; }
                if (k == KeyEvent.KEYCODE_DPAD_UP) { sv.smoothScrollBy(0, -Ui.dp(c, 60)); return true; }
                if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN) { sv.smoothScrollBy(0, h); return true; }
                if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP) { sv.smoothScrollBy(0, -h); return true; }
                return false;
            });
        } else {
            sv.setFocusable(false);
            list.setNextFocusRightId(list.getId());
        }
        d.addView(sv, Ui.lp(c, -1, 0, 1, 0, 0, 0, 0));
        body.addView(d, Ui.lp(c, 0, -1, wideInfo ? 2f : 1f, 0, 0, 0, 0));
        p.addView(body, Ui.lp(c, -1, 0, 1, 0, 0, 0, 0));
        p.addView(Ui.text(c, hint, 12, Ui.MUTED, false), Ui.lp(c, -1, -2, 0, 0, 5, 0, 0));
        return p;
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
        list.setSelection(s);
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
            case AUDIO: kind = "Audio · OK: Abhören / Speichern / Favoriten"; break;
            case RADIO: kind = "Radio live · OK: Abhören"; break;
            case LIVE: kind = "Live · OK: ansehen"; break;
            case FILE: kind = ""; break;
            case FOLDER: kind = reader ? "" : "Ordner · OK: öffnen"; break;
            default: kind = "";
        }
        iText.setText(n.info.isEmpty() ? kind : n.info + (kind.isEmpty() ? "" : "\n\n" + kind));
        sv.scrollTo(0, 0);
        if (showImages() && n.image != null) {
            iImage.setVisibility(View.VISIBLE);
            Img.load(iImage, n.image, 0, 640, ok -> { if (!ok) iImage.setVisibility(View.GONE); });
        } else {
            iImage.setVisibility(View.GONE);
        }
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
                Player.live(a, n.title, n.url);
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
                boolean audio = n.kind == Node.Kind.AUDIO;
                boolean fav = Merkliste.contains(a, film);
                String[] opts = {audio ? "Abhören" : "Abspielen", "Speichern … (Qualität wählen)",
                        fav ? "★ Aus Favoriten entfernen" : "☆ In Favoriten speichern", "Abbrechen"};
                Ui.menu(a, film.title, opts, i -> {
                    if (i == 0) Player.play(a, film);
                    else if (i == 1) a.startActivity(new Intent(a, DetailActivity.class).putExtra("film", film.toJson()));
                    else if (i == 2) {
                        boolean on = Merkliste.toggle(a, film);
                        Toast.makeText(a, on ? "In Favoriten gespeichert" : "Aus Favoriten entfernt", Toast.LENGTH_SHORT).show();
                    }
                });
            });
        }).start();
    }

    @Override boolean back() {
        if (reader && sv.hasFocus()) {
            list.requestFocus();
            return true;
        }
        if (path.size() > 1) {
            generation++;
            path.remove(path.size() - 1);
            load(path.get(path.size() - 1), false, true);
            return true;
        }
        return false;
    }

    @Override boolean key(int k, KeyEvent e) {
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
        if (reader || !showImages()) return false;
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
                t.setMaxLines(2);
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
            String ic;
            switch (n.kind) {
                case FOLDER: ic = "▸"; break;
                case VIDEO: case LIVE: case FILE: ic = "▶"; break;
                case AUDIO: ic = "♪"; break;
                case RADIO: ic = "◉"; break;
                case ACTION: case TASK: ic = "•"; break;
                case CHOICE: ic = "…"; break;
                default: ic = "";
            }
            TextView icon = (TextView) r.getChildAt(1);
            icon.setText(ic);
            icon.setTextColor(Ui.kodi ? Ui.MUTED : Ui.ACCENT);
            TextView t = (TextView) r.getChildAt(2);
            t.setText(n.title);
            t.setTextColor(n.kind == Node.Kind.NOTE && !reader ? Ui.MUTED : Ui.TEXT);
            return r;
        }
    }
}
