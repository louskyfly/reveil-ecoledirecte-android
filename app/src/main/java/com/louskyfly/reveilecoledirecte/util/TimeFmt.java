package com.louskyfly.reveilecoledirecte.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formats d'affichage. */
public final class TimeFmt {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);
    private static final String[] DAYS = {
            "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche"
    };

    private TimeFmt() {
    }

    public static String hhmm(long epochMillis) {
        if (epochMillis <= 0) {
            return "—";
        }
        return HOUR.format(Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault()).toLocalTime());
    }

    public static String dayLabel(long epochMillis) {
        if (epochMillis <= 0) {
            return "Aucun réveil";
        }
        ZoneId zone = ZoneId.systemDefault();
        LocalDate day = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate();
        LocalDate today = LocalDate.now();
        long diff = day.toEpochDay() - today.toEpochDay();
        if (diff == 0) {
            return "Aujourd'hui";
        }
        if (diff == 1) {
            return "Demain";
        }
        String name = DAYS[day.getDayOfWeek().getValue() - 1];
        return name.substring(0, 1).toUpperCase(Locale.FRANCE) + name.substring(1)
                + " " + day.getDayOfMonth() + "/" + day.getMonthValue();
    }

    public static String countdown(long millis) {
        if (millis <= 0) {
            return "maintenant";
        }
        long seconds = millis / 1000;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) {
            return "dans " + days + " j " + hours + " h";
        }
        if (hours > 0) {
            return "dans " + hours + " h " + String.format(Locale.FRANCE, "%02d", minutes) + " min";
        }
        if (minutes > 0) {
            return "dans " + minutes + " min";
        }
        return "dans " + seconds + " s";
    }

    public static String minutes(int value) {
        if (value < 60) {
            return value + " min";
        }
        int hours = value / 60;
        int rest = value % 60;
        return rest == 0 ? hours + " h" : hours + " h " + String.format(Locale.FRANCE, "%02d", rest);
    }
}
