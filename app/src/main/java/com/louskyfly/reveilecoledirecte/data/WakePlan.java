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

    public static WakePlan none() {
        return new WakePlan();
    }
}
