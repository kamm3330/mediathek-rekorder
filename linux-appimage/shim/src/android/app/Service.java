package android.app;

import android.content.*;
public abstract class Service extends Context {
    public static final int START_STICKY = 1, START_NOT_STICKY = 2, STOP_FOREGROUND_REMOVE = 1;
    public int lastId;
    public void onCreate() { }
    public int onStartCommand(Intent i, int f, int id) { return START_NOT_STICKY; }
    public void onDestroy() { }
    public android.os.IBinder onBind(Intent i) { return null; }
    public void onTaskRemoved(Intent i) { }
    public final void startForeground(int i, Notification n) { }
    public final void startForeground(int i, Notification n, int t) { }
    public final void stopForeground(int f) { }
    public final void stopForeground(boolean f) { }
    public final void stopSelf() { linux.App.stopLater(this, -1); }
    public final boolean stopSelfResult(int id) { linux.App.stopLater(this, id); return true; }
}
