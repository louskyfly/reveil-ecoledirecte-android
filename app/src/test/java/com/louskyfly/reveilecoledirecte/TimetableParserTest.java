package com.louskyfly.reveilecoledirecte;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.louskyfly.reveilecoledirecte.data.Course;
import com.louskyfly.reveilecoledirecte.ed.TimetableParser;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

public class TimetableParserTest {

    @Test
    public void parsesRealEcoleDirecteShape() throws Exception {
        JSONArray data = new JSONArray();
        JSONObject lesson = new JSONObject();
        lesson.put("id", 46234);
        lesson.put("text", "NUMERIQUE SC.INFORM.");
        lesson.put("matiere", "NUMERIQUE SC.INFORM.");
        lesson.put("start_date", "2026-12-02 08:00");
        lesson.put("end_date", "2026-12-02 08:55");
        lesson.put("color", "#91b2bc");
        lesson.put("prof", "Mme Martin");
        lesson.put("salle", "SALLE 11 INFO");
        lesson.put("isAnnule", false);
        data.put(lesson);

        JSONObject cancelled = new JSONObject();
        cancelled.put("id", 78905);
        cancelled.put("matiere", "ANGLAIS LV1");
        cancelled.put("start_date", "2026-12-02 10:00");
        cancelled.put("end_date", "2026-12-02 10:55");
        cancelled.put("isAnnule", true);
        data.put(cancelled);

        List<Course> courses = TimetableParser.parse(data);

        assertEquals(2, courses.size());
        Course first = courses.get(0);
        assertEquals("NUMERIQUE SC.INFORM.", first.subject);
        assertEquals("Mme Martin", first.teacher);
        assertEquals("SALLE 11 INFO", first.room);
        assertEquals("#91b2bc", first.color);
        assertFalse(first.cancelled);
        assertEquals(
                LocalDateTime.of(2026, 12, 2, 8, 0)
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                first.start);
        assertTrue(courses.get(1).cancelled);
    }

    @Test
    public void parsesNestedDays() throws Exception {
        JSONArray data = new JSONArray();
        JSONObject day = new JSONObject();
        day.put("date", "2026-12-02");
        JSONArray lessons = new JSONArray();
        JSONObject lesson = new JSONObject();
        lesson.put("matiere", new JSONObject().put("libelle", "Français"));
        lesson.put("startDate", "2026-12-02 09:00");
        lesson.put("endDate", "2026-12-02 10:00");
        lesson.put("salle", "112");
        lessons.put(lesson);
        day.put("listeCours", lessons);
        data.put(day);

        List<Course> courses = TimetableParser.parse(data);
        assertEquals(1, courses.size());
        assertEquals("Français", courses.get(0).subject);
        assertEquals("112", courses.get(0).room);
        assertEquals(
                LocalDateTime.of(2026, 12, 2, 9, 0)
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                courses.get(0).start);
    }

    @Test
    public void ignoresEntriesWithoutSubject() throws Exception {
        JSONArray data = new JSONArray();
        JSONObject lesson = new JSONObject();
        lesson.put("start_date", "2026-12-02 08:00");
        lesson.put("end_date", "2026-12-02 09:00");
        data.put(lesson);
        assertTrue(TimetableParser.parse(data).isEmpty());
    }
}
