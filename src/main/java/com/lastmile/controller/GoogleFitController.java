package com.lastmile.controller;

import com.lastmile.domain.Activity;
import com.lastmile.domain.Patient;
import com.lastmile.repository.PatientRepository;
import com.lastmile.service.GoogleFitService;
import com.lastmile.service.GoogleFitService.TokenBundle;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Optional;

/**
 * The redirect URI registered in Google Cloud Console for this client is
 * exactly {@code http://localhost:8080} (no path), so the OAuth callback
 * is served at {@code GET /} on the backend.
 *
 * Visiting {@code http://localhost:8080} without OAuth params just bounces
 * the browser to the dashboard ({@code dashboard.base.url}).
 */
@RestController
public class GoogleFitController {

    private static final Logger log = LoggerFactory.getLogger(GoogleFitController.class);

    private final GoogleFitService googleFitService;
    private final PatientRepository patientRepository;
    private final String dashboardBaseUrl;

    public GoogleFitController(GoogleFitService googleFitService,
                               PatientRepository patientRepository,
                               @Value("${dashboard.base.url:http://localhost:5173}") String dashboardBaseUrl) {
        this.googleFitService = googleFitService;
        this.patientRepository = patientRepository;
        this.dashboardBaseUrl = dashboardBaseUrl;
    }

    /** Step 1 — patient clicks "Connect Google Fit" → redirect to Google consent screen. */
    @GetMapping("/oauth/google/login")
    public void googleLogin(@RequestParam(required = false) Long patientId,
                            HttpServletResponse response) throws IOException {
        String state = patientId != null ? patientId.toString() : "0";
        String authUrl = googleFitService.getAuthorizationUrl(state);
        response.sendRedirect(authUrl);
    }

    /**
     * Root handler — doubles as the OAuth callback because the redirect URI
     * registered in Google Cloud Console is the bare host root.
     *
     * <ul>
     *   <li>{@code ?code=...&state=...} → exchange for token, fetch + persist
     *       activity, then redirect to the dashboard patient page.</li>
     *   <li>{@code ?error=...}         → redirect to dashboard with error flag.</li>
     *   <li>No params                  → friendly redirect to the dashboard.</li>
     * </ul>
     */
    @GetMapping("/")
    public void rootOrOauthCallback(@RequestParam(required = false) String code,
                                    @RequestParam(required = false) String state,
                                    @RequestParam(required = false) String error,
                                    HttpServletResponse response) throws IOException {

        if (error != null && !error.isBlank()) {
            log.warn("Google OAuth declined: {}", error);
            response.sendRedirect(dashboardBaseUrl + "/?fitConnected=denied");
            return;
        }
        if (code == null || code.isBlank() || state == null || state.isBlank()) {
            // Plain visit to the backend root — send the user to the dashboard.
            response.sendRedirect(dashboardBaseUrl);
            return;
        }

        try {
            TokenBundle bundle = googleFitService.exchangeCodeForTokens(code);
            Long patientId = Long.parseLong(state);
            Optional<Patient> patientOpt = patientRepository.findById(patientId);
            if (patientOpt.isEmpty()) {
                log.warn("Google Fit callback: patient {} not found", patientId);
                response.sendRedirect(dashboardBaseUrl + "/?fitConnected=unknownPatient");
                return;
            }
            Patient patient = patientOpt.get();

            // Persist the token bundle so future syncs don't need a fresh consent.
            googleFitService.upsertToken(patient, bundle);

            // Initial pull so the dashboard has data immediately.
            Activity saved = googleFitService.syncForPatient(patient);

            log.info("Google Fit connected for {} — steps={}, hr={}, cal={}",
                    patient.getName(), saved.getSteps(), saved.getHeartRate(),
                    saved.getCaloriesBurned());

            response.sendRedirect(dashboardBaseUrl + "/patients/" + patient.getId()
                    + "?fitConnected=ok");
        } catch (NumberFormatException nfe) {
            log.error("Google Fit callback: bad state '{}' (not a patient id)", state);
            response.sendRedirect(dashboardBaseUrl + "/?fitConnected=error");
        } catch (Exception e) {
            log.error("Google Fit OAuth callback failed: {}", e.getMessage(), e);
            response.sendRedirect(dashboardBaseUrl + "/?fitConnected=error");
        }
    }

}
