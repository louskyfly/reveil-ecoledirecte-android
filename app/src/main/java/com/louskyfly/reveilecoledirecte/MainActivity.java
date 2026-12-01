package com.louskyfly.reveilecoledirecte;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.louskyfly.reveilecoledirecte.alarm.AlarmScheduler;
import com.louskyfly.reveilecoledirecte.data.Course;
import com.louskyfly.reveilecoledirecte.data.Settings;
import com.louskyfly.reveilecoledirecte.data.Store;
import com.louskyfly.reveilecoledirecte.data.WakePlan;
import com.louskyfly.reveilecoledirecte.data.WakePlanner;
import com.louskyfly.reveilecoledirecte.ed.EcoleDirecteClient;
import com.louskyfly.reveilecoledirecte.ed.EdException;
import com.louskyfly.reveilecoledirecte.sync.RefreshScheduler;
import com.louskyfly.reveilecoledirecte.sync.SyncManager;
import com.louskyfly.reveilecoledirecte.util.TimeFmt;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_NOTIFICATIONS = 10;
    private static final int REQ_SOUND = 11;
    private static final int REQ_FILE = 12;

    private Store store;
    private Settings settings;
    private WakePlan plan = WakePlan.none();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean updating = false;
    private boolean syncing = false;
    private boolean syncRequested = false;

    private TextView alarmTime;
    private TextView alarmDay;
    private TextView alarmSub;
    private TextView countdown;
    private TextView steps;
    private TextView status;
    private TextView syncInfo;
    private TextView permStatus;
    private TextView soundName;
    private LinearLayout timeline;
    private SeekBar prepBar;
    private SeekBar travelBar;
    private SeekBar marginBar;
    private SeekBar snoozeBar;
    private SeekBar volumeBar;
    private TextView prepValue;
    private TextView travelValue;
    private TextView marginValue;
    private TextView snoozeValue;
    private TextView volumeValue;
    private final CheckBox[] dayBoxes = new CheckBox[7];

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (plan.exists) {
                long remaining = plan.alarmAt - System.currentTimeMillis();
                countdown.setText(remaining > 0
                        ? TimeFmt.countdown(remaining)
                        : "réveil passé");
            }
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        store = new Store(this);
        settings = store.loadSettings();

        bindViews();
        setupSeekBars();
        setupDays();
        setupButtons();

        renderSettings();
        renderPlanAndTimeline();
        runSync(false);
        updatePermissionUi();
        maybeRequestNotifications();
        handler.post(ticker);
    }

    private void bindViews() {
        alarmTime = findViewById(R.id.alarmTime);
        alarmDay = findViewById(R.id.alarmDay);
        alarmSub = findViewById(R.id.alarmSub);
        countdown = findViewById(R.id.countdown);
        steps = findViewById(R.id.steps);
        status = findViewById(R.id.status);
        syncInfo = findViewById(R.id.syncInfo);
        permStatus = findViewById(R.id.permStatus);
        soundName = findViewById(R.id.soundName);
        timeline = findViewById(R.id.timeline);
        prepBar = findViewById(R.id.prepBar);
        travelBar = findViewById(R.id.travelBar);
        marginBar = findViewById(R.id.marginBar);
        snoozeBar = findViewById(R.id.snoozeBar);
        volumeBar = findViewById(R.id.volumeBar);
        prepValue = findViewById(R.id.prepValue);
        travelValue = findViewById(R.id.travelValue);
        marginValue = findViewById(R.id.marginValue);
        snoozeValue = findViewById(R.id.snoozeValue);
        volumeValue = findViewById(R.id.volumeValue);
        dayBoxes[0] = findViewById(R.id.day0);
        dayBoxes[1] = findViewById(R.id.day1);
        dayBoxes[2] = findViewById(R.id.day2);
        dayBoxes[3] = findViewById(R.id.day3);
        dayBoxes[4] = findViewById(R.id.day4);
        dayBoxes[5] = findViewById(R.id.day5);
        dayBoxes[6] = findViewById(R.id.day6);
    }

    private void setupSeekBars() {
        bindSeek(prepBar, prepValue, value -> settings.prepMinutes = value);
        bindSeek(travelBar, travelValue, value -> settings.travelMinutes = value);
        bindSeek(marginBar, marginValue, value -> settings.marginMinutes = value);
        bindSeek(snoozeBar, snoozeValue, value -> settings.snoozeMinutes = value);

        volumeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                volumeValue.setText(progress + " %");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                settings.alarmVolume = Math.max(1, seekBar.getProgress());
                store.saveSettings(settings);
                applyAlarmVolume();
                toast("Volume de l'alarme : " + settings.alarmVolume + " %");
            }
        });
    }

    private void applyAlarmVolume() {
        AudioManager manager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (manager == null) {
            return;
        }
        int max = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        int level = Math.max(1, Math.round(max * Math.max(1, settings.alarmVolume) / 100f));
        try {
            manager.setStreamVolume(AudioManager.STREAM_ALARM, level, 0);
        } catch (Exception ignored) {
        }
    }

    private interface IntSetter {
        void set(int value);
    }

    private void bindSeek(SeekBar bar, TextView label, IntSetter setter) {
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                label.setText(TimeFmt.minutes(progress));
                if (fromUser) {
                    setter.set(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveAndReschedule();
            }
        });
    }

    private void setupDays() {
        for (int i = 0; i < 7; i++) {
            final DayOfWeek day = DayOfWeek.of(i + 1);
            dayBoxes[i].setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updating) {
                    return;
                }
                settings.setEnabled(day, isChecked);
                saveAndReschedule();
            });
        }
    }

    private void setupButtons() {
        findViewById(R.id.testBtn).setOnClickListener(view -> {
            AlarmScheduler.test(this);
            toast("L'alarme de test sonnera dans 10 secondes. Verrouille l'écran pour vérifier.");
        });
        findViewById(R.id.refreshBtn).setOnClickListener(view -> runSync(true));
        findViewById(R.id.connectBtn).setOnClickListener(view -> showLoginDialog());
        findViewById(R.id.soundBtn).setOnClickListener(view -> pickSound());

        findViewById(R.id.notifBtn).setOnClickListener(view -> {
            if (Build.VERSION.SDK_INT >= 33
                    && ContextCompat.checkSelfPermission(this,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
            } else {
                openNotificationSettings();
            }
        });
        findViewById(R.id.exactBtn).setOnClickListener(view -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager manager = (AlarmManager) getSystemService(ALARM_SERVICE);
                if (manager != null && !manager.canScheduleExactAlarms()) {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName())));
                    } catch (ActivityNotFoundException ignored) {
                        toast("Autorise « Alarmes et rappels » dans les réglages.");
                    }
                } else {
                    toast("Alarme exacte déjà autorisée.");
                }
            }
        });
        findViewById(R.id.fullscreenBtn).setOnClickListener(view -> {
            if (Build.VERSION.SDK_INT >= 34) {
                NotificationManager manager =
                        (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (manager != null && !manager.canUseFullScreenIntent()) {
                    try {
                        startActivity(new Intent(
                                android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + getPackageName())));
                    } catch (ActivityNotFoundException ignored) {
                        toast("Ouvre les réglages de l'application.");
                    }
                } else {
                    toast("Plein écran déjà autorisé.");
                }
            }
        });
        findViewById(R.id.batteryBtn).setOnClickListener(view -> {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power != null && !power.isIgnoringBatteryOptimizations(getPackageName())) {
                try {
                    startActivity(new Intent(
                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName())));
                } catch (ActivityNotFoundException ignored) {
                    toast("Désactive l'optimisation dans les réglages de la batterie.");
                }
            } else {
                toast("Optimisation de batterie déjà désactivée.");
            }
        });
    }

    private void renderSettings() {
        updating = true;
        prepBar.setProgress(settings.prepMinutes);
        travelBar.setProgress(settings.travelMinutes);
        marginBar.setProgress(settings.marginMinutes);
        snoozeBar.setProgress(settings.snoozeMinutes);
        prepValue.setText(TimeFmt.minutes(settings.prepMinutes));
        travelValue.setText(TimeFmt.minutes(settings.travelMinutes));
        marginValue.setText(TimeFmt.minutes(settings.marginMinutes));
        snoozeValue.setText(TimeFmt.minutes(settings.snoozeMinutes));
        volumeBar.setProgress(Math.max(1, settings.alarmVolume));
        volumeValue.setText(Math.max(1, settings.alarmVolume) + " %");
        for (int i = 0; i < 7; i++) {
            dayBoxes[i].setChecked(settings.isEnabled(DayOfWeek.of(i + 1)));
        }
        updating = false;

        soundName.setText(ringtoneLabel(settings.musicUri));
        syncInfo.setText(settings.lastSync.isEmpty() ? "" : "synchro " + settings.lastSync);

        if (!settings.connected) {
            status.setText("Mode démo — touche « Compte » pour connecter EcoleDirecte.");
            status.setTextColor(ContextCompat.getColor(this, R.color.muted));
        } else if (settings.needsReconnect) {
            status.setText("Connexion EcoleDirecte à renouveler — touche « Compte ».");
            status.setTextColor(ContextCompat.getColor(this, R.color.red));
        } else if (!settings.lastError.isEmpty()) {
            String error = settings.lastError;
            if (error.length() > 110) {
                error = error.substring(0, 110) + "…";
            }
            status.setText("Hors ligne : emploi du temps en cache. " + error);
            status.setTextColor(ContextCompat.getColor(this, R.color.amber));
        } else {
            String who = settings.accountName;
            if (settings.accountClass != null && !settings.accountClass.isEmpty()) {
                who += " (" + settings.accountClass + ")";
            }
            status.setText("Connecté : " + who + " · dernière synchro "
                    + (settings.lastSync.isEmpty() ? "—" : settings.lastSync));
            status.setTextColor(ContextCompat.getColor(this, R.color.green));
        }
    }

    private void renderPlanAndTimeline() {
        List<Course> courses = store.loadCourses();
        plan = WakePlanner.next(courses, settings, ZonedDateTime.now());

        if (!plan.exists) {
            alarmTime.setText("--:--");
            alarmDay.setText("Aucun réveil");
            alarmSub.setText("Aucun cours à venir : vérifie ta connexion ou tes jours de réveil.");
            countdown.setText("");
            steps.setText("");
        } else {
            alarmTime.setText(TimeFmt.hhmm(plan.alarmAt));
            alarmDay.setText(TimeFmt.dayLabel(plan.alarmAt));
            if (!plan.subject.isEmpty()) {
                StringBuilder sub = new StringBuilder(plan.subject);
                sub.append(" à ").append(TimeFmt.hhmm(plan.courseStart));
                if (!plan.teacher.isEmpty()) {
                    sub.append(" · ").append(plan.teacher);
                }
                if (!plan.room.isEmpty()) {
                    sub.append(" · salle ").append(plan.room);
                }
                alarmSub.setText(sub.toString());
                StringBuilder stepsText = new StringBuilder();
                stepsText.append("Réveil ").append(TimeFmt.hhmm(plan.alarmAt));
                if (plan.departureAt > 0) {
                    stepsText.append("  ·  Départ ").append(TimeFmt.hhmm(plan.departureAt));
                }
                if (plan.courseStart > 0) {
                    stepsText.append("  ·  Cours ").append(TimeFmt.hhmm(plan.courseStart));
                }
                steps.setText(stepsText.toString());
            } else {
                alarmSub.setText("Réveil à heure fixe.");
                steps.setText("Réveil " + TimeFmt.hhmm(plan.alarmAt));
            }
            long remaining = plan.alarmAt - System.currentTimeMillis();
            countdown.setText(remaining > 0 ? TimeFmt.countdown(remaining) : "réveil passé");
        }

        renderTimeline(courses);
    }

    private void renderTimeline(List<Course> courses) {
        timeline.removeAllViews();
        long now = System.currentTimeMillis();
        Map<LocalDate, List<Course>> byDay = new LinkedHashMap<>();
        for (Course course : courses) {
            if (course.end <= now) {
                continue;
            }
            LocalDate day = Instant.ofEpochMilli(course.start)
                    .atZone(ZoneId.systemDefault()).toLocalDate();
            byDay.computeIfAbsent(day, key -> new ArrayList<>()).add(course);
        }
        if (byDay.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Aucun cours enregistré. Lance une actualisation.");
            empty.setTextColor(ContextCompat.getColor(this, R.color.faint));
            empty.setTextSize(12f);
            empty.setPadding(0, dp(14), 0, dp(6));
            timeline.addView(empty);
            return;
        }

        int daysShown = 0;
        for (Map.Entry<LocalDate, List<Course>> entry : byDay.entrySet()) {
            if (daysShown >= 3) {
                break;
            }
            daysShown++;
            List<Course> dayCourses = entry.getValue();
            dayCourses.sort((a, b) -> Long.compare(a.start, b.start));

            TextView header = new TextView(this);
            header.setText(TimeFmt.dayLabel(dayCourses.get(0).start).toUpperCase(Locale.FRANCE));
            header.setTextSize(10f);
            header.setTextColor(ContextCompat.getColor(this, R.color.faint));
            header.setPadding(0, dp(12), 0, dp(2));
            timeline.addView(header);

            for (Course course : dayCourses) {
                timeline.addView(courseRow(course));
            }
        }
    }

    private View courseRow(Course course) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView time = new TextView(this);
        time.setText(TimeFmt.hhmm(course.start) + "\n" + TimeFmt.hhmm(course.end));
        time.setTextSize(10.5f);
        time.setTextColor(ContextCompat.getColor(this, R.color.muted));
        time.setWidth(dp(48));
        row.addView(time);

        View stripe = new View(this);
        LinearLayout.LayoutParams stripeParams =
                new LinearLayout.LayoutParams(dp(3), dp(30));
        stripeParams.setMargins(dp(8), 0, dp(10), 0);
        stripe.setLayoutParams(stripeParams);
        stripe.setBackgroundColor(courseColor(course));
        row.addView(stripe);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView subject = new TextView(this);
        subject.setText(course.cancelled ? course.subject + "  (annulé)" : course.subject);
        subject.setTextColor(ContextCompat.getColor(this, R.color.fg));
        subject.setTextSize(13.5f);
        subject.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        body.addView(subject);

        StringBuilder meta = new StringBuilder();
        if (!course.teacher.isEmpty()) {
            meta.append(course.teacher);
        }
        if (!course.room.isEmpty()) {
            if (meta.length() > 0) {
                meta.append(" · ");
            }
            meta.append("salle ").append(course.room);
        }
        TextView metaView = new TextView(this);
        metaView.setText(meta.toString());
        metaView.setTextColor(ContextCompat.getColor(this, R.color.muted));
        metaView.setTextSize(10.5f);
        body.addView(metaView);

        row.addView(body);
        if (course.cancelled) {
            row.setAlpha(0.5f);
        }
        return row;
    }

    private int courseColor(Course course) {
        try {
            if (course.color != null && !course.color.isEmpty()) {
                return Color.parseColor(course.color);
            }
        } catch (IllegalArgumentException ignored) {
        }
        int[] palette = {0xFF6366F1, 0xFFF59E0B, 0xFF0EA5E9, 0xFF22C55E,
                0xFFEF4444, 0xFF8B5CF6, 0xFFEC4899, 0xFF14B8A6};
        int hash = Math.abs(course.subject.hashCode());
        return palette[hash % palette.length];
    }

    private void saveAndReschedule() {
        store.saveSettings(settings);
        renderPlanAndTimeline();
        if (settings.snoozeUntil <= System.currentTimeMillis()) {
            AlarmScheduler.schedule(this, plan);
        }
    }

    private void runSync(boolean manual) {
        if (syncing) {
            syncRequested = true;
            if (manual) {
                toast("Synchronisation déjà en cours…");
            }
            return;
        }
        syncing = true;
        if (manual) {
            status.setText("Synchronisation…");
            status.setTextColor(ContextCompat.getColor(this, R.color.muted));
        }
        executor.execute(() -> {
            final SyncManager.Result result = SyncManager.sync(this);
            runOnUiThread(() -> {
                syncing = false;
                settings = store.loadSettings();
                renderSettings();
                renderPlanAndTimeline();
                updatePermissionUi();
                if (manual) {
                    toast(result.error == null || result.error.isEmpty()
                            ? "Emploi du temps à jour."
                            : result.error);
                }
                if (syncRequested) {
                    syncRequested = false;
                    runSync(false);
                }
            });
        });
    }

    private String ringtoneLabel(String uriString) {
        if (uriString == null || uriString.isEmpty()) {
            return "Sonnerie par défaut (alarme)";
        }
        Uri uri = Uri.parse(uriString);
        try {
            android.media.Ringtone ringtone = RingtoneManager.getRingtone(this, uri);
            if (ringtone != null) {
                String title = ringtone.getTitle(this);
                if (title != null && !title.isEmpty()) {
                    return title;
                }
            }
        } catch (Exception ignored) {
        }
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Exception ignored) {
        }
        return "Sonnerie choisie";
    }

    private void pickSound() {
        String[] options = {"Sonnerie système", "Fichier audio (MP3…)"};
        new AlertDialog.Builder(this)
                .setTitle("Sonnerie")
                .setMessage("Spotify : les morceaux sont protégés (DRM) et ne peuvent pas "
                        + "servir de sonnerie. Télécharge un fichier audio que tu possèdes, "
                        + "puis choisis « Fichier audio ».")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        pickSystemSound();
                    } else {
                        pickAudioFile();
                    }
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void pickSystemSound() {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (settings.musicUri != null && !settings.musicUri.isEmpty()
                && settings.musicUri.startsWith("content://media/")) {
            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    Uri.parse(settings.musicUri));
        }
        try {
            startActivityForResult(intent, REQ_SOUND);
        } catch (ActivityNotFoundException ignored) {
            toast("Aucun sélecteur de sonnerie sur cet appareil.");
        }
    }

    private void pickAudioFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_FILE);
        } catch (ActivityNotFoundException ignored) {
            toast("Aucun gestionnaire de fichiers audio sur cet appareil.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SOUND && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            settings.musicUri = uri == null ? "" : uri.toString();
            store.saveSettings(settings);
            renderSettings();
        }
        if (requestCode == REQ_FILE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
                settings.musicUri = uri.toString();
                store.saveSettings(settings);
                renderSettings();
                toast("Sonnerie personnalisée enregistrée.");
            }
        }
    }

    private void showLoginDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_login, null);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new ColorDrawable(Color.parseColor("#141821")));
        }

        EditText idInput = view.findViewById(R.id.loginId);
        EditText passInput = view.findViewById(R.id.loginPass);
        Button loginButton = view.findViewById(R.id.loginBtn);
        Button logoutButton = view.findViewById(R.id.logoutBtn);
        TextView message = view.findViewById(R.id.loginMsg);
        LinearLayout twoFactor = view.findViewById(R.id.twoFactorBox);

        idInput.setText(settings.identifiant);
        if (settings.connected) {
            logoutButton.setVisibility(View.VISIBLE);
            message.setText("Connecté" + (settings.accountName.isEmpty()
                    ? "" : " : " + settings.accountName));
        }

        final EcoleDirecteClient[] clientRef = new EcoleDirecteClient[1];

        loginButton.setOnClickListener(view1 -> {
            String identifiant = idInput.getText().toString().trim();
            String password = passInput.getText().toString();
            if (identifiant.isEmpty() || password.isEmpty()) {
                message.setText("Renseigne l'identifiant et le mot de passe.");
                message.setTextColor(ContextCompat.getColor(this, R.color.red));
                return;
            }
            loginButton.setEnabled(false);
            message.setTextColor(ContextCompat.getColor(this, R.color.muted));
            message.setText("Connexion à EcoleDirecte…");
            executor.execute(() -> {
                try {
                    EcoleDirecteClient client = new EcoleDirecteClient();
                    clientRef[0] = client;
                    EcoleDirecteClient.Outcome outcome =
                            client.login(identifiant, password, store.getFa());
                    runOnUiThread(() -> {
                        if (outcome.twoFactor) {
                            renderTwoFactor(twoFactor, message, loginButton, client,
                                    identifiant, password, outcome.challenge, dialog);
                        } else if (outcome.ok) {
                            onLoginSuccess(outcome, identifiant, password, dialog);
                        } else {
                            loginButton.setEnabled(true);
                            message.setTextColor(ContextCompat.getColor(this, R.color.red));
                            message.setText("Connexion impossible.");
                        }
                    });
                } catch (EdException error) {
                    runOnUiThread(() -> {
                        loginButton.setEnabled(true);
                        message.setTextColor(ContextCompat.getColor(this, R.color.red));
                        message.setText(loginErrorMessage(error));
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        loginButton.setEnabled(true);
                        message.setTextColor(ContextCompat.getColor(this, R.color.red));
                        message.setText("Erreur : " + error.getMessage());
                    });
                }
            });
        });

        logoutButton.setOnClickListener(view12 -> {
            store.clearAccount();
            settings = store.loadSettings();
            dialog.dismiss();
            renderSettings();
            renderPlanAndTimeline();
            runSync(false);
            toast("Déconnecté. Mode démo activé.");
        });

        dialog.show();
    }

    private void renderTwoFactor(LinearLayout container, TextView message, Button loginButton,
                                 EcoleDirecteClient client, String identifiant, String password,
                                 EcoleDirecteClient.Challenge challenge, AlertDialog dialog) {
        container.removeAllViews();
        container.setVisibility(View.VISIBLE);
        loginButton.setEnabled(true);

        TextView question = new TextView(this);
        question.setText(challenge.question);
        question.setTextColor(ContextCompat.getColor(this, R.color.fg));
        question.setTextSize(14f);
        question.setPadding(0, dp(6), 0, dp(8));
        container.addView(question);

        RadioGroup group = new RadioGroup(this);
        for (String proposition : challenge.propositions) {
            RadioButton button = new RadioButton(this);
            button.setText(proposition);
            button.setTextColor(ContextCompat.getColor(this, R.color.fg));
            group.addView(button);
        }
        container.addView(group);

        Button validate = new Button(this);
        validate.setText("Valider la réponse");
        validate.setBackgroundResource(R.drawable.bg_button_primary);
        validate.setTextColor(ContextCompat.getColor(this, R.color.amber_dark));
        container.addView(validate);

        message.setTextColor(ContextCompat.getColor(this, R.color.muted));
        message.setText("Question de sécurité EcoleDirecte.");

        validate.setOnClickListener(view -> {
            int checked = group.getCheckedRadioButtonId();
            if (checked == -1) {
                toast("Choisis une réponse.");
                return;
            }
            String answer = ((RadioButton) group.findViewById(checked)).getText().toString();
            validate.setEnabled(false);
            message.setText("Vérification…");
            executor.execute(() -> {
                try {
                    EcoleDirecteClient.Outcome outcome =
                            client.completeTwoFactor(identifiant, password, answer, store.getFa());
                    runOnUiThread(() -> {
                        if (outcome.twoFactor) {
                            renderTwoFactor(container, message, loginButton, client,
                                    identifiant, password, outcome.challenge, dialog);
                        } else if (outcome.ok) {
                            onLoginSuccess(outcome, identifiant, password, dialog);
                        } else {
                            validate.setEnabled(true);
                            message.setTextColor(ContextCompat.getColor(this, R.color.red));
                            message.setText("Réponse refusée.");
                        }
                    });
                } catch (EdException error) {
                    runOnUiThread(() -> {
                        validate.setEnabled(true);
                        message.setTextColor(ContextCompat.getColor(this, R.color.red));
                        message.setText(loginErrorMessage(error));
                    });
                }
            });
        });
    }

    private void onLoginSuccess(EcoleDirecteClient.Outcome outcome, String identifiant,
                                String password, AlertDialog dialog) {
        store.setPassword(password);
        if (!outcome.token.isEmpty()) {
            store.setToken(outcome.token);
        }
        if (outcome.faJson != null && !outcome.faJson.isEmpty()) {
            store.setFa(outcome.faJson);
        }
        settings.connected = true;
        settings.identifiant = identifiant;
        settings.needsReconnect = false;
        settings.lastError = "";
        if (outcome.account != null) {
            settings.accountId = outcome.account.id;
            settings.accountName = outcome.account.name;
            settings.accountClass = outcome.account.classe;
        }
        store.saveSettings(settings);
        dialog.dismiss();
        toast("Connecté à EcoleDirecte.");
        runSync(false);
    }

    private String loginErrorMessage(EdException error) {
        String base = error.getMessage() == null ? "Connexion impossible." : error.getMessage();
        if (error.code == 505) {
            return base + "\n\nVérifie l'identifiant exact (parfois l'adresse e-mail) et "
                    + "connecte-toi d'abord sur ecole directe.com pour valider un captcha.";
        }
        if (error.code == 250) {
            return base;
        }
        return base;
    }

    private void updatePermissionUi() {
        StringBuilder text = new StringBuilder();
        boolean notifications = true;
        boolean exact = true;
        boolean fullScreen = true;
        boolean battery = true;

        if (Build.VERSION.SDK_INT >= 33) {
            notifications = ContextCompat.checkSelfPermission(this,
                    Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager manager = (AlarmManager) getSystemService(ALARM_SERVICE);
            exact = manager == null || manager.canScheduleExactAlarms();
        }
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager manager =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            fullScreen = manager == null || manager.canUseFullScreenIntent();
        }
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        battery = power == null || power.isIgnoringBatteryOptimizations(getPackageName());

        if (!notifications) {
            text.append("• Notifications à autoriser\n");
        }
        if (!exact) {
            text.append("• Alarmes exactes à autoriser\n");
        }
        if (!fullScreen) {
            text.append("• Plein écran à autoriser\n");
        }
        if (!battery) {
            text.append("• Optimisation de batterie à désactiver\n");
        }
        if (text.length() == 0) {
            text.append("Tout est prêt : le réveil peut sonner même écran verrouillé.");
        }
        permStatus.setText(text.toString().trim());
    }

    private void maybeRequestNotifications() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    private void openNotificationSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } catch (ActivityNotFoundException ignored) {
            toast("Ouvre les réglages de l'application.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updatePermissionUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionUi();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }
}

