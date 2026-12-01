package com.louskyfly.reveilecoledirecte.ed;

import com.louskyfly.reveilecoledirecte.data.Course;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Extrait les cours de la réponse EcoleDirecte, quelle que soit sa forme. */
public final class TimetableParser {

    private static final String[] START_KEYS = {
            "startDate", "start_date", "dateDebut", "heureDebut", "debut", "start"
    };
    private static final String[] END_KEYS = {
            "endDate", "end_date", "dateFin", "heureFin", "fin", "end"
    };
    private static final String[] DATE_FORMATS = {
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "yyyy-MM-dd"
    };

    private TimetableParser() {
    }

    public static List<Course> parse(Object data) {
        Map<String, Course> found = new LinkedHashMap<>();
        walk(data, null, found);
        List<Course> courses = new ArrayList<>(found.values());
        courses.sort((a, b) -> Long.compare(a.start, b.start));
        return courses;
    }

    private static void walk(Object node, LocalDate hint, Map<String, Course> out) {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                walk(array.opt(i), hint, out);
            }
            return;
        }
        if (!(node instanceof JSONObject)) {
            return;
        }
        JSONObject object = (JSONObject) node;
        LocalDate dayHint = hint;
        String date = object.optString("date", "");
        if (!date.isEmpty()) {
            LocalDate parsed = parseDateOnly(date);
            if (parsed != null) {
                dayHint = parsed;
            }
        }
        Course course = courseFrom(object, dayHint);
        if (course != null) {
            out.put(course.id, course);
            return;
        }
        java.util.Iterator<String> keys = object.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = object.opt(key);
            if (value instanceof JSONObject || value instanceof JSONArray) {
                walk(value, dayHint, out);
            }
        }
    }

    private static Course courseFrom(JSONObject object, LocalDate hint) {
        String startRaw = firstString(object, START_KEYS);
        String endRaw = firstString(object, END_KEYS);
        if (startRaw.isEmpty() || endRaw.isEmpty()) {
            return null;
        }
        Long start = parseDateTime(startRaw, hint);
        Long end = parseDateTime(endRaw, hint);
        if (start == null || end == null || end <= start) {
            return null;
        }
        if (end - start > 14 * 3600_000L) {
            return null;
        }

        String subject = text(object.opt("matiere"));
        if (subject.isEmpty()) {
            subject = firstString(object,
                    "matiereLibelle", "libelle", "discipline", "subject", "cours", "text", "nom");
        }
        if (subject.isEmpty() || "emploi du temps".equalsIgnoreCase(subject)) {
            return null;
        }

        Course course = new Course();
        course.subject = subject;
        course.start = start;
        course.end = end;
        course.room = text(object.opt("salle"));
        if (course.room.isEmpty()) {
            course.room = firstString(object, "salleLibelle", "lieu", "room");
        }
        course.teacher = teacher(object);
        course.color = firstString(object, "couleur", "color");
        if (course.color.isEmpty() && object.opt("matiere") instanceof JSONObject) {
            course.color = ((JSONObject) object.opt("matiere")).optString("couleur", "");
        }

        boolean cancelled = object.optBoolean("isAnnule", false)
                || object.optBoolean("annule", false)
                || object.optBoolean("cancelled", false);
        Object dispense = object.opt("dispense");
        if (dispense instanceof Number && ((Number) dispense).intValue() == 1) {
            cancelled = true;
        } else if ("1".equals(String.valueOf(dispense))) {
            cancelled = true;
        }
        String status = firstString(object, "statut", "status").toLowerCase(Locale.FRANCE);
        if (status.contains("annul") || status.contains("supprim")) {
            cancelled = true;
        }
        course.cancelled = cancelled;

        String id = firstString(object, "id", "idCours", "courseId");
        if (id.isEmpty()) {
            id = sha1(course.start + "|" + subject + "|" + course.room);
        }
        course.id = id;
        return course;
    }

    private static String teacher(JSONObject object) {
        String direct = firstString(object, "prof", "professeur", "teacher", "enseignant");
        if (!direct.isEmpty()) {
            return direct;
        }
        Object value = object.opt("professeurs");
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < array.length(); i++) {
                String name = text(array.opt(i));
                if (!name.isEmpty()) {
                    if (builder.length() > 0) {
                        builder.append(" / ");
                    }
                    builder.append(name);
                }
            }
            return builder.toString();
        }
        return text(value);
    }

    private static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String) {
            return ((String) value).trim();
        }
        if (value instanceof Number) {
            return String.valueOf(value);
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            for (String key : new String[]{"libelle", "nom", "reponse", "label", "name", "salle"}) {
                String text = object.optString(key, "");
                if (!text.isEmpty()) {
                    return text.trim();
                }
            }
            return "";
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < array.length(); i++) {
                String text = text(array.opt(i));
                if (!text.isEmpty()) {
                    if (builder.length() > 0) {
                        builder.append(" / ");
                    }
                    builder.append(text);
                }
            }
            return builder.toString();
        }
        return String.valueOf(value).trim();
    }

    private static String firstString(JSONObject object, String... keys) {
        for (String key : keys) {
            String value = object.optString(key, "");
            if (value != null && !value.isEmpty() && !"null".equals(value)) {
                return value.trim();
            }
        }
        return "";
    }

    private static LocalDate parseDateOnly(String value) {
        for (String format : new String[]{"yyyy-MM-dd", "dd/MM/yyyy"}) {
            try {
                SimpleDateFormat formatter = new SimpleDateFormat(format, Locale.FRANCE);
                formatter.setLenient(false);
                Date date = formatter.parse(value.trim());
                if (date != null) {
                    return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static Long parseDateTime(String value, LocalDate hint) {
        String text = value.trim();
        for (String format : DATE_FORMATS) {
            try {
                SimpleDateFormat formatter = new SimpleDateFormat(format, Locale.FRANCE);
                formatter.setLenient(false);
                Date date = formatter.parse(text);
                if (date != null) {
                    return date.getTime();
                }
            } catch (Exception ignored) {
            }
        }
        if (hint != null && text.matches("\\d{1,2}[:hH]\\d{2}")) {
            try {
                LocalTime time = LocalTime.parse(text.replace('h', ':').replace('H', ':'));
                return LocalDateTime.of(hint, time)
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static String sha1(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(value.getBytes("UTF-8"));
            StringBuilder builder = new StringBuilder();
            for (byte b : bytes) {
                builder.append(String.format("%02x", b));
            }
            return builder.substring(0, 12);
        } catch (Exception ignored) {
            return String.valueOf(value.hashCode());
        }
    }
}
