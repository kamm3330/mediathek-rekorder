package de.mediathek.rekorder;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Off-Timer: nach einer Laufzeit (30 Min … 4 Std) oder zu einer Uhrzeit Wiedergabe stoppen, App beenden
 * und – wenn erlaubt – den Bildschirm ausschalten (wie Ein/Aus-Taste, Fernseher geht in Bereitschaft).
 * Aufnahmen laufen weiter.
 */
final class SleepTimer {
    private SleepTimer() {}

    static final int[] MINUTES = {30, 60, 120, 180, 240};
    private static final Handler h = new Handler(Looper.getMainLooper());
    private static final List<WeakReference<Activity>> open = new ArrayList<>();
    private static final List<Runnable> listeners = new ArrayList<>();
    private static Context app;

    private static final Runnable fire = () -> { if (app != null) fire(app); };
    private static final Runnable warn = () -> {
        if (app != null && remaining(app) > 0)
            Toast.makeText(app, "Off-Timer: in 1 Minute wird ausgeschaltet", Toast.LENGTH_LONG).show();
    };

    private static SharedPreferences sp(Context c) { return Prefs.sp(c); }

    static boolean on(Context c) { return sp(c).getBoolean("sleepOn", false); }

    /** true = Uhrzeit, false = Laufzeit. */
    static boolean clockMode(Context c) { return sp(c).getBoolean("sleepClock", false); }

    static int minutes(Context c) { return sp(c).getInt("sleepMin", 60); }

    /** Uhrzeit in Minuten nach Mitternacht. */
    static int clock(Context c) { return sp(c).getInt("sleepTime", 23 * 60); }

    /** Modus „Wiedergabe fertig“: aus, sobald ein Film/eine Folge zu Ende gespielt ist. */
    static boolean endMode(Context c) { return sp(c).getBoolean("sleepEnd", false); }

    /** Off-Timer wartet auf das Ende der Wiedergabe? */
    static boolean afterPlayback(Context c) { return on(c) && endMode(c); }

    static void setEnd(Context c) {
        sp(c).edit().putBoolean("sleepEnd", true).putBoolean("sleepOn", true).apply();
        disarm(c);
    }

    /** Ende der Wiedergabe (PlayerActivity): im Modus „Wiedergabe fertig“ alles aus. */
    static void playbackEnded(Context c) {
        if (!afterPlayback(c)) return;
        sp(c).edit().putBoolean("sleepOn", false).apply();
        shutdown(c);
    }

    static boolean screenOff(Context c) { return sp(c).getBoolean("sleepScreen", true); }

    static void setScreenOff(Context c, boolean on) { sp(c).edit().putBoolean("sleepScreen", on).apply(); changed(); }

    /** Zeitpunkt (ms) oder 0. */
    static long at(Context c) { return on(c) ? sp(c).getLong("sleepAt", 0) : 0; }

    /** Verbleibende ms (0 = aus). */
    static long remaining(Context c) {
        long a = at(c);
        return a <= 0 ? 0 : Math.max(1, a - System.currentTimeMillis());
    }

    static String clockText(int min) { return String.format(Locale.GERMAN, "%02d:%02d", min / 60, min % 60); }

    static String left(long ms) {
        long m = (ms + 59_999) / 60_000;
        return m >= 60 ? String.format(Locale.GERMAN, "%d:%02d Std", m / 60, m % 60) : m + " Min";
    }

    // ------------------------------------------------------------------ Einstellen

    static void setMinutes(Context c, int min) {
        sp(c).edit().putInt("sleepMin", min).putBoolean("sleepClock", false).putBoolean("sleepEnd", false).putBoolean("sleepOn", true).apply();
        arm(c);
    }

    static void setClock(Context c, int minOfDay) {
        sp(c).edit().putInt("sleepTime", minOfDay).putBoolean("sleepClock", true).putBoolean("sleepEnd", false).putBoolean("sleepOn", true).apply();
        arm(c);
    }

    static void setOn(Context c, boolean on) {
        sp(c).edit().putBoolean("sleepOn", on).apply();
        if (on && endMode(c)) changed();
        else if (on) arm(c);
        else disarm(c);
    }

    private static void arm(Context c) {
        long at;
        if (clockMode(c)) {
            Calendar k = Calendar.getInstance();
            int m = clock(c);
            k.set(Calendar.HOUR_OF_DAY, m / 60);
            k.set(Calendar.MINUTE, m % 60);
            k.set(Calendar.SECOND, 0);
            k.set(Calendar.MILLISECOND, 0);
            if (k.getTimeInMillis() <= System.currentTimeMillis() + 30_000) k.add(Calendar.DAY_OF_MONTH, 1);
            at = k.getTimeInMillis();
        } else {
            at = System.currentTimeMillis() + minutes(c) * 60_000L;
        }
        sp(c).edit().putLong("sleepAt", at).apply();
        schedule(c);
    }

    private static void disarm(Context c) {
        sp(c).edit().putLong("sleepAt", 0).apply();
        h.removeCallbacks(fire);
        h.removeCallbacks(warn);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(alarm(c));
        changed();
    }

    /** Uhr stellen: im laufenden Prozess genau, zusätzlich über den AlarmManager (falls die App beendet wurde). */
    private static void schedule(Context c) {
        app = c.getApplicationContext();
        h.removeCallbacks(fire);
        h.removeCallbacks(warn);
        long a = at(c);
        if (a <= 0) { changed(); return; }
        long d = a - System.currentTimeMillis();
        h.postDelayed(fire, Math.max(0, d));
        if (d > 70_000) h.postDelayed(warn, d - 60_000);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a, alarm(c));
        changed();
    }

    private static PendingIntent alarm(Context c) {
        return PendingIntent.getBroadcast(c, 7, new Intent(c, Alarm.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Beim Start der App: gespeicherten Timer wieder aufnehmen (abgelaufene Laufzeit verfällt). */
    static void restore(Context c) {
        app = c.getApplicationContext();
        long a = at(c);
        if (!on(c) || endMode(c)) return;
        if (a <= 0 || a < System.currentTimeMillis() - 60_000) {
            if (clockMode(c)) arm(c); // täglich zur selben Uhrzeit
            else { sp(c).edit().putBoolean("sleepOn", false).putLong("sleepAt", 0).apply(); changed(); }
            return;
        }
        if (!h.hasCallbacks(fire)) schedule(c);
    }

    // ------------------------------------------------------------------ Auslösen

    static void fire(Context c) {
        long a = at(c);
        if (a <= 0 || a > System.currentTimeMillis() + 5_000) return; // schon erledigt oder verstellt
        h.removeCallbacks(fire);
        h.removeCallbacks(warn);
        if (clockMode(c)) arm(c); // morgen wieder
        else sp(c).edit().putBoolean("sleepOn", false).putLong("sleepAt", 0).apply();
        shutdown(c);
    }

    private static void shutdown(Context c) {
        changed();
        AudioService.stop();
        // Wiedergabe stoppen und App schließen (Aufnahmen im Hintergrund laufen weiter)
        for (WeakReference<Activity> r : new ArrayList<>(open)) {
            Activity x = r.get();
            if (x != null && !x.isFinishing()) x.finishAndRemoveTask();
        }
        if (screenOff(c)) {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            if (dpm != null && dpm.isAdminActive(admin(c))) {
                // kurz warten, bis die Wiedergabe beendet ist
                h.postDelayed(() -> { try { dpm.lockNow(); } catch (Exception ignored) { } }, 1500);
            } else {
                h.postDelayed(ScreenOffService::lock, 1500); // Bedienungshilfe (App auf externem Speicher)
            }
        }
    }

    // ------------------------------------------------------------------ Bildschirm aus (Geräteadministrator)

    static ComponentName admin(Context c) { return new ComponentName(c, Admin.class); }

    static boolean canScreenOff(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(admin(c)) || ScreenOffService.enabled(c);
    }

    static boolean adminActive(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(admin(c));
    }

    /** Liegt die App auf externem Speicher (dort ist kein Geräteadministrator erlaubt)? */
    static boolean external(Context c) {
        return !android.os.storage.StorageManager.UUID_DEFAULT.equals(c.getApplicationInfo().storageUuid);
    }

    /** Geräteadministrator abgeben (nicht gebraucht; nur ohne ihn lässt sich die App auf externen Speicher verschieben). */
    static void releaseScreenOff(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        try { if (dpm != null && dpm.isAdminActive(admin(c))) dpm.removeActiveAdmin(admin(c)); } catch (Exception ignored) { }
    }

    /** Erlaubnis „Bildschirm sperren“ anfragen; false = auf diesem Gerät nicht möglich. */
    static boolean requestScreenOff(Activity a) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            // Bedienungshilfe einschalten lassen (geht auch auf externem Speicher)
            try {
                a.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                return true;
            } catch (Exception e) {
                if (external(a)) return false;
            }
        }
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(a))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Damit der Off-Timer den Bildschirm ausschalten kann (wie die Ein/Aus-Taste).");
        try {
            a.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ Anzeige

    static void track(Activity a) {
        app = a.getApplicationContext();
        for (int i = open.size() - 1; i >= 0; i--) if (open.get(i).get() == null || open.get(i).get() == a) open.remove(i);
        open.add(new WeakReference<>(a));
    }

    static void untrack(Activity a) {
        for (int i = open.size() - 1; i >= 0; i--) if (open.get(i).get() == null || open.get(i).get() == a) open.remove(i);
    }

    static void listen(Runnable r) { if (!listeners.contains(r)) listeners.add(r); }

    static void unlisten(Runnable r) { listeners.remove(r); }

    private static void changed() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }

    /** AlarmManager: Off-Timer, auch wenn die App inzwischen beendet wurde. */
    public static class Alarm extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { fire(c); }
    }

    /** Geräteadministrator nur für „Bildschirm sperren“. */
    public static class Admin extends DeviceAdminReceiver { }
}
