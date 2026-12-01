package com.louskyfly.reveilecoledirecte.data;

import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;

/** Un train possible : théorique (fichier SNCF) ou temps réel. */
public class TrainTrip {
    public String key = "";
    public String number = "";
    public String product = "";
    /** Date au format yyyy-MM-dd ; vide pour un train manuel récurrent. */
    public String date = "";
    public String platform = "";
    /** Minutes depuis minuit. */
    public int departure = 0;
    public int arrival = 0;
    public boolean manual = false;
    public boolean cancelled = false;
    public boolean live = false;
    public int daysMask = 0b0011111;
    public int delayMinutes = 0;

    public boolean runsOn(LocalDate day) {
        if (manual || date.isEmpty()) {
            int bit = day.getDayOfWeek().getValue() - 1;
            return (daysMask & (1 << bit)) != 0;
        }
        return day.toString().equals(date);
    }

    public long departureMillis(LocalDate day) {
        return LocalDateTime.of(day, java.time.LocalTime.MIDNIGHT)
                .plusMinutes(departure)
                .atZone(ZoneId.systemDefault())
                .toInstant().toEpochMilli();
    }

    public long arrivalMillis(LocalDate day) {
        return LocalDateTime.of(day, java.time.LocalTime.MIDNIGHT)
                .plusMinutes(arrival)
                .atZone(ZoneId.systemDefault())
                .toInstant().toEpochMilli();
    }

    public String label() {
        return hhmm(departure) + " → " + hhmm(arrival);
    }

    public static String hhmm(int minutes) {
        int value = ((minutes % 1440) + 1440) % 1440;
        return String.format(Locale.FRANCE, "%02d:%02d", value / 60, value % 60);
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("key", key);
            json.put("number", number);
            json.put("product", product);
            json.put("date", date);
            json.put("platform", platform);
            json.put("departure", departure);
            json.put("arrival", arrival);
            json.put("manual", manual);
            json.put("cancelled", cancelled);
            json.put("live", live);
            json.put("daysMask", daysMask);
            json.put("delayMinutes", delayMinutes);
        } catch (Exception ignored) {
        }
        return json;
    }

    public static TrainTrip fromJson(JSONObject json) {
        TrainTrip train = new TrainTrip();
        train.key = json.optString("key", "");
        train.number = json.optString("number", "");
        train.product = json.optString("product", "");
        train.date = json.optString("date", "");
        train.platform = json.optString("platform", "");
        train.departure = json.optInt("departure", 0);
        train.arrival = json.optInt("arrival", 0);
        train.manual = json.optBoolean("manual", false);
        train.cancelled = json.optBoolean("cancelled", false);
        train.live = json.optBoolean("live", false);
        train.daysMask = json.optInt("daysMask", 0b0011111);
        train.delayMinutes = json.optInt("delayMinutes", 0);
        return train;
    }
}
