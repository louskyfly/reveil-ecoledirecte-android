package com.louskyfly.reveilecoledirecte.sncf;

import android.content.Context;

import com.louskyfly.reveilecoledirecte.data.TrainStation;
import com.louskyfly.reveilecoledirecte.data.TrainTrip;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Données SNCF ouvertes via l'API Train Nomade (sans clé, licence ODbL).
 * - liste des gares (300 Ko)
 * - horaires théoriques 14 jours (14 Mo)
 * - départs/arrivées temps réel (quelques Ko)
 */
public final class SncfRepository {

    public static final String ATTRIBUTION = "Données SNCF (ODbL), via Train Nomade";

    private static final String STATIONS_URL =
            "https://api.trainnomade.fr/donnees/v1/desserte-gares.csv";
    private static final String SCHEDULE_URL =
            "https://api.trainnomade.fr/donnees/v1/horaires-gares.csv";
    private static final String LIVE_URL = "https://api.trainnomade.fr/gare/";
    private static final String UA = "ReveilEcoleDirecte/1.2 (+https://github.com/louskyfly)";

    private static final String STATIONS_FILE = "sncf_stations.json";
    private static final String TRAINS_FILE = "sncf_trains.json";

    private SncfRepository() {
    }

    // -- gares -------------------------------------------------------------

    public static List<TrainStation> loadStations(Context context) {
        File file = new File(context.getFilesDir(), STATIONS_FILE);
        List<TrainStation> stations = new ArrayList<>();
        if (!file.exists()) {
            return stations;
        }
        try {
            String text = readFile(file);
            JSONArray array = new JSONArray(text);
            for (int i = 0; i < array.length(); i++) {
                JSONArray row = array.optJSONArray(i);
                if (row != null && row.length() >= 2) {
                    stations.add(new TrainStation(row.optString(0), row.optString(1)));
                }
            }
        } catch (Exception ignored) {
        }
        return stations;
    }

    public static List<TrainStation> downloadStations(Context context) throws IOException {
        Map<String, TrainStation> found = new LinkedHashMap<>();
        try (BufferedReader reader = open(STATIONS_URL, 60_000)) {
            String header = reader.readLine();
            if (header == null) {
                throw new IOException("Liste des gares vide.");
            }
            Map<String, Integer> index = headerIndex(header);
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = splitCsv(line);
                String uic = field(fields, index, "code_uic");
                String name = field(fields, index, "nom");
                if (uic.isEmpty() || name.isEmpty() || !uic.matches("\\d{5,8}")) {
                    continue;
                }
                found.put(uic, new TrainStation(uic, name));
            }
        }
        List<TrainStation> stations = new ArrayList<>(found.values());
        stations.sort((a, b) -> a.name.compareToIgnoreCase(b.name));

        JSONArray array = new JSONArray();
        for (TrainStation station : stations) {
            JSONArray row = new JSONArray();
            row.put(station.uic);
            row.put(station.name);
            array.put(row);
        }
        writeFile(new File(context.getFilesDir(), STATIONS_FILE), array.toString());
        return stations;
    }

    public static List<TrainStation> searchStations(List<TrainStation> stations,
                                                    String query, int limit) {
        List<TrainStation> results = new ArrayList<>();
        String needle = normalize(query);
        if (needle.isEmpty()) {
            return results;
        }
        for (TrainStation station : stations) {
            if (normalize(station.name).contains(needle)) {
                results.add(station);
                if (results.size() >= limit) {
                    break;
                }
            }
        }
        return results;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.FRANCE).trim();
    }

    // -- horaires théoriques ----------------------------------------------

    public static List<TrainTrip> loadTrains(Context context) {
        File file = new File(context.getFilesDir(), TRAINS_FILE);
        List<TrainTrip> trains = new ArrayList<>();
        if (!file.exists()) {
            return trains;
        }
        try {
            JSONArray array = new JSONArray(readFile(file));
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) {
                    trains.add(TrainTrip.fromJson(object));
                }
            }
        } catch (Exception ignored) {
        }
        return trains;
    }

    public static void saveTrains(Context context, List<TrainTrip> trains) {
        JSONArray array = new JSONArray();
        for (TrainTrip train : trains) {
            array.put(train.toJson());
        }
        try {
            writeFile(new File(context.getFilesDir(), TRAINS_FILE), array.toString());
        } catch (IOException ignored) {
        }
    }

    public static List<TrainTrip> downloadSchedule(Context context, String fromUic,
                                                   String toUic) throws IOException {
        List<TrainTrip> result;
        try (BufferedReader reader = open(SCHEDULE_URL, 180_000)) {
            result = parseSchedule(reader, fromUic, toUic, LocalDate.now());
        }
        // Conserve les trains saisis à la main.
        for (TrainTrip train : loadTrains(context)) {
            if (train.manual) {
                result.add(train);
            }
        }
        saveTrains(context, result);
        return result;
    }

    private static String productLabel(String product) {
        if (product == null || product.isEmpty()) {
            return "Train";
        }
        switch (product) {
            case "highSpeedRail":
                return "TGV";
            case "regionalRail":
                return "TER";
            case "suburbanRailway":
                return "Transilien";
            case "interregionalRail":
                return "Intercités";
            case "longDistance":
                return "Grandes lignes";
            case "tramTrain":
                return "Tram-train";
            case "local":
                return "Train";
            default:
                return product;
        }
    }

    /** Parse le CSV des horaires (séparé pour les tests, sans réseau ni Android). */
    public static List<TrainTrip> parseSchedule(BufferedReader reader, String fromUic,
                                                String toUic, LocalDate today)
            throws IOException {
        Map<String, Row> departures = new HashMap<>();
        Map<String, Row> arrivals = new HashMap<>();

        String header = reader.readLine();
        if (header == null) {
            throw new IOException("Horaires SNCF vides.");
        }
        Map<String, Integer> index = headerIndex(header);
        String line;
        while ((line = reader.readLine()) != null) {
            String[] fields = splitCsv(line);
            String uic = field(fields, index, "gare_uic");
            if (!uic.equals(fromUic) && !uic.equals(toUic)) {
                continue;
            }
            Row row = new Row();
            row.train = field(fields, index, "train");
            row.product = field(fields, index, "produit");
            if (row.product.isEmpty()) {
                row.product = field(fields, index, "famille");
            }
            row.dateStart = field(fields, index, "date_debut");
            row.mask = field(fields, index, "jours");
            row.station = uic;
            row.departure = field(fields, index, "depart");
            row.arrival = field(fields, index, "arrivee");
            String key = row.train + "|" + row.dateStart + "|" + row.mask;
            if (uic.equals(fromUic)) {
                if (!row.departure.isEmpty()) {
                    departures.put(key, row);
                }
            } else if (!row.arrival.isEmpty()) {
                arrivals.put(key, row);
            }
        }

        Map<String, TrainTrip> trips = new LinkedHashMap<>();
        for (Map.Entry<String, Row> entry : departures.entrySet()) {
            Row departure = entry.getValue();
            Row arrival = arrivals.get(entry.getKey());
            if (arrival == null) {
                continue;
            }
            int depMinutes = hhmmToMinutes(departure.departure);
            int arrMinutes = hhmmToMinutes(arrival.arrival);
            if (depMinutes < 0 || arrMinutes < 0) {
                continue;
            }
            if (arrMinutes <= depMinutes) {
                arrMinutes += 24 * 60;
            }
            if (arrMinutes - depMinutes > 6 * 60) {
                continue;
            }
            LocalDate start;
            try {
                start = LocalDate.parse(departure.dateStart);
            } catch (Exception ignored) {
                continue;
            }
            for (int bit = 0; bit < 14 && bit < departure.mask.length(); bit++) {
                if (departure.mask.charAt(bit) != '1') {
                    continue;
                }
                LocalDate date = start.plusDays(bit);
                if (date.isBefore(today.minusDays(1)) || date.isAfter(today.plusDays(21))) {
                    continue;
                }
                TrainTrip train = new TrainTrip();
                train.number = departure.train;
                train.product = departure.product;
                train.date = date.toString();
                train.key = departure.train + "@" + date;
                train.departure = depMinutes;
                train.arrival = arrMinutes;
                trips.put(train.key, train);
            }
        }

        List<TrainTrip> result = new ArrayList<>(trips.values());
        result.sort((a, b) -> {
            int date = a.date.compareTo(b.date);
            return date != 0 ? date : Integer.compare(a.departure, b.departure);
        });
        return result;
    }

    // -- temps réel --------------------------------------------------------

    public static List<TrainTrip> liveToday(Context context, String fromUic,
                                            String toUic) throws IOException {
        JSONObject origin = getJson(LIVE_URL + fromUic + ".json");
        JSONObject destination = getJson(LIVE_URL + toUic + ".json");
        String day = origin.optString("jour", LocalDate.now().toString());

        Map<String, Integer> arrivals = new HashMap<>();
        JSONArray destinationPassages = destination.optJSONArray("passages");
        if (destinationPassages != null) {
            for (int i = 0; i < destinationPassages.length(); i++) {
                JSONObject passage = destinationPassages.optJSONObject(i);
                if (passage == null || !passage.has("a")) {
                    continue;
                }
                arrivals.putIfAbsent(passage.optString("n"), passage.optInt("a", -1));
            }
        }

        List<TrainTrip> trips = new ArrayList<>();
        JSONArray originPassages = origin.optJSONArray("passages");
        if (originPassages == null) {
            return trips;
        }
        for (int i = 0; i < originPassages.length(); i++) {
            JSONObject passage = originPassages.optJSONObject(i);
            if (passage == null || !passage.has("d")) {
                continue;
            }
            String number = passage.optString("n", "");
            Integer arrival = arrivals.get(number);
            if (number.isEmpty() || arrival == null || arrival < 0) {
                continue;
            }
            int depSeconds = passage.optInt("d", -1);
            if (depSeconds < 0) {
                continue;
            }
            int depMinutes = depSeconds / 60;
            int arrMinutes = arrival / 60;
            if (arrMinutes <= depMinutes) {
                arrMinutes += 24 * 60;
            }
            if (arrMinutes - depMinutes > 6 * 60) {
                continue;
            }
            TrainTrip train = new TrainTrip();
            train.number = number;
            train.product = productLabel(passage.optString("pr", ""));
            train.date = day;
            train.key = number + "@" + day;
            train.departure = depMinutes;
            train.arrival = arrMinutes;
            train.platform = passage.optString("v", "");
            train.delayMinutes = Math.max(0, passage.optInt("rd", 0) / 60);
            train.cancelled = passage.optInt("an", 0) == 1
                    || passage.optInt("x", 0) == 1;
            train.live = true;
            trips.add(train);
        }
        trips.sort((a, b) -> Integer.compare(a.departure, b.departure));
        return trips;
    }

    public static List<TrainTrip> refreshLive(Context context, String fromUic,
                                              String toUic) throws IOException {
        List<TrainTrip> existing = loadTrains(context);
        List<TrainTrip> live = liveToday(context, fromUic, toUic);
        if (live.isEmpty()) {
            return existing;
        }
        Map<String, TrainTrip> byKey = new LinkedHashMap<>();
        for (TrainTrip train : existing) {
            byKey.put(train.key, train);
        }
        for (TrainTrip train : live) {
            byKey.put(train.key, train);
        }
        List<TrainTrip> merged = new ArrayList<>(byKey.values());
        saveTrains(context, merged);
        return merged;
    }

    // -- réseau / CSV ------------------------------------------------------

    private static JSONObject getJson(String url) throws IOException {
        try (BufferedReader reader = open(url, 25_000)) {
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
            try {
                return new JSONObject(builder.toString());
            } catch (Exception error) {
                throw new IOException("Réponse SNCF inattendue.", error);
            }
        }
    }

    private static BufferedReader open(String url, int readTimeout) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(20_000);
        connection.setReadTimeout(readTimeout);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", UA);
        connection.setRequestProperty("Accept-Encoding", "identity");
        int code = connection.getResponseCode();
        if (code != 200) {
            connection.disconnect();
            throw new IOException("SNCF : HTTP " + code);
        }
        InputStream stream = connection.getInputStream();
        return new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    private static Map<String, Integer> headerIndex(String header) {
        if (header.startsWith("\uFEFF")) {
            header = header.substring(1);
        }
        String[] fields = splitCsv(header);
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < fields.length; i++) {
            index.put(fields[i].trim(), i);
        }
        return index;
    }

    private static String field(String[] fields, Map<String, Integer> index, String name) {
        Integer position = index.get(name);
        if (position == null || position >= fields.length) {
            return "";
        }
        return fields[position].trim();
    }

    static String[] splitCsv(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString());
        return fields.toArray(new String[0]);
    }

    private static int hhmmToMinutes(String value) {
        if (value == null) {
            return -1;
        }
        String[] parts = value.trim().split(":");
        if (parts.length != 2) {
            return -1;
        }
        try {
            int hours = Integer.parseInt(parts[0]);
            int minutes = Integer.parseInt(parts[1]);
            if (hours < 0 || minutes < 0 || minutes > 59) {
                return -1;
            }
            return hours * 60 + minutes;
        } catch (NumberFormatException error) {
            return -1;
        }
    }

    private static String readFile(File file) throws IOException {
        synchronized (SncfRepository.class) {
            try (FileInputStream input = new FileInputStream(file)) {
                byte[] data = new byte[(int) file.length()];
                int read = input.read(data);
                return new String(data, 0, Math.max(0, read), StandardCharsets.UTF_8);
            }
        }
    }

    private static void writeFile(File file, String text) throws IOException {
        synchronized (SncfRepository.class) {
            try (OutputStream output = new FileOutputStream(file)) {
                output.write(text.getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private static class Row {
        String train = "";
        String product = "";
        String dateStart = "";
        String mask = "";
        String station = "";
        String departure = "";
        String arrival = "";
    }
}
