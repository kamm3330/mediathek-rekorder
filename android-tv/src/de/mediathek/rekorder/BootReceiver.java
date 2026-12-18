package de.mediathek.rekorder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Setzt offene Aufnahmen nach einem Neustart fort. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) RecordService.kick(c);
    }
}
