package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.Node;
import de.mediathek.rekorder.mdk.Youtube;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** YouTube: beliebte Videos nach Rubriken, Suche, gemerkte Kanäle und Videos; eigener API-Schlüssel nötig. */
final class YoutubePanel extends TilesPanel {
    private static final String CHANNELS = "youtubeChannels", VIDEOS = "youtubeVideos";
    private static final Object[][] CATEGORIES = {{"Musik", "10", R.drawable.ic_radio}, {"Nachrichten & Politik", "25", R.drawable.ic_news},
            {"Sport", "17", R.drawable.ic_sport}, {"Unterhaltung", "24", R.drawable.ic_star}, {"Film & Animation", "1", R.drawable.ic_video1},
            {"Wissenschaft & Technik", "28", R.drawable.ic_science}, {"Praktische Tipps", "26", R.drawable.ic_bulb}, {"Autos & Fahrzeuge", "2", R.drawable.ic_car},
            {"Tiere", "15", R.drawable.ic_paw}, {"Gaming", "20", R.drawable.ic_game}, {"Menschen & Blogs", "22", R.drawable.ic_blog}};

    YoutubePanel(HomeActivity a) {
        super(a, "YouTube");
        Youtube.marks = new Youtube.Channels() {
            @Override public boolean has(String id) { return indexOf(array(CHANNELS), id) >= 0; }
            @Override public void toggle(String id, String name, String image) { YoutubePanel.this.toggle(CHANNELS, id, name, image); }
        };
        Youtube.extras = this::extras;
    }

    @Override List<TileGrid.Tile> tiles() {
        List<TileGrid.Tile> t = new ArrayList<>();
        t.add(tile("Meine Abos", "Neue Videos, Kanäle", R.drawable.ic_user, () -> start(this::subscriptions)));
        t.add(tile("Beliebt", "Videos in Deutschland", R.drawable.ic_fire, () -> start(() -> Youtube.popular("Beliebt", ""))));
        t.add(tile("Suche", "Videos suchen", R.drawable.ic_search, () -> start(() -> searchRoot("youtubeSearches", "YouTube durchsuchen",
                "Sucht Videos auf YouTube.\n\nHinweis: Suchen verbraucht viel vom Tageskontingent des API-Schlüssels, die Rubriken dagegen kaum etwas.", Youtube::search))));
        t.add(tile("Kanäle", "Gemerkte und neue Kanäle", R.drawable.ic_people, () -> start(this::channels)));
        t.add(tile("Gemerkt", "Gemerkte Videos", R.drawable.ic_instapaper, () -> start(this::saved)));
        for (Object[] c : CATEGORIES) t.add(tile((String) c[0], "", (Integer) c[2], () -> start(() -> Youtube.popular((String) c[0], (String) c[1]))));
        return t;
    }

    @Override String footer() { return "OK: öffnen      Quelle: YouTube Data API (eigener Schlüssel, Einstellungen › „YouTube-API-Schlüssel“)"; }

    /** Erst der Schlüssel, dann die Liste. */
    private void start(NodePanel.Root root) {
        Youtube.key = Prefs.youtube(a);
        if (!Youtube.key.isEmpty()) { open(root); return; }
        askKey(a, () -> {
            Youtube.key = Prefs.youtube(a);
            if (!Youtube.key.isEmpty() && visible()) open(root);
        });
    }

    static void askKey(Activity a, Runnable saved) {
        TilesPanel.ask(a, "YouTube-API-Schlüssel", Prefs.youtube(a).isEmpty() ? "AIza… (console.cloud.google.com › YouTube Data API v3)" : "neuer Schlüssel (der alte bleibt sonst erhalten)",
                "Prüfen und speichern", k -> {
            if (!k.matches("[\\w-]{20,80}")) { Ui.message(a, "Nicht gespeichert", "Das sieht nicht wie ein API-Schlüssel aus (nur Buchstaben, Ziffern, - und _)."); return; }
            Toast.makeText(a, "Schlüssel wird geprüft …", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                String err = null;
                try { Youtube.test(k); } catch (Exception e) { err = Sftp.explain(e); }
                final String error = err;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a)) return;
                    if (error != null) { Ui.message(a, "Nicht gespeichert", error); return; }
                    Prefs.saveYoutube(a, k);
                    Toast.makeText(a, "Schlüssel gespeichert", Toast.LENGTH_SHORT).show();
                    saved.run();
                });
            }, "youtube").start();
        });
    }

    // ------------------------------------------------------------------ Meine Abos

    private static final String ME = "youtubeMe", ME_NAME = "youtubeMeName", CSV = "Abos.csv";

    /** Abos über den eigenen Kanal (öffentlich) oder aus Abos.csv im Aufnahme-Ordner (Google-Export). */
    private Node subscriptions() {
        Node f = Node.folder("Meine Abos", "", () -> {
            List<Node> r = new ArrayList<>();
            String me = Prefs.sp(a).getString(ME, "");
            List<Youtube.Sub> subs = new ArrayList<>();
            String problem = "";
            if (!me.isEmpty()) {
                try { subs = Youtube.subscriptions(me); } catch (Exception e) { problem = Sftp.explain(e); }
            }
            if (subs.isEmpty()) {
                String csv = null;
                try { csv = UserFiles.readExisting(a, CSV); } catch (Exception ignored) { /* keine Datei */ }
                if (csv != null) subs = Youtube.fromCsv(csv);
            }
            if (!subs.isEmpty()) {
                final List<Youtube.Sub> all = subs;
                r.add(Node.folder("Neueste Videos", "Die neuesten Videos aus allen " + all.size() + " Abos.", () -> Youtube.newest(all)));
                for (Youtube.Sub s : all) r.add(Youtube.channel(s.id, s.name, "Abonnierter Kanal", s.image));
            } else if (!problem.isEmpty()) {
                r.add(Node.note("Abos nicht abrufbar", problem));
            }
            r.add(Node.action(me.isEmpty() ? "Mein YouTube-Kanal …" : "Anderer Kanal …", (me.isEmpty() ? "" : "Eingetragen: " + Prefs.sp(a).getString(ME_NAME, me) + "\n\n")
                    + "Den eigenen Kanal eintragen, z. B. @name. Er steht bei YouTube unter dem Profilbild › „Mein Kanal“.\n\n"
                    + "Die Abos müssen dafür öffentlich sein: youtube.com/account_privacy › „Alle meine Abos geheim halten“ ausschalten.\n\n"
                    + "Ohne Freigabe geht es mit der Datei Abos.csv (takeout.google.com › YouTube › Abos) im Aufnahme-Ordner.", () -> {
                askMe();
                return false;
            }));
            return r;
        });
        f.fresh = true;
        return f;
    }

    private void askMe() {
        ask(a, "Mein YouTube-Kanal", "@name oder Kanal-Adresse", "Speichern", in -> {
            Toast.makeText(a, "Kanal wird gesucht …", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                Youtube.Sub c = null;
                String err = null;
                try { c = Youtube.findChannel(in); } catch (Exception e) { err = Sftp.explain(e); }
                final Youtube.Sub ch = c;
                final String error = err;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a)) return;
                    if (error != null) { Ui.message(a, "Nicht gespeichert", error); return; }
                    Prefs.sp(a).edit().putString(ME, ch.id).putString(ME_NAME, ch.name).apply();
                    Toast.makeText(a, "Kanal: " + ch.name, Toast.LENGTH_SHORT).show();
                    if (visible()) reopen(this::subscriptions);
                });
            }, "youtube").start();
        });
    }

    // ------------------------------------------------------------------ Kanäle und gemerkte Videos

    private Node channels() {
        Node f = Node.folder("Kanäle", "", () -> {
            List<Node> r = new ArrayList<>();
            JSONArray l = array(CHANNELS);
            for (int i = 0; i < l.length(); i++) {
                JSONObject o = l.optJSONObject(i);
                if (o != null) r.add(Youtube.channel(o.optString("id"), o.optString("name"), "Gemerkter Kanal", o.optString("image")));
            }
            r.add(Node.action("Kanal suchen …", "Kanal nach Namen suchen und im Kanal oben mit „☆ Kanal merken“ hier ablegen.", () -> {
                ask(a, "YouTube-Kanal suchen", "Name des Kanals", "Suchen", q -> go(Youtube.searchChannels(q)));
                return false;
            }));
            return r;
        });
        f.fresh = true;
        return f;
    }

    private Node saved() {
        Node f = Node.folder("Gemerkt", "", () -> {
            JSONArray l = array(VIDEOS);
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null) ids.add(l.optJSONObject(i).optString("id"));
            List<Node> r = ids.isEmpty() ? new ArrayList<>() : Youtube.byIds(ids);
            if (r.isEmpty()) r.add(Node.note("(noch nichts gemerkt)", "Auf einem Video OK lang drücken und „☆ Video merken“ wählen."));
            return r;
        });
        f.fresh = true;
        return f;
    }

    private List<Node> extras(String id, String title, String channelId, String channel, String image) {
        List<Node> r = new ArrayList<>();
        r.add(Node.action(indexOf(array(VIDEOS), id) >= 0 ? "★ Video nicht mehr merken" : "☆ Video merken", "", () -> {
            Toast.makeText(a, toggle(VIDEOS, id, title, image) ? "Video gemerkt" : "Video entfernt", Toast.LENGTH_SHORT).show();
            return false;
        }));
        if (channelId.startsWith("UC")) r.add(Node.folder("Kanal öffnen: " + channel, "", () -> Youtube.channel(channelId, channel, "", null).loader.load()));
        r.add(Node.action("In der YouTube-App öffnen", "", () -> {
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                Toast.makeText(a, "Keine passende App gefunden", Toast.LENGTH_LONG).show();
            }
            return false;
        }));
        return r;
    }

    private static int indexOf(JSONArray l, String id) {
        for (int i = 0; i < l.length(); i++) if (l.optJSONObject(i) != null && id.equals(l.optJSONObject(i).optString("id"))) return i;
        return -1;
    }

    private synchronized boolean toggle(String store, String id, String name, String image) {
        JSONArray l = array(store), n = new JSONArray();
        int at = indexOf(l, id);
        try {
            if (at < 0) n.put(new JSONObject().put("id", id).put("name", name).put("image", image == null ? "" : image));
        } catch (org.json.JSONException e) {
            throw new IllegalStateException(e);
        }
        for (int i = 0; i < l.length() && n.length() < 100; i++) if (i != at) n.put(l.opt(i));
        Prefs.sp(a).edit().putString(store, n.toString()).apply();
        return at < 0;
    }
}
