package com.lastmile.controller;

import com.lastmile.domain.Activity;
import com.lastmile.domain.Patient;
import com.lastmile.repository.ActivityRepository;
import com.lastmile.repository.PatientRepository;
import com.lastmile.service.GoogleFitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/patients/{id}/activity")
public class ActivityController {

    private static final Logger log = LoggerFactory.getLogger(ActivityController.class);

    private final PatientRepository patientRepository;
    private final ActivityRepository activityRepository;
    private final GoogleFitService googleFitService;

    public ActivityController(PatientRepository patientRepository,
                              ActivityRepository activityRepository,
                              GoogleFitService googleFitService) {
        this.patientRepository = patientRepository;
        this.activityRepository = activityRepository;
        this.googleFitService = googleFitService;
    }

    /** Today's activity for a patient, plus a {@code connected} flag the dashboard uses to decide button state. */
    @GetMapping
    public ResponseEntity<?> getPatientActivity(@PathVariable Long id) {
        Optional<Patient> patient = patientRepository.findById(id);
        if (patient.isEmpty()) return ResponseEntity.notFound().build();

        boolean connected = googleFitService.isConnected(id);
        Optional<Activity> activity =
                activityRepository.findByPatientIdAndDataDate(id, LocalDate.now());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("connected", connected);
        if (activity.isEmpty()) {
            body.put("status", "no_data_today");
            body.put("message", connected
                    ? "Connected to Google Fit, but no sample synced for today yet."
                    : "Connect Google Fit to start syncing steps and heart rate.");
            return ResponseEntity.ok(body);
        }
        Activity a = activity.get();
        body.put("status", "ok");
        body.put("patient_name", patient.get().getName());
        body.put("steps", a.getSteps());
        body.put("heart_rate", a.getHeartRate());
        body.put("distance_km", a.getDistanceKm());
        body.put("active_minutes", a.getActiveMinutes());
        body.put("calories_burned", a.getCaloriesBurned());
        body.put("date", a.getDataDate());
        body.put("synced_at", a.getLastSyncedAt());
        return ResponseEntity.ok(body);
    }

    /**
     * Force a fresh pull from Google Fit using the stored OAuth token.
     * Returns 412 PRECONDITION_FAILED if the patient never connected — the dashboard
     * uses that as the signal to redirect to the OAuth login flow.
     */
    @PostMapping("/sync")
    public ResponseEntity<?> syncActivity(@PathVariable Long id) {
        Optional<Patient> patient = patientRepository.findById(id);
        if (patient.isEmpty()) return ResponseEntity.notFound().build();
        if (!googleFitService.isConnected(id)) {
            return ResponseEntity.status(412).body(Map.of(
                    "error", "not_connected",
                    "message", "Patient has not connected Google Fit yet."));
        }
        try {
            Activity saved = googleFitService.syncForPatient(patient.get());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "ok");
            body.put("steps", saved.getSteps());
            body.put("heart_rate", saved.getHeartRate());
            body.put("distance_km", saved.getDistanceKm());
            body.put("active_minutes", saved.getActiveMinutes());
            body.put("calories_burned", saved.getCaloriesBurned());
            body.put("synced_at", saved.getLastSyncedAt());
            return ResponseEntity.ok(body);
        } catch (IllegalStateException ise) {
            // refresh_token missing or expired beyond recovery — re-consent needed.
            log.warn("Sync needs re-consent for patient {}: {}", id, ise.getMessage());
            return ResponseEntity.status(412).body(Map.of(
                    "error", "reauth_required",
                    "message", ise.getMessage()));
        } catch (Exception e) {
            log.error("Activity sync failed for patient {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(502).body(Map.of(
                    "error", "sync_failed",
                    "message", e.getMessage() == null ? "" : e.getMessage()));
        }
    }

    /** Last 7 days of activity. */
    @GetMapping("/trend")
    public ResponseEntity<?> getActivityTrend(@PathVariable Long id) {
        if (patientRepository.findById(id).isEmpty()) return ResponseEntity.notFound().build();

        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(6);
        List<Activity> activities = activityRepository
                .findByPatientIdAndDataDateBetweenOrderByDataDateAsc(id, start, end);

        List<Map<String, Object>> trend = activities.stream()
                .map(a -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("date", a.getDataDate().toString());
                    row.put("steps", a.getSteps() == null ? 0 : a.getSteps());
                    row.put("heart_rate", a.getHeartRate() == null ? 0 : a.getHeartRate());
                    row.put("active_minutes", a.getActiveMinutes() == null ? 0 : a.getActiveMinutes());
                    return row;
                })
                .toList();

        return ResponseEntity.ok(Map.of("data", trend, "count", trend.size()));
    }
}
