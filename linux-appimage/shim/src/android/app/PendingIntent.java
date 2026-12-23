package android.app;

import android.content.*;
public class PendingIntent implements android.os.Parcelable {
    public static final int FLAG_IMMUTABLE = 1, FLAG_UPDATE_CURRENT = 2;
    public static PendingIntent getActivity(Context c, int r, Intent i, int f) { return new PendingIntent(); }
    public static PendingIntent getService(Context c, int r, Intent i, int f) { return new PendingIntent(); }
    public static PendingIntent getBroadcast(Context c, int r, Intent i, int f) { return new PendingIntent(); }
}
