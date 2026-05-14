package com.lastmile.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lastmile.domain.Activity;
import com.lastmile.domain.GoogleFitToken;
import com.lastmile.domain.Patient;
import com.lastmile.repository.ActivityRepository;
import com.lastmile.repository.GoogleFitTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.netty.resolver.DefaultAddressResolverGroup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class GoogleFitService {

    private static final Logger log = LoggerFactory.getLogger(GoogleFitService.class);

    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    // distance.delta requires fitness.location.read; without it the whole aggregate call 403s.
    private static final String SCOPES =
            "https://www.googleapis.com/auth/fitness.activity.read "
                    + "https://www.googleapis.com/auth/fitness.heart_rate.read "
                    + "https://www.googleapis.com/auth/fitness.location.read "
                    + "https://www.googleapis.com/auth/fitness.sleep.read";

    /** Refresh proactively if token expires in less than this many seconds. */
    private static final long EXPIRY_SAFETY_MARGIN_SECONDS = 60;

    private final ActivityRepository activityRepository;
    private final GoogleFitTokenRepository tokenRepository;
    private final ObjectMapper objectMapper;
    private final WebClient webClient;

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String fitBaseUrl;

    public GoogleFitService(ActivityRepository activityRepository,
                            GoogleFitTokenRepository tokenRepository,
                            ObjectMapper objectMapper,
                            @Value("${google.client.id:}") String clientId,
                            @Value("${google.client.secret:}") String clientSecret,
                            @Value("${google.redirect.uri:http://localhost:8080}")
                            String redirectUri,
                            @Value("${google.fit.base.url:https://www.googleapis.com/fitness/v1}")
                            String fitBaseUrl) {
        this.activityRepository = activityRepository;
        this.tokenRepository = tokenRepository;
        this.objectMapper = objectMapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.fitBaseUrl = fitBaseUrl;
        this.webClient = WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(
                        HttpClient.create().resolver(DefaultAddressResolverGroup.INSTANCE)))
                .build();
        if (clientId == null || clientId.isBlank()) {
            log.warn("google.client.id not set — Google Fit OAuth will fail");
        }
    }

    // -------------------- OAuth URL + token exchange + refresh --------------------

    public String getAuthorizationUrl(String state) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("client_id", clientId);
        params.put("redirect_uri", redirectUri);
        params.put("response_type", "code");
        params.put("scope", SCOPES);
        params.put("state", state == null ? "" : state);
        params.put("access_type", "offline");
        params.put("prompt", "consent");
        return AUTH_URL + "?" + buildFormData(params);
    }

    public record TokenBundle(String accessToken, String refreshToken, Instant expiresAt, String scopes) {}

    public TokenBundle exchangeCodeForTokens(String authCode) throws Exception {
        Map<String, String> params = new HashMap<>();
        params.put("code", authCode);
        params.put("client_id", clientId);
        params.put("client_secret", clientSecret);
        params.put("redirect_uri", redirectUri);
        params.put("grant_type", "authorization_code");

        String response = webClient.post()
                .uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .bodyValue(buildFormData(params))
                .retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(20));

        return parseTokenResponse(response, null);
    }

    /** Use the refresh_token to get a fresh access_token. Refresh response usually omits refresh_token + scope. */
    public TokenBundle refreshAccessToken(String refreshToken, String existingScopes) throws Exception {
        Map<String, String> params = new HashMap<>();
        params.put("client_id", clientId);
        params.put("client_secret", clientSecret);
        params.put("refresh_token", refreshToken);
        params.put("grant_type", "refresh_token");

        String response = webClient.post()
                .uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .bodyValue(buildFormData(params))
                .retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(20));

        TokenBundle parsed = parseTokenResponse(response, refreshToken);
        // Refresh response usually omits "scope"; keep what we already had stored.
        String scopes = (parsed.scopes() != null && !parsed.scopes().isBlank())
                ? parsed.scopes()
                : existingScopes;
        return new TokenBundle(parsed.accessToken(), parsed.refreshToken(), parsed.expiresAt(), scopes);
    }

    private TokenBundle parseTokenResponse(String response, String fallbackRefresh) throws Exception {
        JsonNode root = objectMapper.readTree(response);
        String accessToken = root.path("access_token").asText("");
        if (accessToken.isBlank()) {
            log.error("Google token endpoint returned no access_token: {}", response);
            throw new RuntimeException("Google did not return an access_token");
        }
        long expiresIn = root.path("expires_in").asLong(3600L);
        Instant expiresAt = Instant.now().plusSeconds(expiresIn);
        String refresh = root.path("refresh_token").asText(null);
        if (refresh == null || refresh.isBlank()) refresh = fallbackRefresh;
        String scope = root.path("scope").asText(null);
        log.info("Google token OK (expires in {}s, refresh {})",
                expiresIn, refresh == null ? "absent" : "present");
        return new TokenBundle(accessToken, refresh, expiresAt, scope);
    }

    // -------------------- Token persistence + freshness --------------------

    public GoogleFitToken upsertToken(Patient patient, TokenBundle bundle) {
        GoogleFitToken token = tokenRepository.findByPatientId(patient.getId())
                .orElseGet(() -> GoogleFitToken.builder().patient(patient).build());
        token.setAccessToken(bundle.accessToken());
        // Google often omits refresh_token on re-consent; keep the previous one if so.
        if (bundle.refreshToken() != null && !bundle.refreshToken().isBlank()) {
            token.setRefreshToken(bundle.refreshToken());
        }
        token.setExpiresAt(bundle.expiresAt());
        if (bundle.scopes() != null && !bundle.scopes().isBlank()) {
            token.setScopes(bundle.scopes());
        }
        return tokenRepository.save(token);
    }

    /** Returns a usable access token for this patient, refreshing via refresh_token if expired. */
    public String getFreshAccessToken(Patient patient) throws Exception {
        GoogleFitToken token = tokenRepository.findByPatientId(patient.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "No Google Fit token on file for patient " + patient.getId()
                                + " — patient must complete OAuth first"));

        Instant exp = token.getExpiresAt();
        boolean expired = exp == null
                || exp.isBefore(Instant.now().plusSeconds(EXPIRY_SAFETY_MARGIN_SECONDS));
        if (!expired) return token.getAccessToken();

        if (token.getRefreshToken() == null || token.getRefreshToken().isBlank()) {
            throw new IllegalStateException(
                    "Google Fit token expired and no refresh_token stored — patient must re-consent");
        }

        log.info("Refreshing Google Fit access token for patient {}", patient.getId());
        TokenBundle refreshed = refreshAccessToken(token.getRefreshToken(), token.getScopes());
        token.setAccessToken(refreshed.accessToken());
        token.setExpiresAt(refreshed.expiresAt());
        if (refreshed.scopes() != null && !refreshed.scopes().isBlank()) {
            token.setScopes(refreshed.scopes());
        }
        tokenRepository.save(token);
        return refreshed.accessToken();
    }

    public boolean isConnected(Long patientId) {
        return tokenRepository.findByPatientId(patientId).isPresent();
    }

    // -------------------- Fit API metric pulls --------------------

    /**
     * Pulls each metric independently. If one metric 403s (missing scope) or 4xxs,
     * we log + skip it rather than failing the whole sync — so a partial-permission
     * grant still produces a useful Activity row.
     */
    public Map<String, Object> fetchTodayActivities(String accessToken) {
        Map<String, Object> activities = new LinkedHashMap<>();
        activities.put("steps", safeFetch("steps", () -> fetchTodaySteps(accessToken)));
        activities.put("heart_rate", safeFetch("heart_rate", () -> fetchLatestHeartRate(accessToken)));
        activities.put("calories", safeFetch("calories", () -> fetchTodayCalories(accessToken)));
        activities.put("distance_km", safeFetch("distance_km", () -> fetchTodayDistanceKm(accessToken)));
        activities.put("active_minutes", safeFetch("active_minutes", () -> fetchTodayActiveMinutes(accessToken)));
        activities.put("sync_time", Instant.now());
        return activities;
    }

    @FunctionalInterface
    private interface MetricFetcher<T> { T get() throws Exception; }

    private static <T> T safeFetch(String label, MetricFetcher<T> fetcher) {
        try {
            return fetcher.get();
        } catch (Exception e) {
            // Common cause: user didn't grant the scope this metric needs (e.g. distance → location).
            log.warn("Google Fit '{}' fetch skipped — {}", label, e.getMessage(), e);
            return null;
        }
    }

    // Steps + active_minutes use derived/estimated streams (matches what the Fit app shows).
    // The other three (heart_rate, calories, distance) go via dataTypeName-only — their
    // specific derived sources 403 on phone-only / partial-source accounts.
    private static final String DS_STEPS_ESTIMATED =
            "derived:com.google.step_count.delta:com.google.android.gms:estimated_steps";
    private static final String DS_ACTIVE_MINUTES_MERGED =
            "derived:com.google.active_minutes:com.google.android.gms:merge_active_minutes";

    public Integer fetchTodaySteps(String accessToken) throws Exception {
        JsonNode root = aggregateWithFallback(accessToken, "com.google.step_count.delta",
                DS_STEPS_ESTIMATED, 86400000L);
        Integer val = firstIntVal(root);
        log.info("Google Fit steps today: {}", val);
        return val == null ? 0 : val;
    }

    public Integer fetchLatestHeartRate(String accessToken) throws Exception {
        // dataTypeName-only — derived merge_heart_rate_bpm 403s on phone-only accounts.
        JsonNode root = aggregateWithFallback(accessToken, "com.google.heart_rate.bpm",
                null, 3600000L);
        // Walk buckets newest → oldest, return last non-zero sample.
        JsonNode buckets = root.path("bucket");
        if (buckets.isArray()) {
            for (int i = buckets.size() - 1; i >= 0; i--) {
                JsonNode points = buckets.get(i).path("dataset").path(0).path("point");
                if (points.isArray() && !points.isEmpty()) {
                    double bpm = points.get(points.size() - 1)
                            .path("value").path(0).path("fpVal").asDouble(0.0);
                    if (bpm > 0) {
                        int rounded = (int) Math.round(bpm);
                        log.info("Google Fit latest heart rate: {} bpm", rounded);
                        return rounded;
                    }
                }
            }
        }
        return 0;
    }

    public Integer fetchTodayCalories(String accessToken) throws Exception {
        // dataTypeName-only — from_activities source 403s when no activity-source app has written.
        JsonNode root = aggregateWithFallback(accessToken, "com.google.calories.expended",
                null, 86400000L);
        Double val = firstFpVal(root);
        int kcal = val == null ? 0 : (int) Math.round(val);
        log.info("Google Fit calories today: {}", kcal);
        return kcal;
    }

    public Double fetchTodayDistanceKm(String accessToken) throws Exception {
        // Try multiple distance data sources — Fossil watches may write to different namespaces
        JsonNode root = tryMultipleSources(accessToken, "com.google.distance.delta",
                new String[]{
                    "derived:com.google.distance.delta:com.google.android.gms:merge_distance_delta",
                    "derived:com.google.distance.delta:com.google.android.gms",
                    "com.google.distance.delta:com.google.android.gms",  // no 'derived:' prefix
                    null  // fallback: dataTypeName-only
                }, 86400000L);
        Double meters = firstFpVal(root);
        if (meters == null) return 0.0;
        double km = Math.round((meters / 1000.0) * 100.0) / 100.0;
        log.info("Google Fit distance today: {} km", km);
        return km;
    }

    public Integer fetchTodayActiveMinutes(String accessToken) throws Exception {
        // Try merged source, then raw
        JsonNode root = tryMultipleSources(accessToken, "com.google.active_minutes",
                new String[]{
                    DS_ACTIVE_MINUTES_MERGED,
                    "raw:com.google.active_minutes:com.google.android.gms",  // raw sensor
                    null  // fallback: dataTypeName-only
                }, 86400000L);
        Integer val = firstIntVal(root);
        log.info("Google Fit active minutes today: {}", val);
        return val == null ? 0 : val;
    }

    /**
     * Try multiple data source IDs in sequence. Stop on first success.
     * Useful when a metric exists under different data source IDs (raw vs derived).
     */
    private JsonNode tryMultipleSources(String accessToken, String dataTypeName,
                                        String[] dataSourceIds, long bucketMillis) throws Exception {
        Exception lastException = null;
        for (String dsId : dataSourceIds) {
            try {
                JsonNode result = aggregate(accessToken, dataTypeName, dsId, bucketMillis);
                // Check if result has data
                JsonNode buckets = result.path("bucket");
                if (buckets.isArray() && buckets.size() > 0) {
                    if (dsId != null) {
                        log.debug("Fit '{}' succeeded with dataSourceId: {}", dataTypeName, dsId);
                    }
                    return result;
                }
            } catch (WebClientResponseException e) {
                int sc = e.getStatusCode().value();
                if (sc >= 400 && sc < 500) {
                    lastException = e;
                    if (dsId != null) {
                        log.debug("Fit '{}' with {} failed ({}); trying next source", dataTypeName, dsId, sc);
                    }
                    continue;
                }
                throw e;  // 5xx or other error — don't retry
            }
        }
        // If we exhausted sources, throw the last exception if any
        if (lastException != null) throw lastException;
        // Return empty result if no sources worked
        return objectMapper.readTree("{\"bucket\":[]}");
    }

    /**
     * Try the request against a derived/merged data source first (matches what the Fit
     * app shows). If Google rejects that specific source (4xx — typically the user's
     * account doesn't have that exact stream populated), retry with dataTypeName only
     * so we still get *some* value instead of zero.
     */
    private JsonNode aggregateWithFallback(String accessToken, String dataTypeName,
                                           String dataSourceId, long bucketMillis) throws Exception {
        if (dataSourceId == null) {
            return aggregate(accessToken, dataTypeName, null, bucketMillis);
        }
        try {
            return aggregate(accessToken, dataTypeName, dataSourceId, bucketMillis);
        } catch (WebClientResponseException e) {
            int sc = e.getStatusCode().value();
            if (sc >= 400 && sc < 500) {
                log.warn("Fit '{}' with derived source failed ({}); retrying without dataSourceId. Body: {}",
                        dataTypeName, sc, e.getResponseBodyAsString());
                return aggregate(accessToken, dataTypeName, null, bucketMillis);
            }
            throw e;
        }
    }

    /**
     * Aggregate against a specific derived data source if provided — that's how we get
     * the same "estimated/merged" numbers the Google Fit app shows. If dataSourceId is
     * null we fall back to dataTypeName-only (raw stream).
     */
    private JsonNode aggregate(String accessToken, String dataTypeName,
                               String dataSourceId, long bucketMillis) throws Exception {
        LocalDate today = LocalDate.now();
        long startMs = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long endMs = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();

        String aggregateBy = dataSourceId == null
                ? "{\"dataTypeName\":\"" + dataTypeName + "\"}"
                : "{\"dataTypeName\":\"" + dataTypeName + "\","
                        + "\"dataSourceId\":\"" + dataSourceId + "\"}";

        String body = "{"
                + "\"aggregateBy\":[" + aggregateBy + "],"
                + "\"bucketByTime\":{\"durationMillis\":" + bucketMillis + "},"
                + "\"startTimeMillis\":" + startMs + ","
                + "\"endTimeMillis\":" + endMs
                + "}";

        try {
            String response = webClient.post()
                    .uri(fitBaseUrl + "/users/me/dataset:aggregate")
                    .header("Authorization", "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(20));
            return objectMapper.readTree(response);
        } catch (WebClientResponseException e) {
            // Re-throw so aggregateWithFallback can branch on status; preserve body for logs.
            log.debug("Fit aggregate {} failed: {} body={}",
                    dataTypeName, e.getStatusCode(), e.getResponseBodyAsString());
            throw e;
        }
    }

    private static Integer firstIntVal(JsonNode root) {
        JsonNode buckets = root.path("bucket");
        if (!buckets.isArray()) return null;
        int total = 0;
        boolean any = false;
        for (JsonNode bucket : buckets) {
            JsonNode points = bucket.path("dataset").path(0).path("point");
            if (points.isArray()) {
                for (JsonNode point : points) {
                    int v = point.path("value").path(0).path("intVal").asInt(0);
                    total += v;
                    any = true;
                }
            }
        }
        return any ? total : null;
    }

    private static Double firstFpVal(JsonNode root) {
        JsonNode buckets = root.path("bucket");
        if (!buckets.isArray()) return null;
        double total = 0.0;
        boolean any = false;
        for (JsonNode bucket : buckets) {
            JsonNode points = bucket.path("dataset").path(0).path("point");
            if (points.isArray()) {
                for (JsonNode point : points) {
                    double v = point.path("value").path(0).path("fpVal").asDouble(0.0);
                    total += v;
                    any = true;
                }
            }
        }
        return any ? total : null;
    }

    // -------------------- Persist Activity row --------------------

    public Activity saveActivity(Patient patient, Map<String, Object> activityData) {
        LocalDate today = LocalDate.now();
        Optional<Activity> existing =
                activityRepository.findByPatientIdAndDataDate(patient.getId(), today);

        Activity activity = existing.orElseGet(() -> Activity.builder()
                .patient(patient)
                .dataDate(today)
                .build());

        Object steps = activityData.get("steps");
        Object hr = activityData.get("heart_rate");
        Object cal = activityData.get("calories");
        Object dist = activityData.get("distance_km");
        Object am = activityData.get("active_minutes");
        if (steps instanceof Integer s) activity.setSteps(s);
        if (hr instanceof Integer h) activity.setHeartRate(h);
        if (cal instanceof Integer c) activity.setCaloriesBurned(c);
        if (dist instanceof Double d) activity.setDistanceKm(d);
        if (am instanceof Integer m) activity.setActiveMinutes(m);
        activity.setLastSyncedAt(Instant.now());

        return activityRepository.save(activity);
    }

    /** End-to-end: refresh-or-use stored token, pull all metrics, save Activity, return it. */
    public Activity syncForPatient(Patient patient) throws Exception {
        String accessToken = getFreshAccessToken(patient);
        Map<String, Object> data = fetchTodayActivities(accessToken);
        return saveActivity(patient, data);
    }

    // -------------------- helpers --------------------

    private static String buildFormData(Map<String, String> params) {
        return params.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                        + "="
                        + URLEncoder.encode(
                                e.getValue() == null ? "" : e.getValue(),
                                StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
