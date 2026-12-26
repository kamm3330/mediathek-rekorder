package de.mediathek.rekorder;

import android.widget.Button;

import de.mediathek.rekorder.mdk.Node;
import de.mediathek.rekorder.mdk.Wiktionary;

/** DICT: Wörter nachschlagen im freien Wörterbuch Wiktionary (deutsch und englisch), Aufbau wie „Wiki“. */
final class DictPanel extends WikiPanel {
    private static final String[] LANG = {"", "de", "en"}, NAMES = {"Deutsch + Englisch", "Deutsch", "Englisch"};
    private Button lang;

    DictPanel(HomeActivity a) { super(a); }

    private int cur() { return Math.max(0, java.util.Arrays.asList(LANG).indexOf(Prefs.sp(a).getString("dictLang", ""))); }

    @Override String title() { return "DICT"; }

    @Override String key() { return "dictSearches"; }

    @Override String source() { return "Wiktionary"; }

    @Override String hint() { return "Wort nachschlagen … (OK: Tastatur)"; }

    @Override String intro() {
        return "Oben ins Suchfeld gehen (▲), OK drücken, Wort eingeben und „Suchen“.\n\nDie Einträge nennen Bedeutungen, Aussprache, Herkunft, Beispiele und Übersetzungen.\n\n"
                + "• Deutsch: Erklärungen auf Deutsch, auch zu vielen fremden Wörtern (de.wiktionary.org)\n• Englisch: Erklärungen auf Englisch zu Wörtern aus fast allen Sprachen (en.wiktionary.org)\n\n"
                + "Mit dem Knopf neben „Suchen“ lässt sich das Wörterbuch wählen.";
    }

    @Override Node find(String q) { return Wiktionary.search(q, LANG[cur()]); }

    @Override Button extra() {
        lang = Ui.button(a, NAMES[cur()] + " ▾", () -> Ui.choose(a, "Welches Wörterbuch?", NAMES, cur(), i -> {
            Prefs.sp(a).edit().putString("dictLang", LANG[i]).apply();
            lang.setText(NAMES[i] + " ▾");
            restart(); // die gemerkten Begriffe suchen ab jetzt im gewählten Wörterbuch
        }));
        return lang;
    }
}
