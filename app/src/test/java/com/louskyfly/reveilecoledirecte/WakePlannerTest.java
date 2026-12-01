package com.louskyfly.reveilecoledirecte;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.louskyfly.reveilecoledirecte.data.Course;
import com.louskyfly.reveilecoledirecte.data.Settings;
import com.louskyfly.reveilecoledirecte.data.TrainTrip;
import com.louskyfly.reveilecoledirecte.data.WakePlan;
import com.louskyfly.reveilecoledirecte.data.WakePlanner;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

public class WakePlannerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 12, 2);
    private static final ZonedDateTime TUESDAY_EVENING =
            ZonedDateTime.of(2026, 12, 1, 20, 0, 0, 0, ZONE);

    private Course course(LocalDate day, int hour, int minute, int durationMinutes,
                          boolean cancelled) {
        Course course = new Course();
        course.id = day + "-" + hour + "-" + minute;
        course.subject = "Mathématiques";
        course.start = day.atTime(hour, minute).atZone(ZONE).toInstant().toEpochMilli();
        course.end = course.start + durationMinutes * 60_000L;
        course.cancelled = cancelled;
        return course;
    }

    private long at(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(ZONE).toInstant().toEpochMilli();
    }

    @Test
    public void alarmIsFirstCourseMinusPreparationTravelAndMargin() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));

        WakePlan plan = WakePlanner.next(courses, new Settings(), TUESDAY_EVENING);

        assertTrue(plan.exists);
        assertEquals(at(WEDNESDAY, 7, 10), plan.alarmAt);
        assertEquals(at(WEDNESDAY, 7, 40), plan.departureAt);
        assertEquals(at(WEDNESDAY, 8, 0), plan.courseStart);
        assertEquals("Mathématiques", plan.subject);
    }

    @Test
    public void cancelledFirstCourseIsSkipped() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, true));
        courses.add(course(WEDNESDAY, 10, 0, 60, false));

        WakePlan plan = WakePlanner.next(courses, new Settings(), TUESDAY_EVENING);

        assertEquals(at(WEDNESDAY, 9, 10), plan.alarmAt);
    }

    @Test
    public void pastAlarmMovesToNextDay() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));
        courses.add(course(WEDNESDAY.plusDays(1), 9, 0, 60, false));

        WakePlan plan = WakePlanner.next(courses, new Settings(),
                ZonedDateTime.of(2026, 12, 2, 7, 30, 0, 0, ZONE));

        assertEquals(at(WEDNESDAY.plusDays(1), 8, 10), plan.alarmAt);
    }

    @Test
    public void dismissedDayIsSkipped() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));
        courses.add(course(WEDNESDAY.plusDays(1), 9, 0, 60, false));

        Settings settings = new Settings();
        settings.dismissedAt = at(WEDNESDAY, 7, 10);

        WakePlan plan = WakePlanner.next(courses, settings,
                ZonedDateTime.of(2026, 12, 2, 7, 12, 0, 0, ZONE));

        assertEquals(at(WEDNESDAY.plusDays(1), 8, 10), plan.alarmAt);
    }

    @Test
    public void disabledDaysAreSkipped() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));

        Settings settings = new Settings();
        settings.enabledDays = 0;

        WakePlan plan = WakePlanner.next(courses, settings, TUESDAY_EVENING);

        assertFalse(plan.exists);
    }

    @Test
    public void customTimeIsUsed() {
        Settings settings = new Settings();
        settings.mode = "custom";
        settings.customTime = "06:45";

        WakePlan plan = WakePlanner.next(new ArrayList<>(), settings, TUESDAY_EVENING);

        assertTrue(plan.exists);
        assertEquals(at(WEDNESDAY, 6, 45), plan.alarmAt);
    }

    private TrainTrip train(String number, int departureHour, int departureMinute,
                            int arrivalHour, int arrivalMinute, boolean cancelled) {
        TrainTrip trip = new TrainTrip();
        trip.number = number;
        trip.product = "TER";
        trip.date = WEDNESDAY.toString();
        trip.key = number + "@" + WEDNESDAY;
        trip.departure = departureHour * 60 + departureMinute;
        trip.arrival = arrivalHour * 60 + arrivalMinute;
        trip.cancelled = cancelled;
        return trip;
    }

    private Settings trainSettings() {
        Settings settings = new Settings();
        settings.trainEnabled = true;
        settings.trainFromUic = "87686006";
        settings.trainToUic = "87751008";
        settings.stationAccessMinutes = 10;
        settings.stationToSchoolMinutes = 10;
        return settings;
    }

    @Test
    public void trainPicksTheOneThatArrivesBeforeAnEightAmCourse() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));
        List<TrainTrip> trains = new ArrayList<>();
        trains.add(train("A", 7, 10, 7, 40, false));
        trains.add(train("B", 8, 6, 8, 36, false));

        WakePlan plan = WakePlanner.next(courses, trains, trainSettings(), TUESDAY_EVENING);

        assertTrue(plan.withTrain);
        assertEquals("A", plan.trainNumber);
        assertEquals(at(WEDNESDAY, 6, 25), plan.alarmAt);
        assertEquals(at(WEDNESDAY, 7, 0), plan.departureAt);
    }

    @Test
    public void trainPicksTheLatestForANineAmCourse() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 9, 0, 60, false));
        List<TrainTrip> trains = new ArrayList<>();
        trains.add(train("A", 7, 10, 7, 40, false));
        trains.add(train("B", 8, 6, 8, 36, false));

        WakePlan plan = WakePlanner.next(courses, trains, trainSettings(), TUESDAY_EVENING);

        assertTrue(plan.withTrain);
        assertEquals("B", plan.trainNumber);
        assertEquals(at(WEDNESDAY, 7, 21), plan.alarmAt);
    }

    @Test
    public void manualTrainChoiceIsRespected() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 9, 0, 60, false));
        List<TrainTrip> trains = new ArrayList<>();
        trains.add(train("A", 7, 10, 7, 40, false));
        trains.add(train("B", 8, 6, 8, 36, false));

        Settings settings = trainSettings();
        settings.trainChoiceDate = WEDNESDAY.toString();
        settings.trainChoiceKey = "A@" + WEDNESDAY;

        WakePlan plan = WakePlanner.next(courses, trains, settings, TUESDAY_EVENING);

        assertEquals("A", plan.trainNumber);
        assertEquals(at(WEDNESDAY, 6, 25), plan.alarmAt);
    }

    @Test
    public void cancelledTrainFallsBackToCourseFormula() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));
        List<TrainTrip> trains = new ArrayList<>();
        trains.add(train("A", 7, 10, 7, 40, true));
        trains.add(train("B", 8, 6, 8, 36, false));

        WakePlan plan = WakePlanner.next(courses, trains, trainSettings(), TUESDAY_EVENING);

        assertFalse(plan.withTrain);
        assertTrue(plan.trainMissing);
        assertEquals(at(WEDNESDAY, 7, 10), plan.alarmAt);
    }

    @Test
    public void trainAlreadyGoneIsSkipped() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 9, 0, 60, false));
        List<TrainTrip> trains = new ArrayList<>();
        trains.add(train("A", 7, 10, 7, 40, false));
        trains.add(train("B", 8, 6, 8, 36, false));

        WakePlan plan = WakePlanner.next(courses, trains, trainSettings(),
                ZonedDateTime.of(2026, 12, 2, 7, 0, 0, 0, ZONE));

        assertEquals("B", plan.trainNumber);
        assertEquals(at(WEDNESDAY, 7, 21), plan.alarmAt);
    }

    @Test
    public void manualRecurringTrainIsUsed() {
        List<Course> courses = new ArrayList<>();
        courses.add(course(WEDNESDAY, 8, 0, 60, false));
        TrainTrip manual = new TrainTrip();
        manual.manual = true;
        manual.key = "manuel-1";
        manual.number = "42";
        manual.departure = 7 * 60 + 10;
        manual.arrival = 7 * 60 + 40;
        manual.daysMask = 1 << 2; // mercredi
        List<TrainTrip> trains = new ArrayList<>();
        trains.add(manual);

        WakePlan plan = WakePlanner.next(courses, trains, trainSettings(), TUESDAY_EVENING);

        assertTrue(plan.withTrain);
        assertEquals("42", plan.trainNumber);
        assertEquals(at(WEDNESDAY, 6, 25), plan.alarmAt);
    }
}
