package com.louskyfly.reveilecoledirecte;

import android.app.Application;

import com.louskyfly.reveilecoledirecte.alarm.AlarmService;
import com.louskyfly.reveilecoledirecte.sync.RefreshScheduler;

/** Initialisation : canal de notification et rafraîchissement périodique. */
public class ReveilApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AlarmService.createChannel(this);
        RefreshScheduler.ensurePeriodic(this);
    }
}
