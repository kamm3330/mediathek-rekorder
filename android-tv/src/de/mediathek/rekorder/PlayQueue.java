package de.mediathek.rekorder;

import android.content.Context;

import de.mediathek.rekorder.core.FatalException;
import de.mediathek.rekorder.core.Http;
import de.mediathek.rekorder.core.Playlist;
import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.core.SftpConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Laufende Playlist: Reihenfolge, Zufall, Wiederholen und die Adresse jedes Titels. */
final class PlayQueue {
    /** Zuletzt gestartete Playlist (PlayerActivity und PlaylistPanel). */
    static PlayQueue current;

    final String source, dir;
    final List<Playlist.Item> items;
    int pos;
    private List<Integer> order;

    /** source: Pfad der Playlist; dir: Ordner für relative Pfade. */
    PlayQueue(String source, String dir, List<Playlist.Item> items, int pos, boolean shuffle) {
        this.source = source;
        this.dir = dir;
        this.items = new ArrayList<>(items);
        this.pos = pos;
        setShuffle(shuffle);
    }

    Playlist.Item item() { return items.get(pos); }

    void setShuffle(boolean on) {
        order = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) order.add(i);
        if (!on) return;
        Collections.shuffle(order);
        order.remove((Integer) pos);
        order.add(0, pos); // laufender Titel zuerst
    }

    /** Nummer des nächsten (step 1) oder vorigen (-1) Titels; -1 = Ende. */
    int peek(int step, boolean wrap) {
        int n = order.indexOf(pos) + step;
        if (n >= 0 && n < order.size()) return order.get(n);
        return wrap ? order.get(n < 0 ? order.size() - 1 : 0) : -1;
    }

    /** Abspielbare Adresse des Titels (im Hintergrund aufrufen). */
    static String resolve(Context c, PlayQueue q, Playlist.Item i) throws Exception {
        if (!i.remote()) {
            SftpConfig cfg = Prefs.configLists(c);
            String path;
            try (Sftp s = Sftp.open(cfg)) { path = Playlist.find(s, q.dir, i.location); }
            cfg.dir = "/";
            return PlayService.url(cfg, path.substring(1), Prefs.playSecret(c));
        }
        String u = i.location.replaceFirst("\\|.*$", ""); // Kodi-Zusätze wie |User-Agent=…
        if (!u.matches("(?i)https?://.*"))
            throw new FatalException("Adressen mit " + u.substring(0, u.indexOf("://") + 3) + " kann der Player nicht abspielen.");
        for (int k = 0; k < 3 && Playlist.isRemoteList(u); k++) { // Radiosender: .pls/.m3u enthält erst die Stream-Adresse
            String[] t = Http.getText(u);
            List<Playlist.Item> l = Playlist.parse(t[1]);
            if (l.isEmpty()) throw new FatalException("Die Playlist des Senders ist leer.");
            u = Http.resolve(t[0], l.get(0).location);
        }
        return u;
    }
}
