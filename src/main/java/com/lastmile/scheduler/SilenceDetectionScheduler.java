package com.lastmile.scheduler;

import com.lastmile.domain.Direction;
import com.lastmile.domain.Message;
import com.lastmile.domain.Notification;
import com.lastmile.domain.Patient;
import com.lastmile.repository.MessageRepository;
import com.lastmile.repository.NotificationRepository;
import com.lastmile.repository.PatientRepository;
import com.lastmile.service.TwilioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
public class SilenceDetectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(SilenceDetectionScheduler.class);

    private final PatientRepository patientRepository;
    private final MessageRepository messageRepository;
    private final NotificationRepository notificationRepository;
    private final TwilioService twilioService;

    private final boolean enabled;
    private final int tier1DelayMinutes;
    private final int tier2DelayMinutes;
    private final int tier3DelayMinutes;

    public SilenceDetectionScheduler(PatientRepository patientRepository,
                                     MessageRepository messageRepository,
                                     NotificationRepository notificationRepository,
                                     TwilioService twilioService,
                                     @Value("${scheduler.silence.enabled:true}") boolean enabled,
                                     @Value("${scheduler.silence.tier1.delay.minutes:120}") int tier1DelayMinutes,
                                     @Value("${scheduler.silence.tier2.delay.minutes:120}") int tier2DelayMinutes,
                                     @Value("${scheduler.silence.tier3.delay.minutes:60}") int tier3DelayMinutes) {
        this.patientRepository = patientRepository;
        this.messageRepository = messageRepository;
        this.notificationRepository = notificationRepository;
        this.twilioService = twilioService;
        this.enabled = enabled;
        this.tier1DelayMinutes = tier1DelayMinutes;
        this.tier2DelayMinutes = tier2DelayMinutes;
        this.tier3DelayMinutes = tier3DelayMinutes;
    }

    @Scheduled(fixedDelay = 60_000L)
    public void detectSilence() {
        if (!enabled) return;
        try {
            for (Patient patient : patientRepository.findAll()) {
                checkSilenceStatus(patient);
            }
        } catch (Exception e) {
            log.error("Silence detection error: {}", e.getMessage(), e);
        }
    }

    private void checkSilenceStatus(Patient patient) {
        // Silence is anchored ONLY to today's morning check-in prompt.
        // We never escalate just because the patient hasn't replied to a normal AI reply —
        // that path causes false-positive caregiver alerts on app restart.
        Instant startOfDay = LocalDate.now(ZoneId.systemDefault())
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant();

        List<Message> outboundToday = messageRepository
                .findByPatientIdAndCreatedAtAfterOrderByCreatedAtDesc(patient.getId(), startOfDay)
                .stream()
                .filter(m -> m.getDirection() == Direction.OUT)
                .toList();

        Optional<Message> morningPrompt = outboundToday.stream()
                .filter(m -> isMorningCheckInBody(m.getBody()))
                .min(Comparator.comparing(Message::getCreatedAt)); // earliest morning prompt today

        // No morning prompt today → don't run silence detection at all
        if (morningPrompt.isEmpty()) return;

        Instant outboundAt = morningPrompt.get().getCreatedAt();

        // Patient replied any time after the morning prompt? → engaged, no silence today.
        List<Message> messagesAfter = messageRepository
                .findByPatientIdAndCreatedAtAfterOrderByCreatedAtDesc(patient.getId(), outboundAt);
        boolean patientRepliedAfterOutbound = messagesAfter.stream()
                .anyMatch(m -> m.getDirection() == Direction.IN);
        if (patientRepliedAfterOutbound) return;

        long silentMinutes = Duration.between(outboundAt, Instant.now()).toMinutes();
        // Stale anchor safety — if morning prompt is from very early and we somehow already past
        // a full day's escalation (e.g., app was off all day), don't fire — the day is essentially over.
        if (silentMinutes > 24 * 60) return;

        int tier1At = tier1DelayMinutes;
        int tier2At = tier1DelayMinutes + tier2DelayMinutes;
        int tier3At = tier1DelayMinutes + tier2DelayMinutes + tier3DelayMinutes;

        if (silentMinutes >= tier3At && !alreadyNotifiedToday(patient, 3)) {
            handleSilence(patient, 3);
        } else if (silentMinutes >= tier2At && !alreadyNotifiedToday(patient, 2)) {
            handleSilence(patient, 2);
        } else if (silentMinutes >= tier1At && !alreadyNotifiedToday(patient, 1)) {
            handleSilence(patient, 1);
        }
    }

    private boolean alreadyNotifiedToday(Patient patient, int tier) {
        Instant startOfDay = LocalDate.now(ZoneId.systemDefault())
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant();
        return notificationRepository
                .countByPatientIdAndNotificationTypeAndTierAndCreatedAtAfter(
                        patient.getId(), "SILENCE", tier, startOfDay) > 0;
    }

    private void handleSilence(Patient patient, int tier) {
        String firstName = firstName(patient.getName());
        switch (tier) {
            case 1 -> {
                String msg = "Hey " + firstName + "! 💛 Just checking in — how are you doing? "
                        + "Reply when you get a chance.";
                twilioService.sendWhatsApp(patient.getPhoneNumber(), msg);
                log.info("Silence Tier 1 sent to {}", patient.getName());
                createNotification(patient, "Tier 1 reminder",
                        firstName + " hasn't replied in " + tier1DelayMinutes + " min — gentle nudge sent.",
                        "INFO", 1);
            }
            case 2 -> {
                String msg = "Hi " + firstName + ", we want to make sure you're okay. 🙏 "
                        + "Please reply, or we'll contact your caregiver shortly.";
                twilioService.sendWhatsApp(patient.getPhoneNumber(), msg);
                log.info("Silence Tier 2 sent to {}", patient.getName());
                createNotification(patient, "Tier 2 warning",
                        firstName + " still silent — second nudge sent. Caregiver next.",
                        "MEDIUM", 2);
            }
            case 3 -> {
                String caregiverMsg = "🚨 *Silence Alert — NeuroPulse*\n"
                        + "Patient: " + patient.getName() + "\n\n"
                        + "No response to today's check-ins.\n\n"
                        + "Please check on " + patient.getName() + " immediately. 🏥";
                String cgPhone = patient.getCaregiverPhone();
                if (cgPhone != null && !cgPhone.isBlank()) {
                    try {
                        twilioService.sendWhatsApp(toWhatsAppFormat(cgPhone), caregiverMsg);
                        log.warn("Silence Tier 3 — caregiver escalated for {}", patient.getName());
                    } catch (Exception e) {
                        log.error("Failed to notify caregiver: {}", e.getMessage());
                    }
                } else {
                    log.warn("Tier 3 silence for {} but no caregiver phone on file", patient.getName());
                }
                createNotification(patient, "Silence Alert — Caregiver notified",
                        "No response from " + firstName + " all day. Caregiver has been alerted.",
                        "CRITICAL", 3);
            }
            default -> { /* no-op */ }
        }
    }

    private void createNotification(Patient patient, String title, String message,
                                    String level, int tier) {
        Notification notif = Notification.builder()
                .patient(patient)
                .title(title)
                .message(message)
                .level(level)
                .notificationType("SILENCE")
                .tier(tier)
                .read(false)
                .build();
        notificationRepository.save(notif);
    }

    private static String toWhatsAppFormat(String phone) {
        if (phone == null) return null;
        String s = phone.trim().replaceAll("\\s+", "");
        if (s.startsWith("whatsapp:")) return s;
        if (s.startsWith("+")) return "whatsapp:" + s;
        return "whatsapp:+" + s;
    }

    private static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "there";
        String trimmed = fullName.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }

    /**
     * The morning scheduler always opens its outbound with "🌅 Good morning".
     * That marker is what we anchor silence detection on, so we never escalate
     * based on a stale ordinary AI reply left over from a previous session.
     */
    private static boolean isMorningCheckInBody(String body) {
        if (body == null) return false;
        String trimmed = body.trim();
        return trimmed.startsWith("🌅") || trimmed.toLowerCase().startsWith("good morning");
    }
}
