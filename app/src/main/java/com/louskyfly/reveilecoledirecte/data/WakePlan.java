package com.louskyfly.reveilecoledirecte.data;

/** Le prochain réveil calculé. */
public class WakePlan {
    public boolean exists = false;
    public long alarmAt = 0L;
    public long departureAt = 0L;
    public long courseStart = 0L;
    public String subject = "";
    public String teacher = "";
    public String room = "";
    public String dayLabel = "";

    public boolean withTrain = false;
    public boolean trainMissing = false;
    public String trainNumber = "";
    public String trainProduct = "";
    public String trainPlatform = "";
    public String trainDetail = "";
    /** Minutes depuis minuit. */
    public int trainDeparture = 0;
    public int trainArrival = 0;
    public int trainDelayMinutes = 0;
    public boolean trainCancelled = false;

    public static WakePlan none() {
        return new WakePlan();
    }
}
