package com.louskyfly.reveilecoledirecte.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.louskyfly.reveilecoledirecte.MainActivity;
import com.louskyfly.reveilecoledirecte.data.Settings;
import com.louskyfly.reveilecoledirecte.data.Store;
import com.louskyfly.reveilecoledirecte.data.WakePlan;
import com.louskyfly.reveilecoledirecte.data.WakePlanner;

import java.time.ZonedDateTime;

/** Programme l'alarme système exacte. */
public final class AlarmScheduler {

    public static final String ACTION_ALARM = "com.louskyfly.reveilecoledirecte.action.ALARM";
    public static final String EXTRA_SUBJECT = "subject";
    public static final String EXTRA_ROOM = "room";
    public static final String EXTRA_COURSE_START = "courseStart";
    public static final String EXTRA_ALARM_AT = "alarmAt";
    public static final String EXTRA_SNOOZE = "snooze";
    public static final String EXTRA_TEST = "test";
    public static final String EXTRA_DETAIL = "detail";

    private static final int MAIN_REQUEST = 4242;
    private static final int SNOOZE_REQUEST = 4243;
    private static final int TEST_REQUEST = 4244;

    private AlarmScheduler() {
    }

    public static void schedule(Context context, WakePlan plan) {
        if (plan == null || !plan.exists) {
            cancel(context);
            return;
        }
        scheduleAt(context, MAIN_REQUEST, plan.alarmAt, plan.subject, plan.room,
                plan.courseStart, plan.trainDetail, false, false);
    }

    public static void test(Context context) {
        scheduleAt(context, TEST_REQUEST, System.currentTimeMillis() + 10_000L,
                "Test", "", 0L, "", false, true);
    }

    public static void snooze(Context context, int minutes, String subject, String room,
                              long courseStart, String detail, boolean test) {
        scheduleAt(context, SNOOZE_REQUEST,
                System.currentTimeMillis() + Math.max(1, minutes) * 60_000L,
                subject, room, courseStart, detail, true, test);
    }

    public static void scheduleAt(Context context, int requestCode, long at, String subject,
                                  String room, long courseStart, String detail,
                                  boolean snooze, boolean test) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) {
            return;
        }
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(ACTION_ALARM)
                .putExtra(EXTRA_SUBJECT, subject == null ? "" : subject)
                .putExtra(EXTRA_ROOM, room == null ? "" : room)
                .putExtra(EXTRA_COURSE_START, courseStart)
                .putExtra(EXTRA_ALARM_AT, at)
                .putExtra(EXTRA_DETAIL, detail == null ? "" : detail)
                .putExtra(EXTRA_SNOOZE, snooze)
                .putExtra(EXTRA_TEST, test);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent operation = PendingIntent.getBroadcast(context, requestCode, intent, flags);

        Intent showIntent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent show = PendingIntent.getActivity(
                context, 500 + requestCode, showIntent, flags);

        boolean exact = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exact = manager.canScheduleExactAlarms();
        }
        try {
            if (exact) {
                manager.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), operation);
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation);
            }
        } catch (SecurityException ignored) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation);
        }
    }

    public static void cancel(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) {
            return;
        }
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(ACTION_ALARM);
        PendingIntent operation = PendingIntent.getBroadcast(
                context, MAIN_REQUEST, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.cancel(operation);
        operation.cancel();
    }

    public static void rescheduleFromCache(Context context) {
        Store store = new Store(context);
        Settings settings = store.loadSettings();
        if (settings.snoozeUntil > System.currentTimeMillis()) {
            return;
        }
        WakePlan plan = WakePlanner.next(store.loadCourses(), settings, ZonedDateTime.now());
        schedule(context, plan);
    }
}
