package de.mediathek.rekorder;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Off-Timer: Laufzeit oder Uhrzeit, an/aus, danach Wiedergabe stoppen, App beenden und Bildschirm aus. */
final class OffTimerPanel extends Panel {
    private Button bOn, bClock, bEnd, bScreen;
    private final List<Button> durations = new ArrayList<>();
    private TextView big, small;
    private final Runnable update = this::update;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            if (visible()) big.postDelayed(this, 15_000);
        }
    };

    OffTimerPanel(HomeActivity a) { super(a); }

    @Override String title() { return "Off-Timer"; }

    @Override protected View create() {
        LinearLayout p = Ui.col(a);
        p.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), 0);

        LinearLayout box = Ui.col(a);
        box.setBackground(Ui.shape(a, Ui.PANEL, 0));
        box.setPadding(Ui.dp(a, 18), Ui.dp(a, 12), Ui.dp(a, 18), Ui.dp(a, 14));
        big = Ui.text(a, "", 30, Ui.TEXT, false);
        big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        box.addView(big);
        small = Ui.text(a, "", 14, Ui.MUTED, false);
        box.addView(small, Ui.lp(a, -1, -2, 0, 0, 4, 0, 0));
        p.addView(box, Ui.lp(a, -1, -2, 0, 0, 0, 0, 16));

        bOn = Ui.button(a, "", () -> {
            SleepTimer.setOn(a, !SleepTimer.on(a));
            update();
        });
        p.addView(row(label("Off-Timer"), bOn), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));

        LinearLayout dur = Ui.row(a);
        dur.addView(label("Laufzeit"));
        for (int m : SleepTimer.MINUTES) {
            Button b = Ui.button(a, m < 60 ? m + " Min" : m / 60 + " Std", () -> {
                SleepTimer.setMinutes(a, m);
                update();
            });
            durations.add(b);
            dur.addView(b, Ui.lp(a, 0, -2, 1, 0, 0, 8, 0));
        }
        Ui.trapEnds(durations.get(0), durations.get(durations.size() - 1));
        p.addView(dur, Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));

        bClock = Ui.button(a, "", this::pickClock);
        p.addView(row(label("Uhrzeit"), bClock), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));

        bEnd = Ui.button(a, "", () -> {
            SleepTimer.setEnd(a);
            update();
        });
        p.addView(row(label("Ende"), bEnd), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));

        bScreen = Ui.button(a, "", this::toggleScreen);
        p.addView(row(label("Danach"), bScreen), Ui.lp(a, -1, -2, 0, 0, 0, 0, 10));

        TextView hint = Ui.text(a, "Wenn die Zeit abgelaufen ist: laufende Wiedergabe (Film, Live-TV, Radio, Podcast, Diashow) "
                + "wird gestoppt und die App beendet; ist „Bildschirm aus“ gewählt, geht der Fernseher danach in Bereitschaft "
                + "(wie mit der Ein/Aus-Taste). Eine Minute vorher erscheint ein Hinweis. Aufnahmen laufen weiter.\n"
                + "Laufzeit gilt einmal ab jetzt; eine Uhrzeit gilt jeden Tag, bis der Off-Timer ausgeschaltet wird; "
                + "„Wiedergabe fertig“ gilt einmal.", 13, Ui.MUTED, false);
        hint.setLineSpacing(0, 1.15f);
        p.addView(hint, Ui.lp(a, -1, -2, 0, 0, 8, 0, 0));
        return p;
    }

    private TextView label(String s) {
        TextView t = Ui.text(a, s, 16, Ui.TEXT, false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setLayoutParams(Ui.lp(a, 110, -2, 0, 0, 0, 8, 0));
        return t;
    }

    private LinearLayout row(View l, Button b) {
        LinearLayout r = Ui.row(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(l);
        r.addView(b, Ui.lp(a, 0, -2, 1, 0, 0, 0, 0));
        Ui.trapEnds(b, b);
        return r;
    }

    private void pickClock() {
        // Auswahl in 15-Minuten-Schritten ab der nächsten Viertelstunde, 24 Stunden lang
        Calendar k = Calendar.getInstance();
        int now = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
        int first = (now / 15 + 1) * 15;
        String[] t = new String[96];
        int[] v = new int[96];
        int cur = 0;
        for (int i = 0; i < 96; i++) {
            v[i] = (first + i * 15) % (24 * 60);
            int in = (first + i * 15) - now;
            t[i] = SleepTimer.clockText(v[i]) + " Uhr   (in " + SleepTimer.left(in * 60_000L) + ")";
            if (v[i] == SleepTimer.clock(a)) cur = i;
        }
        Ui.choose(a, "Ausschalten um …", t, cur, i -> {
            SleepTimer.setClock(a, v[i]);
            update();
        });
    }

    private void toggleScreen() {
        boolean on = !SleepTimer.screenOff(a);
        SleepTimer.setScreenOff(a, on);
        if (!on && SleepTimer.adminActive(a)) {
            SleepTimer.releaseScreenOff(a);
            android.widget.Toast.makeText(a, "Geräteadministrator abgegeben – die App lässt sich jetzt auf externen Speicher verschieben",
                    android.widget.Toast.LENGTH_LONG).show();
        }
        if (on && !SleepTimer.canScreenOff(a)) {
            Ui.confirm(a, "Bildschirm ausschalten erlauben",
                    "Zum Ausschalten des Bildschirms braucht die App eine Bedienungshilfe: In den Einstellungen unter "
                            + "„Bedienungshilfen“ den Dienst „Mediathek Off-Timer“ einschalten. Er schaltet nur den Bildschirm aus "
                            + "und liest keine Inhalte.\n\nEinstellungen jetzt öffnen?", "Öffnen …", () -> {
                        if (!SleepTimer.requestScreenOff(a))
                            Ui.message(a, "Nicht möglich", "Dieses Gerät bietet die Abfrage nicht an. Einmalig am PC per ADB:\n\n"
                                    + "adb shell settings put secure enabled_accessibility_services de.mediathek.rekorder/.ScreenOffService");
                    });
        }
        update();
    }

    private void update() {
        if (!created()) return;
        boolean on = SleepTimer.on(a);
        long left = SleepTimer.remaining(a);
        bOn.setText(on ? "AN  (OK: ausschalten)" : "AUS  (OK: einschalten)");
        boolean end = SleepTimer.endMode(a);
        boolean clock = SleepTimer.clockMode(a) && !end;
        for (int i = 0; i < durations.size(); i++) {
            int m = SleepTimer.MINUTES[i];
            boolean sel = on && !clock && !end && SleepTimer.minutes(a) == m;
            durations.get(i).setText((sel ? "✓ " : "") + (m < 60 ? m + " Min" : m / 60 + " Std"));
        }
        bEnd.setText((on && end ? "✓ " : "") + "Wenn die Wiedergabe fertig ist (Film, Folge, Aufnahme)");
        bClock.setText((on && clock ? "✓ " : "") + "Aus um " + SleepTimer.clockText(SleepTimer.clock(a)) + " Uhr …");
        boolean can = SleepTimer.canScreenOff(a);
        bScreen.setText(SleepTimer.screenOff(a)
                ? "Wiedergabe stoppen, App beenden, Bildschirm aus" + (can ? "" : " (Erlaubnis fehlt)")
                : "Nur Wiedergabe stoppen und App beenden");
        if (on && end) {
            big.setText("Aus nach der Wiedergabe");
            small.setText("Sobald der laufende (oder nächste) Film bzw. die Folge zu Ende gespielt ist. Live-TV und Radio haben kein Ende.");
            status("Off-Timer: nach der Wiedergabe");
        } else if (on && left > 0) {
            big.setText("Aus um " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMAN)
                    .format(new java.util.Date(SleepTimer.at(a))) + " Uhr");
            small.setText("noch " + SleepTimer.left(left) + (clock ? "  ·  jeden Tag" : ""));
            status("Off-Timer: noch " + SleepTimer.left(left));
        } else {
            big.setText("Off-Timer aus");
            small.setText("Laufzeit oder Uhrzeit wählen – damit wird der Off-Timer eingeschaltet.");
            status("");
        }
    }

    @Override void shown() {
        SleepTimer.listen(update);
        big.removeCallbacks(tick);
        tick.run();
    }

    @Override void hidden() {
        SleepTimer.unlisten(update);
        big.removeCallbacks(tick);
    }

    @Override void resume() { update(); }

    @Override void focus() { bOn.requestFocus(); }
}
