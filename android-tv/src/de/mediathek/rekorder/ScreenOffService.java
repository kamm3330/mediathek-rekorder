package de.mediathek.rekorder;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/**
 * Bedienungshilfe nur für den Off-Timer: „Bildschirm sperren“ (wie die Ein/Aus-Taste). Ersetzt den Geräteadministrator,
 * den Android für Apps auf externem Speicher nicht erlaubt. Liest keine Inhalte.
 */
public class ScreenOffService extends AccessibilityService {
    private static ScreenOffService running;

    @Override protected void onServiceConnected() { running = this; }

    @Override public boolean onUnbind(android.content.Intent i) {
        if (running == this) running = null;
        return super.onUnbind(i);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }

    @Override public void onInterrupt() { }

    /** In den Einstellungen eingeschaltet? */
    static boolean enabled(Context c) {
        if (Build.VERSION.SDK_INT < 28) return false;
        String l = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return l != null && l.contains(c.getPackageName() + "/");
    }

    /** Bildschirm ausschalten; false = Dienst läuft nicht. */
    static boolean lock() {
        if (running == null || Build.VERSION.SDK_INT < 28) return false;
        return running.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }
}
