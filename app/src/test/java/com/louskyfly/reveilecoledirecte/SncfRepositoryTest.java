package com.louskyfly.reveilecoledirecte;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.louskyfly.reveilecoledirecte.data.TrainTrip;
import com.louskyfly.reveilecoledirecte.sncf.SncfRepository;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.StringReader;
import java.time.LocalDate;
import java.util.List;

public class SncfRepositoryTest {

    private static final String HEADER =
            "date_debut,date_fin,gare_uic,gare,train,produit,famille,origine,destination,"
                    + "arrivee,depart,jours,nb_jours";

    @Test
    public void joinsDepartureAndArrivalAtTheRightStations() throws Exception {
        String csv = HEADER + "\n"
                + "2026-12-01,2026-12-14,AAA,Gare A,123,TER,TER,X,Z,,07:10,10000000000000,1\n"
                + "2026-12-01,2026-12-14,BBB,Gare B,123,TER,TER,X,Z,07:40,,10000000000000,1\n";

        List<TrainTrip> trips = SncfRepository.parseSchedule(
                new BufferedReader(new StringReader(csv)),
                "AAA", "BBB", LocalDate.of(2026, 12, 1));

        assertEquals(1, trips.size());
        TrainTrip trip = trips.get(0);
        assertEquals("123", trip.number);
        assertEquals("TER", trip.product);
        assertEquals("2026-12-01", trip.date);
        assertEquals(7 * 60 + 10, trip.departure);
        assertEquals(7 * 60 + 40, trip.arrival);
    }

    @Test
    public void expandsServiceDays() throws Exception {
        String csv = HEADER + "\n"
                + "2026-12-01,2026-12-14,AAA,Gare A,77,TER,TER,X,Z,,08:06,01100000000000,2\n"
                + "2026-12-01,2026-12-14,BBB,Gare B,77,TER,TER,X,Z,08:36,,01100000000000,2\n";

        List<TrainTrip> trips = SncfRepository.parseSchedule(
                new BufferedReader(new StringReader(csv)),
                "AAA", "BBB", LocalDate.of(2026, 12, 1));

        assertEquals(2, trips.size());
        assertEquals("2026-12-02", trips.get(0).date);
        assertEquals("2026-12-03", trips.get(1).date);
    }

    @Test
    public void ignoresIncompletePair() throws Exception {
        String csv = HEADER + "\n"
                + "2026-12-01,2026-12-14,AAA,Gare A,123,TER,TER,X,Z,,07:10,10000000000000,1\n";

        List<TrainTrip> trips = SncfRepository.parseSchedule(
                new BufferedReader(new StringReader(csv)),
                "AAA", "BBB", LocalDate.of(2026, 12, 1));

        assertTrue(trips.isEmpty());
    }
}
