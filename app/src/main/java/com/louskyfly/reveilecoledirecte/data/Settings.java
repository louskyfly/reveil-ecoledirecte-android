package com.louskyfly.reveilecoledirecte.data;

import java.time.DayOfWeek;

/** Réglages de l'application. */
public class Settings {
    public int prepMinutes = 30;
    public int travelMinutes = 15;
    public int marginMinutes = 5;
    public int snoozeMinutes = 5;
    /** Volume de l'alarme en pourcentage (0-100). */
    public int alarmVolume = 80;

    public boolean trainEnabled = false;
    public String trainFromUic = "";
    public String trainFromName = "";
    public String trainToUic = "";
    public String trainToName = "";
    public int stationAccessMinutes = 10;
    public int stationToSchoolMinutes = 10;
    public String trainChoiceDate = "";
    public String trainChoiceKey = "";

    public String mode = "first";
    public String customTime = "07:00";
    /** Bit 0 = lundi, bit 6 = dimanche. */
    public int enabledDays = 0b0011111;

    public String musicUri = "";

    public boolean connected = false;
    public String identifiant = "";
    public String accountName = "";
    public String accountClass = "";
    public long accountId = 0L;
    public boolean needsReconnect = false;
    public String lastSync = "";
    public String lastError = "";

    /** Heure du réveil déjà traité (pour ne pas le reprogrammer le même jour). */
    public long dismissedAt = 0L;
    /** Si un snooze est en cours, ne pas écraser l'alarme principale. */
    public long snoozeUntil = 0L;

    public int leadMinutes() {
        return Math.max(0, prepMinutes) + Math.max(0, travelMinutes) + Math.max(0, marginMinutes);
    }

    public boolean isEnabled(DayOfWeek day) {
        int bit = day.getValue() - 1;
        return (enabledDays & (1 << bit)) != 0;
    }

    public void setEnabled(DayOfWeek day, boolean enabled) {
        int bit = day.getValue() - 1;
        if (enabled) {
            enabledDays |= (1 << bit);
        } else {
            enabledDays &= ~(1 << bit);
        }
    }
}
