package com.lastmile.scheduler;

import com.lastmile.domain.Patient;
import com.lastmile.repository.PatientRepository;
import com.lastmile.service.TwilioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class MorningCheckInScheduler {

    private static final Logger log = LoggerFactory.getLogger(MorningCheckInScheduler.class);

    private final PatientRepository patientRepository;
    private final TwilioService twilioService;

    private final boolean enabled;
    private final int hour;
    private final int minute;
    private final String timezone;

    // Tracks last morning-send date per patient to avoid double-firing within the same minute
    private final ConcurrentMap<Long, LocalDate> lastSentByPatient = new ConcurrentHashMap<>();

    public MorningCheckInScheduler(PatientRepository patientRepository,
                                   TwilioService twilioService,
                                   @Value("${scheduler.morning.enabled:true}") boolean enabled,
                                   @Value("${scheduler.morning.hour:8}") int hour,
                                   @Value("${scheduler.morning.minute:0}") int minute,
                                   @Value("${scheduler.morning.timezone:Asia/Kolkata}") String timezone) {
        this.patientRepository = patientRepository;
        this.twilioService = twilioService;
        this.enabled = enabled;
        this.hour = hour;
        this.minute = minute;
        this.timezone = timezone;
    }

    @Scheduled(fixedDelay = 60_000L)
    public void runMorningCheckIns() {
        if (!enabled) return;
        try {
            ZoneId zone = ZoneId.of(timezone);
            LocalDateTime now = LocalDateTime.now(zone);

            if (now.getHour() != hour || now.getMinute() != minute) return;

            log.info("Morning check-in scheduler running at {}", now);
            LocalDate today = now.toLocalDate();
            List<Patient> patients = patientRepository.findAll();

            int sent = 0;
            for (Patient patient : patients) {
                LocalDate lastSent = lastSentByPatient.get(patient.getId());
                if (today.equals(lastSent)) continue;
                try {
                    sendMorningMessage(patient);
                    lastSentByPatient.put(patient.getId(), today);
                    sent++;
                } catch (Exception e) {
                    log.error("Morning message failed for {}: {}", patient.getName(), e.getMessage());
                }
            }
            log.info("Morning check-in complete — sent to {}/{} patients", sent, patients.size());
        } catch (Exception e) {
            log.error("Morning scheduler error: {}", e.getMessage(), e);
        }
    }

    private void sendMorningMessage(Patient patient) {
        String firstName = firstName(patient.getName());
        String message = "🌅 Good morning " + firstName + "! How are you feeling today?\n\n"
                + "You can reply with:\n"
                + "1️⃣ Feeling good\n"
                + "2️⃣ Not great today\n"
                + "3️⃣ Need help urgently";
        twilioService.sendWhatsApp(patient.getPhoneNumber(), message);
        log.info("Morning message sent to {}", patient.getName());
    }

    private static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "there";
        String trimmed = fullName.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }
}
