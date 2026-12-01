package com.louskyfly.reveilecoledirecte;

import android.app.KeyguardManager;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.louskyfly.reveilecoledirecte.alarm.AlarmScheduler;
import com.louskyfly.reveilecoledirecte.alarm.AlarmService;
import com.louskyfly.reveilecoledirecte.data.Settings;
import com.louskyfly.reveilecoledirecte.data.Store;
import com.louskyfly.reveilecoledirecte.util.TimeFmt;

/** Écran plein écran du réveil. */
public class AlarmActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock;
    private String subject = "";
    private String room = "";
    private String detail = "";
    private long courseStart = 0L;
    private boolean test = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (clock != null) {
                clock.setText(TimeFmt.hhmm(System.currentTimeMillis()));
            }
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alarm);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (keyguard != null) {
            keyguard.requestDismissKeyguard(this, null);
        }
        setVolumeControlStream(AudioManager.STREAM_ALARM);

        Intent intent = getIntent();
        subject = intent.getStringExtra(AlarmScheduler.EXTRA_SUBJECT);
        room = intent.getStringExtra(AlarmScheduler.EXTRA_ROOM);
        detail = intent.getStringExtra(AlarmScheduler.EXTRA_DETAIL);
        courseStart = intent.getLongExtra(AlarmScheduler.EXTRA_COURSE_START, 0L);
        test = intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST, false);
        if (subject == null) {
            subject = "";
        }
        if (room == null) {
            room = "";
        }

        clock = findViewById(R.id.alarmClock);
        TextView badge = findViewById(R.id.alarmBadge);
        TextView title = findViewById(R.id.alarmTitle);
        TextView meta = findViewById(R.id.alarmMeta);
        Button stop = findViewById(R.id.stopBtn);
        Button snooze = findViewById(R.id.snoozeBtn);

        badge.setText(test ? "TEST" : "RÉVEIL");
        title.setText(test ? "Voilà à quoi ressemblera ton réveil" : "C'est l'heure !");

        StringBuilder details = new StringBuilder();
        if (detail != null && !detail.isEmpty()) {
            details.append(detail);
            if (!subject.isEmpty()) {
                details.append(" · ").append(subject);
            }
            if (courseStart > 0) {
                details.append(" à ").append(TimeFmt.hhmm(courseStart));
            }
            if (!room.isEmpty()) {
                details.append(" · salle ").append(room);
            }
        } else if (!subject.isEmpty()) {
            details.append(subject);
            if (courseStart > 0) {
                details.append(" à ").append(TimeFmt.hhmm(courseStart));
            }
            if (!room.isEmpty()) {
                details.append(" · salle ").append(room);
            }
        } else {
            details.append("Bonne journée !");
        }
        meta.setText(details.toString());

        Settings settings = new Store(this).loadSettings();
        snooze.setText("Répéter " + settings.snoozeMinutes + " min");

        stop.setOnClickListener(view -> sendAction(AlarmService.ACTION_STOP));
        snooze.setOnClickListener(view -> sendAction(AlarmService.ACTION_SNOOZE));

        handler.post(tick);
    }

    private void sendAction(String action) {
        Intent intent = new Intent(this, AlarmService.class).setAction(action);
        try {
            startService(intent);
        } catch (Exception ignored) {
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        // On ne peut pas rater le réveil en appuyant sur Retour.
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
