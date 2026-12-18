package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.E2;
import de.mediathek.rekorder.mdk.Epg;
import de.mediathek.rekorder.mdk.Mdk;
import de.mediathek.rekorder.mdk.Node;
import de.mediathek.rekorder.mdk.Urls;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Reines Textmenü für „HBV“ (HbbTV der Sender), „EPG“ (Fernsehprogramm) und „E2“ (Sender vom Enigma2-Receiver).
 * Keine Bilder: links die Einträge, rechts die Infos zum gewählten Eintrag.
 */
public class MdkActivity extends BaseActivity {
    static final String ROOT = "root";
    /** E2-Zugangsdaten nicht aus den Einstellungen laden (Senderliste aus der E2-Einstellungsseite mit Testwerten). */
    static final String KEEP = "keep";

    private final List<Node> path = new ArrayList<>();
    private final List<Node> items = new ArrayList<>();
    private ListView list;
    private TextView crumb, status, iTitle, iText;
    private final Adapter adapter = new Adapter();
    /** Jede Ladeanfrage bekommt eine Nummer; veraltete Ergebnisse werden verworfen. */
    private int generation;
    private boolean busy;

    /** Adressen-Datei laden (einmal je Prozess). */
    static synchronized void setup(Context c) throws Exception {
        if (initialized) return;
        Urls.init(c.getAssets().open("mdk-urls.txt"), new File(c.getFilesDir(), "mdk-urls.txt"));
        initialized = true;
    }

    private static boolean initialized;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String root = getIntent().getStringExtra(ROOT);
        if (root == null) root = "hbv";
        if (!getIntent().getBooleanExtra(KEEP, false)) Prefs.applyE2(this);
        LinearLayout p = Ui.page(this, null);

        LinearLayout top = Ui.row(this);
        crumb = Ui.line(this, 22, Ui.TEXT, true);
        top.addView(crumb, Ui.lp(this, 0, -2, 1, 0, 0, 12, 0));
        status = Ui.line(this, 14, Ui.MUTED, false);
        status.setGravity(Gravity.END);
        top.addView(status, Ui.lp(this, -2, -2, 0, 0, 0, 0, 0));
        p.addView(top, Ui.lp(this, -1, -2, 0, 0, 0, 0, 10));

        LinearLayout body = Ui.row(this);
        body.setClipChildren(true);
        list = new ListView(this);
        list.setId(View.generateViewId());
        Ui.trapEnds(list, list);
        list.setAdapter(adapter);
        list.setSelector(Ui.sel(this));
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(this, 2));
        list.setVerticalFadingEdgeEnabled(true);
        list.setOnItemClickListener((l, v, i, id) -> open(i));
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> l, View v, int i, long id) { info(i); }
            @Override public void onNothingSelected(AdapterView<?> l) { }
        });
        body.addView(list, Ui.lp(this, 0, -1, 1.5f, 0, 0, 16, 0));

        LinearLayout d = Ui.col(this);
        d.setBackground(Ui.shape(this, Ui.PANEL, 0));
        d.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        iTitle = Ui.text(this, "", 19, Ui.TEXT, true);
        iTitle.setMaxLines(3);
        d.addView(iTitle, Ui.lp(this, -1, -2, 0, 0, 0, 0, 8));
        iText = Ui.text(this, "", 15, Ui.MUTED, false);
        iText.setLineSpacing(0, 1.15f);
        ScrollView sv = new ScrollView(this);
        sv.setFocusable(false);
        sv.addView(iText);
        d.addView(sv, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));
        body.addView(d, Ui.lp(this, 0, -1, 1, 0, 0, 0, 0));
        p.addView(body, Ui.lp(this, -1, 0, 1, 0, 0, 0, 0));

        String hint = root.equals("hbv") ? "OK: öffnen / Video: Abspielen oder Speichern" : "OK: öffnen / Sender: live ansehen";
        p.addView(Ui.text(this, hint + "      Zurück: eine Ebene höher      Kanal ▲▼: seitenweise", 13, Ui.MUTED, false),
                Ui.lp(this, -1, -2, 0, 0, 6, 0, 0));

        try {
            setup(this);
        } catch (Exception e) {
            crumb.setText(root.toUpperCase(java.util.Locale.ROOT));
            show(java.util.Collections.singletonList(Node.note("Fehler: Adressen-Datei nicht lesbar", Sftp.explain(e))), 0);
            return;
        }
        if (root.equals("e2") && !E2.configured()) {
            crumb.setText("E2");
            List<Node> l = new ArrayList<>();
            l.add(Node.action("Enigma2-Receiver einrichten …", "Noch kein Receiver eingetragen.\n\nAdresse (IP), Benutzer und Passwort "
                    + "des Webinterface (OpenWebif) in den Einstellungen angeben.", () -> {
                        startActivity(new Intent(this, E2ConfigActivity.class));
                        finish();
                        return false;
                    }));
            show(l, 0);
            return;
        }
        enter(root.equals("epg") ? Epg.root() : root.equals("e2") ? E2.root() : Mdk.hbv());
    }

    // ------------------------------------------------------------------ Navigation

    private void enter(Node n) {
        if (!path.isEmpty()) path.get(path.size() - 1).selected = Math.max(0, list.getSelectedItemPosition());
        if (n.kind != Node.Kind.FOLDER) n.selected = -1;
        path.add(n);
        load(n, false);
    }

    private void load(Node n, boolean force) {
        showCrumb();
        if (n.children != null && !force) {
            show(n.children, n.selected);
            return;
        }
        final int gen = ++generation;
        items.clear();
        adapter.notifyDataSetChanged();
        info(-1);
        iTitle.setText(n.title);
        iText.setText("Lädt …");
        status.setText("Lädt …");
        new Thread(() -> {
            List<Node> r;
            String err = null;
            try {
                r = n.loader.load();
            } catch (Exception e) {
                r = null;
                err = e instanceof de.mediathek.rekorder.core.FatalException
                        ? "Seite beim Sender nicht (mehr) abrufbar: " + e.getMessage().replaceFirst("^Stream ist nicht \\(mehr\\) abrufbar ", "")
                        : Sftp.explain(e);
            }
            final List<Node> res = r;
            final String error = err;
            runOnUiThread(() -> {
                if (gen != generation || !Ui.alive(this)) return;
                if (res == null) {
                    List<Node> e = new ArrayList<>();
                    e.add(Node.action("↻ Erneut versuchen", "Fehler: " + error, () -> { load(n, true); return false; }));
                    show(e, 0);
                    status.setText("Fehler");
                    return;
                }
                n.children = res;
                show(res, n.selected);
            });
        }).start();
    }

    private void show(List<Node> nodes, int sel) {
        items.clear();
        items.addAll(nodes);
        adapter.notifyDataSetChanged();
        if (sel < 0) { // erstmals geöffnet: als „aktuell“ markierte Zeile (z. B. laufende Sendung) vorwählen
            sel = 0;
            for (int i = 0; i < items.size(); i++) if (items.get(i).current) { sel = i; break; }
        }
        int s = Math.max(0, Math.min(sel, items.size() - 1));
        list.setSelection(s);
        list.requestFocus();
        info(items.isEmpty() ? -1 : s);
        status.setText(items.size() + (items.size() == 1 ? " Eintrag" : " Einträge"));
    }

    private void showCrumb() {
        StringBuilder b = new StringBuilder();
        for (Node n : path) b.append(b.length() > 0 ? "  ›  " : "").append(n.title);
        crumb.setText(b);
        // lange Pfade: Ende zeigen
        crumb.setEllipsize(android.text.TextUtils.TruncateAt.START);
    }

    private void info(int i) {
        if (i < 0 || i >= items.size()) {
            iTitle.setText("");
            iText.setText("");
            return;
        }
        Node n = items.get(i);
        iTitle.setText(n.title);
        String kind;
        switch (n.kind) {
            case VIDEO: kind = "Video · OK: Abspielen / Speichern"; break;
            case AUDIO: kind = "Audio · OK: Abhören / Speichern"; break;
            case RADIO: kind = "Radio live · OK: Abhören"; break;
            case LIVE: kind = "Live · OK: ansehen"; break;
            case FOLDER: kind = "Ordner · OK: öffnen"; break;
            default: kind = "";
        }
        iText.setText(n.info.isEmpty() ? kind : n.info + (kind.isEmpty() ? "" : "\n\n" + kind));
    }

    private void open(int i) {
        if (i < 0 || i >= items.size() || busy) return;
        Node n = items.get(i);
        switch (n.kind) {
            case FOLDER:
                enter(n);
                break;
            case VIDEO:
            case AUDIO:
                resolve(n);
                break;
            case RADIO:
                Player.live(this, n.title, n.url);
                break;
            case LIVE:
                Player.live(this, n.label != null ? n.label : n.title, n.url);
                break;
            case ACTION:
                if (n.action.run() && path.size() > 1) {
                    path.remove(path.size() - 1);
                    Node parent = path.get(path.size() - 1);
                    parent.children = null; // Titel (z. B. Sender) neu aufbauen
                    load(parent, true);
                }
                break;
            default:
                break;
        }
    }

    /** Stream-Adressen ermitteln, dann Abspielen oder Speichern anbieten. */
    private void resolve(Node n) {
        busy = true;
        status.setText("Streams werden ermittelt …");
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
            runOnUiThread(() -> {
                busy = false;
                if (!Ui.alive(this)) return;
                status.setText(items.size() + " Einträge");
                if (film == null) {
                    Ui.message(this, "Nicht verfügbar", error);
                    return;
                }
                choose(n, film);
            });
        }).start();
    }

    private void choose(Node n, Film f) {
        boolean audio = n.kind == Node.Kind.AUDIO;
        String[] opts = {audio ? "Abhören" : "Abspielen", "Speichern … (Qualität wählen)", "Abbrechen"};
        Ui.menu(this, f.title, opts, i -> {
            if (i == 0) Player.play(this, f);
            else if (i == 1) startActivity(new Intent(this, DetailActivity.class).putExtra("film", f.toJson()));
        });
    }

    @Override public void onBackPressed() {
        if (path.size() > 1) {
            generation++; // laufendes Laden verwerfen
            path.remove(path.size() - 1);
            load(path.get(path.size() - 1), false);
        } else {
            super.onBackPressed();
        }
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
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
        return super.onKeyDown(k, e);
    }

    // ------------------------------------------------------------------ Liste

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            LinearLayout r = (LinearLayout) v;
            Context c = MdkActivity.this;
            if (r == null) {
                r = Ui.row(c);
                r.setPadding(Ui.dp(c, 8), Ui.dp(c, 9), Ui.dp(c, 14), Ui.dp(c, 9));
                TextView icon = Ui.text(c, "", 17, Ui.ACCENT, true);
                icon.setGravity(Gravity.CENTER);
                r.addView(icon, Ui.lp(c, 30, -2, 0, 0, 0, 6, 0));
                r.addView(Ui.line(c, 18, Ui.TEXT, false), Ui.lp(c, 0, -2, 1, 0, 0, 0, 0));
            }
            Node n = items.get(i);
            String ic;
            switch (n.kind) {
                case FOLDER: ic = "▸"; break;
                case VIDEO: ic = "▶"; break;
                case AUDIO: ic = "♪"; break;
                case RADIO: ic = "◉"; break;
                case LIVE: ic = "▶"; break;
                case ACTION: ic = "•"; break;
                default: ic = "";
            }
            ((TextView) r.getChildAt(0)).setText(ic);
            TextView t = (TextView) r.getChildAt(1);
            t.setText(n.title);
            t.setTextColor(n.kind == Node.Kind.NOTE ? Ui.MUTED : Ui.TEXT);
            return r;
        }
    }
}
