package com.louskyfly.reveilecoledirecte.data;

import org.json.JSONException;
import org.json.JSONObject;

/** Un cours de l'emploi du temps. */
public class Course {
    public String id = "";
    public String subject = "";
    public long start = 0L;
    public long end = 0L;
    public String room = "";
    public String teacher = "";
    public String color = "";
    public boolean cancelled = false;

    public Course() {
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("id", id);
            json.put("subject", subject);
            json.put("start", start);
            json.put("end", end);
            json.put("room", room);
            json.put("teacher", teacher);
            json.put("color", color);
            json.put("cancelled", cancelled);
        } catch (JSONException ignored) {
        }
        return json;
    }

    public static Course fromJson(JSONObject json) {
        Course course = new Course();
        course.id = json.optString("id", "");
        course.subject = json.optString("subject", "");
        course.start = json.optLong("start", 0L);
        course.end = json.optLong("end", 0L);
        course.room = json.optString("room", "");
        course.teacher = json.optString("teacher", "");
        course.color = json.optString("color", "");
        course.cancelled = json.optBoolean("cancelled", false);
        return course;
    }
}
