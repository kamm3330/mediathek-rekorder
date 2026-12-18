package de.mediathek.rekorder;

import de.mediathek.rekorder.core.Feeds;
import de.mediathek.rekorder.core.Film;
import de.mediathek.rekorder.core.Fmt;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.mdk.Node;

import java.util.ArrayList;
import java.util.List;

/** Menüs für „Podcast“ (Podcasts.opml) und „RSS-Feed“ (RSS.txt). */
final class Feeds2 {
    private Feeds2() {}

    private static String date(long t) { return t > 0 ? Fmt.date(t) : ""; }

    static Node podcastRoot(HomeActivity a, Runnable reload) {
        return Node.folder("Podcasts", "", () -> {
            UserFiles.Text t = UserFiles.read(a, Feeds.PODCAST_FILE);
            List<Node> r = new ArrayList<>();
            for (Feeds.Entry e : Feeds.parseOpml(t.text)) {
                r.add(Node.folder(e.name, e.url, () -> episodes(e)).img(e.logo));
            }
            if (r.isEmpty()) r.add(Node.note("(keine Podcasts)", "Podcasts.opml enthält keine Einträge mit xmlUrl."));
            r.add(Node.action("↻ Podcasts.opml neu laden", "Datei: " + t.where, () -> { reload.run(); return false; }));
            return r;
        });
    }

    private static List<Node> episodes(Feeds.Entry e) throws Exception {
        Feeds.Feed f = Feeds.parseFeed(Http.getText(e.url)[1]);
        List<Node> r = new ArrayList<>();
        String name = f.title.isEmpty() ? e.name : f.title;
        for (Feeds.Item it : f.items) {
            if (it.audio.isEmpty()) continue;
            Film film = new Film();
            film.channel = name;
            film.topic = name;
            film.title = it.title;
            film.description = it.text;
            film.urlHd = film.urlLow = "";
            film.urlStd = it.audio;
            film.timestamp = it.time;
            film.duration = it.duration;
            String info = de.mediathek.rekorder.core.Feeds.htmlToText(it.text, null);
            String head = date(it.time) + (it.duration > 0 ? " · " + Fmt.duration(it.duration) : "");
            r.add(Node.audio(it.title, head + "\n\n" + info, film).img(it.image.isEmpty() ? f.image : it.image));
            if (r.size() >= 300) break;
        }
        if (r.isEmpty()) r.add(Node.note("(keine Folgen mit Audio)", f.description));
        return r;
    }

    static Node rssRoot(HomeActivity a, Runnable reload) {
        return Node.folder("RSS-Feeds", "", () -> {
            UserFiles.Text t = UserFiles.read(a, Feeds.RSS_FILE);
            List<Node> r = new ArrayList<>();
            for (Feeds.Entry e : Feeds.parseList(t.text)) r.add(Node.folder(e.name, e.url, () -> articles(a, e)));
            if (r.isEmpty()) r.add(Node.note("(keine Feeds)", "RSS.txt enthält keine Zeilen FeedName=URL."));
            r.add(Node.action("↻ RSS.txt neu laden", "Datei: " + t.where, () -> { reload.run(); return false; }));
            return r;
        });
    }

    /** RSS: Artikel des gewählten Feeds (Auswahl oben über pickFeed). */
    static Node rssFeed(HomeActivity a) {
        String want = Prefs.sp(a).getString("rssFeed", "");
        Node[] self = new Node[1];
        self[0] = Node.folder(want.isEmpty() ? "RSS-Feed" : want, "", () -> {
            UserFiles.Text t = UserFiles.read(a, Feeds.RSS_FILE);
            List<Feeds.Entry> es = Feeds.parseList(t.text);
            if (es.isEmpty()) {
                List<Node> r = new ArrayList<>();
                r.add(Node.note("(keine Feeds)", "RSS.txt enthält keine Zeilen FeedName=URL.\n\nDatei: " + t.where));
                return r;
            }
            Feeds.Entry e = es.get(0);
            for (Feeds.Entry x : es) if (x.name.equals(want)) { e = x; break; }
            self[0].label = e.name;
            return articles(a, e);
        });
        return self[0];
    }

    /** Auswahlliste der Feeds aus RSS.txt; Wahl wird gemerkt. */
    static void pickFeed(HomeActivity a, NodePanel panel) {
        new Thread(() -> {
            UserFiles.Text t = UserFiles.read(a, Feeds.RSS_FILE);
            List<Feeds.Entry> es = Feeds.parseList(t.text);
            a.runOnUiThread(() -> {
                if (!Ui.alive(a)) return;
                String cur = Prefs.sp(a).getString("rssFeed", "");
                String[] names = new String[es.size() + 1];
                int sel = 0;
                for (int i = 0; i < es.size(); i++) {
                    names[i] = es.get(i).name;
                    if (names[i].equals(cur)) sel = i;
                }
                names[es.size()] = "↻ RSS.txt neu laden";
                Ui.choose(a, "RSS-Feed wählen", names, sel, i -> {
                    if (i < es.size()) Prefs.sp(a).edit().putString("rssFeed", es.get(i).name).apply();
                    panel.restart();
                });
            });
        }).start();
    }

    private static List<Node> articles(HomeActivity a, Feeds.Entry e) throws Exception {
        Feeds.Feed f = Feeds.parseFeed(Http.getText(e.url)[1]);
        List<Node> r = new ArrayList<>();
        for (Feeds.Item it : f.items) {
            StringBuilder b = new StringBuilder();
            if (it.time > 0) b.append(date(it.time)).append("\n\n");
            b.append(it.text.isEmpty() ? "(kein Text)" : it.text);
            if (!it.link.isEmpty() || !it.links.isEmpty()) {
                b.append("\n\nLinks:");
                if (!it.link.isEmpty()) b.append("\n• ").append(it.link);
                for (String l : it.links) b.append("\n• ").append(l);
            }
            if (!it.audio.isEmpty()) b.append("\n\nAudio/Video: ").append(it.audio);
            List<Node> opts = new ArrayList<>();
            List<String> urls = new ArrayList<>();
            if (!it.link.isEmpty()) urls.add(it.link);
            for (String l : it.links) if (!urls.contains(l)) urls.add(l);
            for (int k = 0; k < urls.size(); k++) {
                String u = urls.get(k);
                String host = u.replaceFirst("^https?://(www\\.)?", "");
                if (host.length() > 70) host = host.substring(0, 70) + "…";
                opts.add(Node.action((k == 0 && !it.link.isEmpty() ? "🌐 Artikel öffnen: " : "🔗 ") + host, "",
                        () -> { WebActivity.open(a, it.title, u); return false; }));
            }
            r.add(opts.isEmpty() ? Node.note(it.title, b.toString()).img(it.image)
                    : Node.choice(it.title, b.toString(), opts).img(it.image));
        }
        if (r.isEmpty()) r.add(Node.note("(keine Einträge)", f.description));
        return r;
    }
}
