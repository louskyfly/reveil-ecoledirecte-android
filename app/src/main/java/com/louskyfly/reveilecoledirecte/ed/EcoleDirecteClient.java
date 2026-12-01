package com.louskyfly.reveilecoledirecte.ed;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Client de l'API mobile EcoleDirecte (non officielle).
 *
 * <p>Reproduit la poignée de main GTK, le QCM de double authentification en base64,
 * et la récupération de l'emploi du temps.</p>
 */
public class EcoleDirecteClient {

    private static final String API = "https://api.ecoledirecte.com/v3";
    private static final String VERSION = "4.101.4";
    private static final String UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    private final Map<String, String> cookies = new LinkedHashMap<>();
    private String gtk = "";
    private String twofaToken = "";
    private String authToken = "";
    private String token = "";

    public static class Challenge {
        public String question = "";
        public final List<String> propositions = new ArrayList<>();
    }

    public static class Account {
        public long id = 0L;
        public String name = "";
        public String classe = "";
    }

    public static class Outcome {
        public boolean ok = false;
        public boolean twoFactor = false;
        public Challenge challenge;
        public String token = "";
        public String faJson = "";
        public Account account;
        public JSONObject response;
    }

    private static class Credentials {
        String cn = "";
        String cv = "";
    }

    private static class Response {
        final int status;
        final Map<String, String> headers;
        final JSONObject json;

        Response(int status, Map<String, String> headers, JSONObject json) {
            this.status = status;
            this.headers = headers;
            this.json = json;
        }
    }

    public String getToken() {
        return token;
    }

    public void setToken(String value) {
        token = value == null ? "" : value;
    }

    // -- connexion ---------------------------------------------------------

    public Outcome login(String identifiant, String password, String faJson) throws EdException {
        fetchGtk();
        JSONObject payload = basePayload(identifiant, password);
        try {
            payload.put("fa", parseFa(faJson));
        } catch (JSONException ignored) {
        }
        return doLogin(payload);
    }

    public Outcome completeTwoFactor(String identifiant, String password, String answer,
                                     String faJson) throws EdException {
        Credentials credentials = submitTwoFactor(answer);
        fetchGtk();
        JSONObject payload = basePayload(identifiant, password);
        try {
            payload.put("cn", credentials.cn);
            payload.put("cv", credentials.cv);
            JSONArray fa = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("cn", credentials.cn);
            entry.put("cv", credentials.cv);
            entry.put("uniq", "false");
            fa.put(entry);
            payload.put("fa", fa);
        } catch (JSONException e) {
            throw new EdException("Requête invalide.", 0);
        }
        Outcome outcome = doLogin(payload);
        if (outcome.ok) {
            outcome.faJson = payload.optJSONArray("fa").toString();
        }
        return outcome;
    }

    private JSONObject basePayload(String identifiant, String password) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("identifiant", identifiant);
            payload.put("motdepasse", password);
            payload.put("isRelogin", false);
            payload.put("uuid", "");
            payload.put("fa", new JSONArray());
        } catch (JSONException ignored) {
        }
        return payload;
    }

    private Outcome doLogin(JSONObject payload) throws EdException {
        Response response = request("POST", "/login.awp?verbe=login&v=" + VERSION,
                form("login", payload), loginHeaders());
        int code = response.json.optInt("code", -1);
        if (code == 250) {
            twofaToken = header(response, "2fa-token");
            authToken = header(response, "x-token");
            JSONObject data = response.json.optJSONObject("data");
            if (data != null && data.has("qcm")) {
                throw new EdException(
                        "Ancienne double authentification non prise en charge. "
                                + "Connecte-toi sur le site EcoleDirecte puis réessaie.", 250);
            }
            Outcome outcome = new Outcome();
            outcome.twoFactor = true;
            outcome.challenge = data != null && data.has("question")
                    ? challengeFrom(data)
                    : fetchChallenge();
            return outcome;
        }
        if (code != 200) {
            throw new EdException(response.json.optString("message", "Connexion refusée."), code);
        }
        token = response.json.optString("token", "");
        if (token.isEmpty()) {
            throw new EdException("Connexion acceptée mais aucun jeton reçu.", 0);
        }
        Outcome outcome = new Outcome();
        outcome.ok = true;
        outcome.token = token;
        outcome.account = selectStudent(response.json);
        if (outcome.account == null) {
            throw new EdException("Aucun compte élève associé à ces identifiants.", 0);
        }
        outcome.response = response.json;
        JSONArray fa = payload.optJSONArray("fa");
        outcome.faJson = fa != null && fa.length() > 0 ? fa.toString() : "";
        return outcome;
    }

    private void fetchGtk() throws EdException {
        try {
            request("GET", "/login.awp?gtk=1&v=" + VERSION, null, null);
        } catch (EdException error) {
            if (error.code == 0) {
                throw error;
            }
        }
        gtk = cookies.containsKey("GTK") ? cookies.get("GTK") : "";
    }

    private Challenge fetchChallenge() throws EdException {
        Response response = request("POST",
                "/connexion/doubleauth.awp?verbe=get&v=" + VERSION,
                form(null, new JSONObject()), headers2fa());
        if (response.json.optInt("code", -1) != 200) {
            throw new EdException(
                    response.json.optString("message",
                            "Impossible de récupérer la question de double authentification."),
                    response.json.optInt("code", 0));
        }
        String refreshed = header(response, "2fa-token");
        if (!refreshed.isEmpty()) {
            twofaToken = refreshed;
        }
        Challenge challenge = challengeFrom(response.json.optJSONObject("data"));
        if (challenge == null) {
            throw new EdException(
                    "Double authentification demandée mais aucune question reçue.", 0);
        }
        return challenge;
    }

    private Credentials submitTwoFactor(String answer) throws EdException {
        JSONObject body = new JSONObject();
        try {
            body.put("choix", Base64.getEncoder()
                    .encodeToString(answer.getBytes(StandardCharsets.UTF_8)));
        } catch (JSONException e) {
            throw new EdException("Réponse invalide.", 0);
        }
        Response response = request("POST",
                "/connexion/doubleauth.awp?verbe=post&v=" + VERSION,
                form(null, body), headers2fa());
        if (response.json.optInt("code", -1) != 200) {
            throw new EdException(
                    response.json.optString("message", "Réponse de double authentification refusée."),
                    response.json.optInt("code", 0));
        }
        String refreshed = header(response, "2fa-token");
        if (!refreshed.isEmpty()) {
            twofaToken = refreshed;
        }
        JSONObject data = response.json.optJSONObject("data");
        Credentials credentials = new Credentials();
        if (data != null) {
            credentials.cn = data.optString("cn", "");
            credentials.cv = data.optString("cv", "");
        }
        if (credentials.cn.isEmpty() || credentials.cv.isEmpty()) {
            throw new EdException("Réponse de double authentification incomplète.", 0);
        }
        return credentials;
    }

    private Challenge challengeFrom(JSONObject data) {
        if (data == null) {
            return null;
        }
        String question = decode(data.optString("question", ""));
        JSONArray propositions = data.optJSONArray("propositions");
        if (question.isEmpty() || propositions == null || propositions.length() == 0) {
            return null;
        }
        Challenge challenge = new Challenge();
        challenge.question = question;
        for (int i = 0; i < propositions.length(); i++) {
            Object item = propositions.opt(i);
            String label;
            if (item instanceof JSONObject) {
                JSONObject object = (JSONObject) item;
                label = decode(firstNonEmpty(object,
                        "libelle", "reponse", "label", "id"));
            } else {
                label = decode(String.valueOf(item));
            }
            if (!label.isEmpty()) {
                challenge.propositions.add(label);
            }
        }
        if (challenge.propositions.isEmpty()) {
            return null;
        }
        return challenge;
    }

    private static String firstNonEmpty(JSONObject object, String... keys) {
        for (String key : keys) {
            String value = object.optString(key, "");
            if (!value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private static String decode(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        try {
            return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8).trim();
        } catch (IllegalArgumentException ignored) {
            return value.trim();
        }
    }

    private JSONArray parseFa(String faJson) {
        if (faJson == null || faJson.isEmpty()) {
            return new JSONArray();
        }
        try {
            JSONArray array = new JSONArray(faJson);
            return array.length() > 0 ? array : new JSONArray();
        } catch (JSONException ignored) {
            return new JSONArray();
        }
    }

    // -- emploi du temps ---------------------------------------------------

    public Object timetable(long accountId, LocalDate start, LocalDate end) throws EdException {
        JSONObject payload = new JSONObject();
        try {
            payload.put("dateDebut", start.toString());
            payload.put("dateFin", end.toString());
            payload.put("avecTrous", false);
        } catch (JSONException ignored) {
        }
        Response response = request("POST",
                "/E/" + accountId + "/emploidutemps.awp?verbe=get&v=" + VERSION,
                form("get", payload), tokenHeaders());
        int code = response.json.optInt("code", -1);
        if (code != 200) {
            throw new EdException(
                    response.json.optString("message", "Emploi du temps inaccessible."), code);
        }
        return response.json.opt("data");
    }

    public static Account selectStudent(JSONObject response) {
        JSONObject data = response.optJSONObject("data");
        JSONArray accounts = data != null ? data.optJSONArray("accounts") : null;
        if (accounts == null) {
            return null;
        }
        for (int i = 0; i < accounts.length(); i++) {
            JSONObject account = accounts.optJSONObject(i);
            if (account == null) {
                continue;
            }
            JSONObject student = account.optJSONObject("eleve");
            if (student == null) {
                JSONObject profile = account.optJSONObject("profile");
                JSONArray eleves = profile != null ? profile.optJSONArray("eleves") : null;
                if (eleves != null && eleves.length() > 0) {
                    student = eleves.optJSONObject(0);
                }
            }
            long id = student != null ? student.optLong("id", 0L) : 0L;
            if (id == 0L) {
                id = account.optLong("id", 0L);
            }
            if (id == 0L) {
                continue;
            }
            Account result = new Account();
            result.id = id;
            String prenom = student != null ? student.optString("prenom", "") : "";
            String nom = student != null ? student.optString("nom", "") : "";
            String name = (prenom + " " + nom).trim();
            if (name.isEmpty() && student != null) {
                name = student.optString("name", "").trim();
            }
            result.name = name;
            JSONObject classe = student != null ? student.optJSONObject("classe") : null;
            if (classe != null) {
                result.classe = classe.optString("libelle", "");
            }
            if (result.classe.isEmpty() && student != null) {
                result.classe = student.optString("className",
                        student.optString("libelleClasse", ""));
            }
            return result;
        }
        return null;
    }

    // -- transport ---------------------------------------------------------

    private Map<String, String> loginHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        if (!gtk.isEmpty()) {
            headers.put("X-GTK", gtk);
        }
        if (!twofaToken.isEmpty()) {
            headers.put("2fa-Token", twofaToken);
        }
        if (!authToken.isEmpty()) {
            headers.put("X-Token", authToken);
        }
        return headers;
    }

    private Map<String, String> headers2fa() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("2fa-Token", twofaToken);
        headers.put("X-Token", authToken);
        return headers;
    }

    private Map<String, String> tokenHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Token", token);
        return headers;
    }

    private static String header(Response response, String name) {
        String value = response.headers.get(name.toLowerCase(Locale.ROOT));
        return value == null ? "" : value.trim();
    }

    private String form(String verbe, JSONObject data) {
        String body;
        try {
            body = "data=" + URLEncoder.encode(data.toString(), "UTF-8");
        } catch (IOException e) {
            body = "data=%7B%7D";
        }
        if (verbe != null) {
            body += "&verbe=" + verbe;
        }
        return body;
    }

    private String cookieHeader() {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : cookies.entrySet()) {
            if (builder.length() > 0) {
                builder.append("; ");
            }
            builder.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return builder.toString();
    }

    private void rememberCookie(String setCookie) {
        int semicolon = setCookie.indexOf(';');
        String pair = semicolon >= 0 ? setCookie.substring(0, semicolon) : setCookie;
        int equals = pair.indexOf('=');
        if (equals <= 0) {
            return;
        }
        String name = pair.substring(0, equals).trim();
        String value = pair.substring(equals + 1).trim();
        if (!name.isEmpty()) {
            cookies.put(name, value);
        }
    }

    private Response request(String method, String path, String body,
                             Map<String, String> extraHeaders) throws EdException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(path.startsWith("http") ? path : API + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(20_000);
            connection.setReadTimeout(20_000);
            connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent", UA);
            connection.setRequestProperty("Accept", "application/json, text/plain, */*");
            connection.setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9");
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            connection.setRequestProperty("Origin", "https://www.ecoledirecte.com");
            connection.setRequestProperty("Referer", "https://www.ecoledirecte.com/");
            connection.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            if (!cookies.isEmpty()) {
                connection.setRequestProperty("Cookie", cookieHeader());
            }
            if (extraHeaders != null) {
                for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                    if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                        connection.setRequestProperty(entry.getKey(), entry.getValue());
                    }
                }
            }
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(bytes);
                }
            }

            int status = connection.getResponseCode();
            Map<String, String> headers = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> entry
                    : connection.getHeaderFields().entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String key = entry.getKey().toLowerCase(Locale.ROOT);
                if ("set-cookie".equals(key)) {
                    for (String value : entry.getValue()) {
                        rememberCookie(value);
                    }
                }
                if (!entry.getValue().isEmpty()) {
                    headers.put(key, entry.getValue().get(0));
                }
            }

            InputStream stream = status >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();
            String text = read(stream);
            JSONObject json;
            if (text.trim().isEmpty()) {
                json = new JSONObject();
            } else {
                try {
                    json = new JSONObject(text);
                } catch (JSONException error) {
                    throw new EdException(
                            "Réponse inattendue d'EcoleDirecte.", status);
                }
            }
            return new Response(status, headers, json);
        } catch (IOException error) {
            throw new EdException("Réseau : " + error.getMessage(), 0);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }
}
