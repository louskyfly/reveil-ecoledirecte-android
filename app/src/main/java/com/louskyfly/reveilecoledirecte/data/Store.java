package com.louskyfly.reveilecoledirecte.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Persistance locale : réglages, cache des cours, identifiants chiffrés. */
public class Store {

    private static final String PREFS = "reveil_prefs";
    private static final String SECURE = "reveil_secure";

    private final SharedPreferences prefs;
    private final SharedPreferences secure;

    public Store(Context context) {
        Context app = context.getApplicationContext();
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        secure = openSecure(app);
    }

    private SharedPreferences openSecure(Context context) {
        try {
            MasterKey key = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            return EncryptedSharedPreferences.create(
                    context,
                    SECURE,
                    key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Throwable ignored) {
            // Certains appareils refusent le Keystore : on reste privé à l'app.
            return context.getSharedPreferences(SECURE + "_fallback", Context.MODE_PRIVATE);
        }
    }

    public Settings loadSettings() {
        Settings settings = new Settings();
        settings.prepMinutes = prefs.getInt("prep", 30);
        settings.travelMinutes = prefs.getInt("travel", 15);
        settings.marginMinutes = prefs.getInt("margin", 5);
        settings.snoozeMinutes = prefs.getInt("snooze", 5);
        settings.alarmVolume = prefs.getInt("alarmVolume", 80);
        settings.trainEnabled = prefs.getBoolean("trainEnabled", false);
        settings.trainFromUic = prefs.getString("trainFromUic", "");
        settings.trainFromName = prefs.getString("trainFromName", "");
        settings.trainToUic = prefs.getString("trainToUic", "");
        settings.trainToName = prefs.getString("trainToName", "");
        settings.stationAccessMinutes = prefs.getInt("stationAccess", 10);
        settings.stationToSchoolMinutes = prefs.getInt("stationToSchool", 10);
        settings.trainChoiceDate = prefs.getString("trainChoiceDate", "");
        settings.trainChoiceKey = prefs.getString("trainChoiceKey", "");
        settings.mode = prefs.getString("mode", "first");
        settings.customTime = prefs.getString("customTime", "07:00");
        settings.enabledDays = prefs.getInt("days", 0b0011111);
        settings.musicUri = prefs.getString("music", "");
        settings.connected = prefs.getBoolean("connected", false);
        settings.identifiant = prefs.getString("identifiant", "");
        settings.accountName = prefs.getString("accountName", "");
        settings.accountClass = prefs.getString("accountClass", "");
        settings.accountId = prefs.getLong("accountId", 0L);
        settings.needsReconnect = prefs.getBoolean("needsReconnect", false);
        settings.lastSync = prefs.getString("lastSync", "");
        settings.lastError = prefs.getString("lastError", "");
        settings.dismissedAt = prefs.getLong("dismissedAt", 0L);
        settings.snoozeUntil = prefs.getLong("snoozeUntil", 0L);
        return settings;
    }

    public void saveSettings(Settings settings) {
        prefs.edit()
                .putInt("prep", settings.prepMinutes)
                .putInt("travel", settings.travelMinutes)
                .putInt("margin", settings.marginMinutes)
                .putInt("snooze", settings.snoozeMinutes)
                .putInt("alarmVolume", settings.alarmVolume)
                .putBoolean("trainEnabled", settings.trainEnabled)
                .putString("trainFromUic", settings.trainFromUic)
                .putString("trainFromName", settings.trainFromName)
                .putString("trainToUic", settings.trainToUic)
                .putString("trainToName", settings.trainToName)
                .putInt("stationAccess", settings.stationAccessMinutes)
                .putInt("stationToSchool", settings.stationToSchoolMinutes)
                .putString("trainChoiceDate", settings.trainChoiceDate)
                .putString("trainChoiceKey", settings.trainChoiceKey)
                .putString("mode", settings.mode)
                .putString("customTime", settings.customTime)
                .putInt("days", settings.enabledDays)
                .putString("music", settings.musicUri)
                .putBoolean("connected", settings.connected)
                .putString("identifiant", settings.identifiant)
                .putString("accountName", settings.accountName)
                .putString("accountClass", settings.accountClass)
                .putLong("accountId", settings.accountId)
                .putBoolean("needsReconnect", settings.needsReconnect)
                .putString("lastSync", settings.lastSync)
                .putString("lastError", settings.lastError)
                .putLong("dismissedAt", settings.dismissedAt)
                .putLong("snoozeUntil", settings.snoozeUntil)
                .apply();
    }

    public List<Course> loadCourses() {
        String raw = prefs.getString("courses", "");
        List<Course> courses = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return courses;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) {
                    courses.add(Course.fromJson(object));
                }
            }
        } catch (Exception ignored) {
        }
        return courses;
    }

    public void saveCourses(List<Course> courses) {
        JSONArray array = new JSONArray();
        for (Course course : courses) {
            array.put(course.toJson());
        }
        prefs.edit().putString("courses", array.toString()).apply();
    }

    public String getPassword() {
        return secure.getString("password", "");
    }

    public void setPassword(String value) {
        secure.edit().putString("password", value == null ? "" : value).apply();
    }

    public String getToken() {
        return secure.getString("token", "");
    }

    public void setToken(String value) {
        secure.edit().putString("token", value == null ? "" : value).apply();
    }

    public String getFa() {
        return secure.getString("fa", "");
    }

    public void setFa(String value) {
        secure.edit().putString("fa", value == null ? "" : value).apply();
    }

    public void clearAccount() {
        secure.edit().remove("password").remove("token").remove("fa").apply();
        Settings settings = loadSettings();
        settings.connected = false;
        settings.identifiant = "";
        settings.accountName = "";
        settings.accountClass = "";
        settings.accountId = 0L;
        settings.needsReconnect = false;
        settings.lastError = "";
        saveSettings(settings);
    }

    public void setDismissedAt(long value) {
        prefs.edit().putLong("dismissedAt", value).apply();
    }

    public void setSnoozeUntil(long value) {
        prefs.edit().putLong("snoozeUntil", value).apply();
    }

    public void setLastSync(String value) {
        prefs.edit().putString("lastSync", value).apply();
    }
}
