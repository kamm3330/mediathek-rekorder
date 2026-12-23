package android.app;

/** Der Off-Timer läuft im Prozess selbst; hier ist nichts nötig. */
public class AlarmManager { public static final int RTC_WAKEUP = 0; public void setAndAllowWhileIdle(int t, long w, PendingIntent p) { } public void cancel(PendingIntent p) { } }
