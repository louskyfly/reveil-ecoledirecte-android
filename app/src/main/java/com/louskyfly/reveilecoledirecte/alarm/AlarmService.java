package com.louskyfly.reveilecoledirecte.alarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.louskyfly.reveilecoledirecte.AlarmActivity;
import com.louskyfly.reveilecoledirecte.R;
import com.louskyfly.reveilecoledirecte.data.Settings;
import com.louskyfly.reveilecoledirecte.data.Store;
import com.louskyfly.reveilecoledirecte.util.TimeFmt;

import java.util.ArrayList;
import java.util.List;

/** Service au premier plan : joue la sonnerie, vibre et affiche la notification. */
public class AlarmService extends Service {

    public static final String ACTION_START = "com.louskyfly.reveilecoledirecte.service.START";
    public static final String ACTION_STOP = "com.louskyfly.reveilecoledirecte.service.STOP";
    public static final String ACTION_SNOOZE = "com.louskyfly.reveilecoledirecte.service.SNOOZE";
    public static final String CHANNEL = "reveil_alarm";

    private static final int NOTIFICATION_ID = 1001;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private AudioManager audioManager;

    private String subject = "";
    private String room = "";
    private String detail = "";
    private long courseStart = 0L;
    private long alarmAt = 0L;
    private boolean snoozeFlag = false;
    private boolean test = false;
    private static int previousAlarmVolume = -1;

    public static void createChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL,
                context.getString(R.string.notification_channel_alarm),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.notification_channel_alarm_desc));
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        channel.setBypassDnd(true);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel(this);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_START.equals(action)) {
            readExtras(intent);
            Notification notification = buildNotification();
            startForeground(NOTIFICATION_ID, notification);
            applyAlarmVolume();
            startSound();
            startVibration();
            acquireWakeLock();
            return START_NOT_STICKY;
        }
        if (ACTION_STOP.equals(action)) {
            stopAlarm(false);
            return START_NOT_STICKY;
        }
        if (ACTION_SNOOZE.equals(action)) {
            stopAlarm(true);
            return START_NOT_STICKY;
        }
        return START_NOT_STICKY;
    }

    private void readExtras(Intent intent) {
        subject = intent.getStringExtra(AlarmScheduler.EXTRA_SUBJECT);
        room = intent.getStringExtra(AlarmScheduler.EXTRA_ROOM);
        detail = intent.getStringExtra(AlarmScheduler.EXTRA_DETAIL);
        courseStart = intent.getLongExtra(AlarmScheduler.EXTRA_COURSE_START, 0L);
        alarmAt = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_AT, 0L);
        snoozeFlag = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false);
        test = intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST, false);
        if (subject == null) {
            subject = "";
        }
        if (room == null) {
            room = "";
        }
    }

    private Notification buildNotification() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent fullIntent = new Intent(this, AlarmActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(AlarmScheduler.EXTRA_SUBJECT, subject)
                .putExtra(AlarmScheduler.EXTRA_ROOM, room)
                .putExtra(AlarmScheduler.EXTRA_COURSE_START, courseStart)
                .putExtra(AlarmScheduler.EXTRA_ALARM_AT, alarmAt)
                .putExtra(AlarmScheduler.EXTRA_DETAIL, detail == null ? "" : detail)
                .putExtra(AlarmScheduler.EXTRA_SNOOZE, snoozeFlag)
                .putExtra(AlarmScheduler.EXTRA_TEST, test);
        PendingIntent fullScreen = PendingIntent.getActivity(this, 600, fullIntent, flags);

        PendingIntent stop = PendingIntent.getService(this, 601,
                new Intent(this, AlarmService.class).setAction(ACTION_STOP), flags);
        PendingIntent snooze = PendingIntent.getService(this, 602,
                new Intent(this, AlarmService.class).setAction(ACTION_SNOOZE), flags);

        String title = test ? "Test du réveil" : "Réveil";
        if (!subject.isEmpty()) {
            title += " — " + subject;
        }
        String text;
        if (detail != null && !detail.isEmpty()) {
            text = detail;
            if (!room.isEmpty()) {
                text += " · salle " + room;
            }
            if (courseStart > 0) {
                text += " · cours " + TimeFmt.hhmm(courseStart);
            }
        } else if (courseStart > 0) {
            text = "Cours à " + TimeFmt.hhmm(courseStart)
                    + (room.isEmpty() ? "" : " · salle " + room);
        } else {
            text = "C'est l'heure de se lever.";
        }

        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis())
                .setOnlyAlertOnce(true)
                .setSound(null)
                .setFullScreenIntent(fullScreen, true)
                .setContentIntent(fullScreen)
                .addAction(0, "Arrêter", stop)
                .addAction(0, "Répéter", snooze)
                .build();
    }

    private void applyAlarmVolume() {
        AudioManager manager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (manager == null) {
            return;
        }
        Settings settings = new Store(this).loadSettings();
        int max = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        int target = Math.max(1,
                Math.round(max * Math.max(1, settings.alarmVolume) / 100f));
        if (previousAlarmVolume < 0) {
            try {
                previousAlarmVolume = manager.getStreamVolume(AudioManager.STREAM_ALARM);
            } catch (Exception ignored) {
                previousAlarmVolume = -1;
            }
        }
        try {
            manager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0);
        } catch (Exception ignored) {
        }
    }

    private void restoreAlarmVolume() {
        if (previousAlarmVolume < 0) {
            return;
        }
        AudioManager manager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (manager != null) {
            try {
                manager.setStreamVolume(AudioManager.STREAM_ALARM, previousAlarmVolume, 0);
            } catch (Exception ignored) {
            }
        }
        previousAlarmVolume = -1;
    }

    private void startSound() {
        releaseSound();
        Settings settings = new Store(this).loadSettings();
        List<Uri> candidates = new ArrayList<>();
        if (settings.musicUri != null && !settings.musicUri.isEmpty()) {
            try {
                candidates.add(Uri.parse(settings.musicUri));
            } catch (Exception ignored) {
            }
        }
        addIfNotNull(candidates, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        addIfNotNull(candidates, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
        addIfNotNull(candidates, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));

        for (Uri uri : candidates) {
            if (play(uri)) {
                if (audioManager != null) {
                    try {
                        audioManager.requestAudioFocus(null, AudioManager.STREAM_ALARM,
                                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
                    } catch (Exception ignored) {
                    }
                }
                return;
            }
        }
    }

    private static void addIfNotNull(List<Uri> list, Uri uri) {
        if (uri != null && !list.contains(uri)) {
            list.add(uri);
        }
    }

    private boolean play(Uri uri) {
        try {
            MediaPlayer mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mediaPlayer.setDataSource(this, uri);
            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();
            mediaPlayer.setVolume(1f, 1f);
            mediaPlayer.start();
            player = mediaPlayer;
            return true;
        } catch (Exception error) {
            try {
                if (player != null) {
                    player.release();
                }
            } catch (Exception ignored) {
            }
            player = null;
            return false;
        }
    }

    private void startVibration() {
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        try {
            vibrator.vibrate(VibrationEffect.createWaveform(
                    new long[]{0, 800, 500}, 0));
        } catch (Exception ignored) {
        }
    }

    private void acquireWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            return;
        }
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (power == null) {
            return;
        }
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reveil:alarm");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire(30 * 60_000L);
    }

    private void stopAlarm(boolean snoozeRequested) {
        releaseSound();
        restoreAlarmVolume();
        releaseWakeLock();
        if (!test) {
            Store store = new Store(this);
            long dismissed = alarmAt > 0 ? alarmAt : System.currentTimeMillis();
            store.setDismissedAt(dismissed);
            if (snoozeRequested) {
                Settings settings = store.loadSettings();
                long until = System.currentTimeMillis()
                        + Math.max(1, settings.snoozeMinutes) * 60_000L;
                store.setSnoozeUntil(until);
                AlarmScheduler.snooze(this, settings.snoozeMinutes,
                        subject, room, courseStart, detail, false);
            } else {
                store.setSnoozeUntil(0L);
                AlarmScheduler.rescheduleFromCache(this);
            }
        }
        stopForeground(true);
        stopSelf();
    }

    private void releaseSound() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
        if (vibrator != null) {
            try {
                vibrator.cancel();
            } catch (Exception ignored) {
            }
            vibrator = null;
        }
        if (audioManager != null) {
            try {
                audioManager.abandonAudioFocus(null);
            } catch (Exception ignored) {
            }
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {
            }
        }
        wakeLock = null;
    }

    @Override
    public void onDestroy() {
        releaseSound();
        restoreAlarmVolume();
        releaseWakeLock();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
