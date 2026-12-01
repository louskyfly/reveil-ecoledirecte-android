package com.louskyfly.reveilecoledirecte.data;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Calcule le prochain réveil : premier cours − préparation − trajet − marge. */
public final class WakePlanner {

    private WakePlanner() {
    }

    public static WakePlan next(List<Course> courses, Settings settings, ZonedDateTime now) {
        WakePlan plan = new WakePlan();
        if (courses == null) {
            return plan;
        }
        ZoneId zone = now.getZone();
        long nowMs = now.toInstant().toEpochMilli();
        LocalDate dismissedDay = settings.dismissedAt > 0
                ? Instant.ofEpochMilli(settings.dismissedAt).atZone(zone).toLocalDate()
                : null;
        LocalTime custom = parseTime(settings.customTime);

        for (int offset = 0; offset < 15; offset++) {
            LocalDate day = now.toLocalDate().plusDays(offset);
            if (!settings.isEnabled(day.getDayOfWeek())) {
                continue;
            }
            if (dismissedDay != null && dismissedDay.equals(day)) {
                continue;
            }

            List<Course> dayCourses = new ArrayList<>();
            for (Course course : courses) {
                if (course.cancelled) {
                    continue;
                }
                LocalDate courseDay = Instant.ofEpochMilli(course.start)
                        .atZone(zone).toLocalDate();
                if (courseDay.equals(day) && course.end > nowMs) {
                    dayCourses.add(course);
                }
            }
            dayCourses.sort(Comparator.comparingLong(c -> c.start));

            if ("custom".equals(settings.mode)) {
                ZonedDateTime candidate = ZonedDateTime.of(day, custom, zone);
                if (!candidate.isAfter(now)) {
                    continue;
                }
                plan.exists = true;
                plan.alarmAt = candidate.toInstant().toEpochMilli();
                plan.dayLabel = day.toString();
                if (!dayCourses.isEmpty()) {
                    Course first = dayCourses.get(0);
                    plan.courseStart = first.start;
                    plan.departureAt = first.start
                            - minutes(settings.travelMinutes + settings.marginMinutes);
                    plan.subject = first.subject;
                    plan.teacher = first.teacher;
                    plan.room = first.room;
                }
                return plan;
            }

            if (dayCourses.isEmpty()) {
                continue;
            }
            Course first = dayCourses.get(0);
            long candidate = first.start - minutes(settings.leadMinutes());
            if (candidate <= nowMs) {
                continue;
            }
            plan.exists = true;
            plan.alarmAt = candidate;
            plan.courseStart = first.start;
            plan.departureAt = first.start
                    - minutes(settings.travelMinutes + settings.marginMinutes);
            plan.subject = first.subject;
            plan.teacher = first.teacher;
            plan.room = first.room;
            plan.dayLabel = day.toString();
            return plan;
        }
        return plan;
    }

    public static LocalTime parseTime(String value) {
        try {
            return LocalTime.parse(value);
        } catch (Exception ignored) {
            return LocalTime.of(7, 0);
        }
    }

    private static long minutes(int minutes) {
        return Math.max(0, minutes) * 60_000L;
    }
}
