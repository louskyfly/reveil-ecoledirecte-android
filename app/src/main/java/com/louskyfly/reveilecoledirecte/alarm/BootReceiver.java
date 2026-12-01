package com.louskyfly.reveilecoledirecte.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.louskyfly.reveilecoledirecte.sync.RefreshScheduler;

/** Reprogramme le réveil après un redémarrage ou un changement d'heure. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            RefreshScheduler.ensurePeriodic(context);
            AlarmScheduler.rescheduleFromCache(context);
            RefreshScheduler.refreshNow(context);
        }
    }
}
