package com.louskyfly.reveilecoledirecte.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Tâche de rafraîchissement en arrière-plan. */
public class RefreshWorker extends Worker {

    public RefreshWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            SyncManager.sync(getApplicationContext());
        } catch (Throwable ignored) {
            // Le cache et l'alarme déjà programmée restent valables.
        }
        return Result.success();
    }
}
