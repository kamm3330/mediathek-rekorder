package de.mediathek.rekorder;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import de.mediathek.rekorder.core.Sftp;
import de.mediathek.rekorder.mdk.Node;
import de.mediathek.rekorder.mdk.Tmdb;

import java.util.ArrayList;
import java.util.List;

/** Menü „KINO“: Kinostarts von TMDb; eigener (kostenloser) API-Schlüssel nötig. */
final class KinoAccess {
    private KinoAccess() {}

    static final String KEY = "tmdbKey";
    private static final String HOWTO = "KINO zeigt die Kinostarts in Deutschland mit Beschreibung und Trailern aus The Movie Database (TMDb). Dafür braucht es einen eigenen, kostenlosen API-Schlüssel. Am PC oder Handy:\n\n"
            + "1. themoviedb.org öffnen, Konto anlegen und anmelden\n2. themoviedb.org/settings/api öffnen und einen Schlüssel für private Nutzung beantragen\n"
            + "3. „API-Schlüssel“ (32 Zeichen) kopieren\n4. Hier mit OK eingeben – am bequemsten über die Tastatur der Google-TV-App auf dem Handy\n\n"
            + "Der Schlüssel wird nur verschlüsselt auf diesem Fernseher gespeichert.";

    static Node root(HomeActivity a, NodePanel[] panel) {
        Tmdb.key = Prefs.key(a, KEY);
        Tmdb.extras = (name, id) -> Node.action("In der YouTube-App öffnen" + (name.isEmpty() ? "" : ": " + name), "", () -> {
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                Toast.makeText(a, "Keine passende App gefunden", Toast.LENGTH_LONG).show();
            }
            return false;
        });
        if (!Tmdb.key.isEmpty()) return Tmdb.cinema();
        return Node.folder("KINO", "", () -> {
            List<Node> r = new ArrayList<>();
            r.add(Node.action("TMDb-API-Schlüssel eingeben …", HOWTO, () -> { askKey(a, panel[0]::restart); return false; }));
            r.add(Node.note("Über TMDb", Tmdb.NOTICE));
            return r;
        });
    }

    static void askKey(Activity a, Runnable saved) {
        TilesPanel.ask(a, "TMDb-API-Schlüssel", "32 Zeichen (themoviedb.org/settings/api)", "Prüfen und speichern", in -> {
            String k = in.trim();
            if (!Tmdb.valid(k)) { Ui.message(a, "Nicht gespeichert", "Das sieht nicht wie ein TMDb-Schlüssel aus: 32 Zeichen aus 0–9 und a–f (oder der lange „Lesezugriffstoken“)."); return; }
            Toast.makeText(a, "Schlüssel wird geprüft …", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                String err = null;
                try { Tmdb.test(k); } catch (Exception e) { err = Sftp.explain(e); }
                final String error = err;
                a.runOnUiThread(() -> {
                    if (!Ui.alive(a)) return;
                    if (error != null) { Ui.message(a, "Nicht gespeichert", error); return; }
                    Prefs.saveKey(a, KEY, k);
                    Toast.makeText(a, "Schlüssel gespeichert", Toast.LENGTH_SHORT).show();
                    saved.run();
                });
            }, "tmdb").start();
        });
    }
}
