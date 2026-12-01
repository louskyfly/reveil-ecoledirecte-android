package com.louskyfly.reveilecoledirecte.sync;

import com.louskyfly.reveilecoledirecte.data.Course;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Emploi du temps de démonstration, pour tester sans compte. */
public final class Demo {

    private static final String[] SUBJECTS = {
            "Mathématiques", "Français", "Histoire-Géo", "Anglais", "SVT",
            "Physique-Chimie", "Espagnol", "EPS", "Technologie", "Musique"
    };
    private static final String[] ROOMS = {
            "204", "112", "305", "210", "Labo 2", "Labo 1", "208", "Gymnase", "B12", "Salle musique"
    }; 
    private static final String[] TEACHERS = {
            "Mme Martin", "M. Dubois", "Mme Leroy", "Mme Smith", "M. Bernard",
            "M. Roche", "Mme Gomez", "M. Petit", "M. Faure", "Mme Colin"
    };
    private static final String[] COLORS = {
            "#6366F1", "#F59E0B", "#B45309", "#0EA5E9", "#22C55E",
            "#14B8A6", "#F97316", "#EF4444", "#8B5CF6", "#EC4899"
    };

    // jour (1=lundi) -> {heure, minute, duree, matiere}
    private static final int[][][] WEEK = {
            {},
            {{8, 0, 60, 0}, {9, 0, 60, 1}, {10, 15, 60, 2}, {11, 15, 60, 3},
                    {13, 30, 60, 4}, {14, 30, 90, 7}},
            {{8, 30, 60, 6}, {9, 30, 60, 0}, {10, 45, 60, 5}, {11, 45, 60, 1},
                    {14, 0, 60, 8}, {15, 0, 60, 3}},
            {{8, 0, 60, 0}, {9, 0, 60, 2}, {10, 15, 60, 9}, {11, 15, 60, 7}},
            {{9, 0, 60, 1}, {10, 0, 60, 3}, {11, 0, 60, 0}, {14, 0, 60, 4},
                    {15, 0, 60, 5}},
            {{8, 0, 60, 2}, {9, 0, 60, 6}, {10, 15, 60, 1}, {11, 15, 60, 0},
                    {13, 30, 90, 9}},
            {}, {}
    };

    private Demo() {
    }

    public static List<Course> build() {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now();
        List<Course> courses = new ArrayList<>();
        for (int offset = 0; offset < 10; offset++) {
            LocalDate day = today.plusDays(offset);
            int[][] plan = WEEK[day.getDayOfWeek().getValue()];
            for (int index = 0; index < plan.length; index++) {
                int[] slot = plan[index];
                long start = day.atTime(LocalTime.of(slot[0], slot[1]))
                        .atZone(zone).toInstant().toEpochMilli();
                Course course = new Course();
                course.id = "demo-" + day + "-" + index;
                course.subject = SUBJECTS[slot[3]];
                course.start = start;
                course.end = start + slot[2] * 60_000L;
                course.room = ROOMS[slot[3]];
                course.teacher = TEACHERS[slot[3]];
                course.color = COLORS[slot[3]];
                courses.add(course);
            }
        }
        return courses;
    }
}
