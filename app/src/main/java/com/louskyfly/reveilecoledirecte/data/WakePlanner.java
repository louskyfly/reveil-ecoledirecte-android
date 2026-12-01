package com.louskyfly.reveilecoledirecte.data;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Calcule le prochain réveil : premier cours − préparation − trajet, ou, si un train
 * est configuré, départ du train − accès à la gare − préparation − marge.
 */
public final class WakePlanner {

    private WakePlanner() {
    }

    public static WakePlan next(List<Course> courses, Settings settings, ZonedDateTime now) {
        return next(courses, new ArrayList<>(), settings, now);
    }

    public static WakePlan next(List<Course> courses, List<TrainTrip> trains,
                                Settings settings, ZonedDateTime now) {
        WakePlan plan = new WakePlan();
        if (courses == null) {
            return plan;
        }
        if (trains == null) {
            trains = new ArrayList<>();
        }
        ZoneId zone = now.getZone();
        long nowMs = now.toInstant().toEpochMilli();
        LocalDate dismissedDay = settings.dismissedAt > 0
                ? Instant.ofEpochMilli(settings.dismissedAt).atZone(zone).toLocalDate()
                : null;
        LocalTime custom = parseTime(settings.customTime);
        boolean trainConfigured = settings.trainEnabled
                && settings.trainFromUic != null && !settings.trainFromUic.isEmpty()
                && settings.trainToUic != null && !settings.trainToUic.isEmpty();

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
            if (trainConfigured) {
                int courseMinutes = minutesOfDay(first.start, zone);
                TrainTrip train = selectTrain(trains, settings, day, courseMinutes,
                        day.equals(now.toLocalDate()), nowMs);
                if (train != null) {
                    long departure = train.departureMillis(day);
                    long wake = departure - minutes(settings.stationAccessMinutes
                            + settings.prepMinutes + settings.marginMinutes);
                    if (wake > nowMs) {
                        plan.exists = true;
                        plan.alarmAt = wake;
                        plan.departureAt = departure - minutes(settings.stationAccessMinutes);
                        plan.courseStart = first.start;
                        plan.subject = first.subject;
                        plan.teacher = first.teacher;
                        plan.room = first.room;
                        plan.dayLabel = day.toString();
                        plan.withTrain = true;
                        plan.trainNumber = train.number;
                        plan.trainProduct = train.product;
                        plan.trainPlatform = train.platform;
                        plan.trainDeparture = train.departure;
                        plan.trainArrival = train.arrival;
                        plan.trainDelayMinutes = train.delayMinutes;
                        plan.trainCancelled = train.cancelled;
                        plan.trainDetail = trainDetail(train);
                        return plan;
                    }
                    continue;
                }
                plan.trainMissing = true;
            }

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

    /**
     * Choisit le train : celui imposé par l'utilisateur s'il est faisable, sinon le
     * dernier train qui arrive encore à l'heure au cours.
     */
    public static TrainTrip selectTrain(List<TrainTrip> trains, Settings settings,
                                        LocalDate day, int courseMinutes,
                                        boolean today, long nowMs) {
        TrainTrip best = null;
        TrainTrip override = null;
        boolean overrideWanted = day.toString().equals(settings.trainChoiceDate)
                && settings.trainChoiceKey != null && !settings.trainChoiceKey.isEmpty();
        for (TrainTrip train : trains) {
            if (!train.runsOn(day) || train.cancelled) {
                continue;
            }
            if (train.arrival + settings.stationToSchoolMinutes + settings.marginMinutes
                    > courseMinutes) {
                continue;
            }
            long wake = train.departureMillis(day)
                    - minutes(settings.stationAccessMinutes
                    + settings.prepMinutes + settings.marginMinutes);
            if (today && wake <= nowMs) {
                continue;
            }
            if (overrideWanted && train.key.equals(settings.trainChoiceKey)) {
                override = train;
            }
            if (best == null || train.departure > best.departure) {
                best = train;
            }
        }
        return override != null ? override : best;
    }

    private static String trainDetail(TrainTrip train) {
        String name = train.product == null || train.product.isEmpty()
                ? "Train" : train.product;
        StringBuilder detail = new StringBuilder();
        detail.append(name);
        if (train.number != null && !train.number.isEmpty()) {
            detail.append(' ').append(train.number);
        }
        detail.append(" · ").append(TrainTrip.hhmm(train.departure))
                .append(" → ").append(TrainTrip.hhmm(train.arrival));
        if (train.platform != null && !train.platform.isEmpty()) {
            detail.append(" · voie ").append(train.platform);
        }
        if (train.delayMinutes > 0) {
            detail.append(" · +").append(train.delayMinutes).append(" min");
        }
        return detail.toString();
    }

    private static int minutesOfDay(long epochMillis, ZoneId zone) {
        LocalTime time = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime();
        return time.getHour() * 60 + time.getMinute();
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
