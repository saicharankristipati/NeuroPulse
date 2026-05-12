package com.lastmile.scheduler;

import com.lastmile.domain.GoogleFitToken;
import com.lastmile.domain.Patient;
import com.lastmile.repository.GoogleFitTokenRepository;
import com.lastmile.service.GoogleFitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Periodically pulls latest Fit metrics for every patient that has connected Google Fit.
 * Cadence is configurable via {@code scheduler.googlefit.interval.minutes} (default 15).
 * Each tick refreshes the access token via {@code refresh_token} if expired,
 * then upserts today's Activity row.
 */
@Component
public class GoogleFitSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(GoogleFitSyncScheduler.class);

    private final GoogleFitTokenRepository tokenRepository;
    private final GoogleFitService googleFitService;
    private final boolean enabled;

    public GoogleFitSyncScheduler(GoogleFitTokenRepository tokenRepository,
                                  GoogleFitService googleFitService,
                                  @Value("${scheduler.googlefit.enabled:true}") boolean enabled) {
        this.tokenRepository = tokenRepository;
        this.googleFitService = googleFitService;
        this.enabled = enabled;
    }

    /**
     * fixedDelayString resolves the property at startup. Default 15 min in production;
     * for demos lower it to 1-2 minutes via {@code scheduler.googlefit.interval.minutes=2}.
     */
    @Scheduled(fixedDelayString = "${scheduler.googlefit.interval.ms:#{15 * 60 * 1000}}")
    public void syncAllConnectedPatients() {
        if (!enabled) return;
        List<GoogleFitToken> tokens = tokenRepository.findAll();
        if (tokens.isEmpty()) return;

        log.info("Google Fit auto-sync tick — {} connected patient(s)", tokens.size());
        int ok = 0;
        int failed = 0;
        for (GoogleFitToken token : tokens) {
            Patient patient = token.getPatient();
            if (patient == null) continue;
            try {
                googleFitService.syncForPatient(patient);
                ok++;
            } catch (Exception e) {
                failed++;
                log.warn("Auto-sync failed for patient {}: {}", patient.getId(), e.getMessage());
            }
        }
        log.info("Google Fit auto-sync done — ok={}, failed={}", ok, failed);
    }
}
