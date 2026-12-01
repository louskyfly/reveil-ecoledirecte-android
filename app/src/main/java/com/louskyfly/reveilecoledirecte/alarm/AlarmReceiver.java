package com.louskyfly.reveilecoledirecte.alarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

/** Reçoit l'alarme exacte et lance le service + l'écran de réveil. */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !AlarmScheduler.ACTION_ALARM.equals(intent.getAction())) {
            return;
        }
        Intent service = new Intent(context, AlarmService.class)
                .setAction(AlarmService.ACTION_START);
        service.putExtras(intent);
        try {
            ContextCompat.startForegroundService(context, service);
        } catch (Exception ignored) {
        }

        Intent activity = new Intent(context, com.louskyfly.reveilecoledirecte.AlarmActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtras(intent);
        try {
            context.startActivity(activity);
        } catch (Exception ignored) {
            // Android peut refuser : la notification plein écran prend le relais.
        }
    }
}
