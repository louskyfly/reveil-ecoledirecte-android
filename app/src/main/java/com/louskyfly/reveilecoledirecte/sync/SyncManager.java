package com.louskyfly.reveilecoledirecte.sync;

import android.content.Context;

import com.louskyfly.reveilecoledirecte.alarm.AlarmScheduler;
import com.louskyfly.reveilecoledirecte.data.Course;
import com.louskyfly.reveilecoledirecte.data.Settings;
import com.louskyfly.reveilecoledirecte.data.Store;
import com.louskyfly.reveilecoledirecte.data.WakePlan;
import com.louskyfly.reveilecoledirecte.data.WakePlanner;
import com.louskyfly.reveilecoledirecte.ed.EcoleDirecteClient;
import com.louskyfly.reveilecoledirecte.ed.EdException;
import com.louskyfly.reveilecoledirecte.ed.TimetableParser;
import com.louskyfly.reveilecoledirecte.sncf.SncfRepository;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Récupère l'emploi du temps, le met en cache, calcule et programme le réveil. */
public final class SyncManager {

    public static class Result {
        public boolean ok = false;
        public String error = "";
        public int courseCount = 0;
        public boolean needsReconnect = false;
        public WakePlan plan = WakePlan.none();
    }

    private SyncManager() {
    }

    public static synchronized Result sync(Context context) {
        Context app = context.getApplicationContext();
        Store store = new Store(app);
        Settings settings = store.loadSettings();
        Result result = new Result();
        List<Course> cached = store.loadCourses();
        List<Course> courses;
        String error = "";
        boolean needsReconnect = false;

        if (!settings.connected) {
            courses = Demo.build();
            store.saveCourses(courses);
            result.ok = true;
        } else {
            courses = cached;
            EcoleDirecteClient client = new EcoleDirecteClient();
            client.setToken(store.getToken());
            LocalDate today = LocalDate.now();
            try {
                Object data;
                try {
                    data = client.timetable(settings.accountId, today.minusDays(1), today.plusDays(14));
                } catch (EdException first) {
                    if (first.code == 520 || first.code == 525 || first.code == 401 || first.code == 403) {
                        EcoleDirecteClient.Outcome outcome = client.login(
                                settings.identifiant, store.getPassword(), store.getFa());
                        if (outcome.twoFactor) {
                            throw new EdException(
                                    "Double authentification requise : reconnecte-toi dans l'application.",
                                    250);
                        }
                        if (!outcome.ok || outcome.account == null) {
                            throw new EdException("Connexion impossible.", 0);
                        }
                        store.setToken(outcome.token);
                        if (outcome.faJson != null && !outcome.faJson.isEmpty()) {
                            store.setFa(outcome.faJson);
                        }
                        settings.accountId = outcome.account.id;
                        settings.accountName = outcome.account.name;
                        settings.accountClass = outcome.account.classe;
                        settings.needsReconnect = false;
                        store.saveSettings(settings);
                        data = client.timetable(settings.accountId,
                                today.minusDays(1), today.plusDays(14));
                    } else {
                        throw first;
                    }
                }
                List<Course> parsed = TimetableParser.parse(data);
                if (parsed.isEmpty()) {
                    throw new EdException("EcoleDirecte n'a renvoyé aucun cours.", 0);
                }
                courses = parsed;
                store.saveCourses(courses);
                result.ok = true;
            } catch (EdException edError) {
                error = edError.getMessage();
                needsReconnect = edError.code == 505 || edError.code == 250
                        || edError.code == 520 || edError.code == 525;
                courses = cached;
                result.ok = !cached.isEmpty();
            } catch (Exception unexpected) {
                error = "Erreur : " + unexpected.getMessage();
                courses = cached;
                result.ok = !cached.isEmpty();
            }
        }

        if (courses == null) {
            courses = new ArrayList<>();
        }

        // La connexion a pu changer pendant la synchronisation (login manuel) :
        // on n'écrase ni les cours ni les réglages dans ce cas.
        Settings latest = store.loadSettings();
        if (latest.connected != settings.connected) {
            result.ok = false;
            result.error = "";
            return result;
        }

        latest.lastSync = ZonedDateTime.now()
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE));
        latest.lastError = error == null ? "" : error;
        latest.needsReconnect = needsReconnect;
        store.saveSettings(latest);

        WakePlan plan = WakePlanner.next(courses, loadTrains(app, latest), latest,
                ZonedDateTime.now());
        if (latest.snoozeUntil <= System.currentTimeMillis()) {
            AlarmScheduler.schedule(app, plan);
        }

        result.plan = plan;
        result.error = settings.lastError;
        result.needsReconnect = needsReconnect;
        result.courseCount = courses.size();
        return result;
    }

    private static List<com.louskyfly.reveilecoledirecte.data.TrainTrip> loadTrains(
            Context app, Settings settings) {
        List<com.louskyfly.reveilecoledirecte.data.TrainTrip> trains =
                SncfRepository.loadTrains(app);
        if (settings.trainEnabled
                && settings.trainFromUic != null && !settings.trainFromUic.isEmpty()
                && settings.trainToUic != null && !settings.trainToUic.isEmpty()) {
            try {
                List<com.louskyfly.reveilecoledirecte.data.TrainTrip> live =
                        SncfRepository.refreshLive(app,
                                settings.trainFromUic, settings.trainToUic);
                if (!live.isEmpty()) {
                    trains = live;
                }
            } catch (Exception ignored) {
                // On garde les horaires théoriques en cache.
            }
        }
        return trains;
    }
}
