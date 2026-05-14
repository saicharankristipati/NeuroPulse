package com.lastmile.service;

import com.lastmile.domain.CheckIn;
import com.lastmile.domain.Direction;
import com.lastmile.domain.Message;
import com.lastmile.domain.Mood;
import com.lastmile.domain.Notification;
import com.lastmile.domain.Patient;
import com.lastmile.domain.RiskLevel;
import com.lastmile.dto.GeminiAnalysis;
import com.lastmile.repository.CheckInRepository;
import com.lastmile.repository.MessageRepository;
import com.lastmile.repository.NotificationRepository;
import com.lastmile.repository.PatientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CheckInOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(CheckInOrchestrator.class);

    private final PatientRepository patientRepository;
    private final MessageRepository messageRepository;
    private final CheckInRepository checkInRepository;
    private final NotificationRepository notificationRepository;
    private final GeminiService geminiService;
    private final GroqService groqService;
    private final TwilioService twilioService;

    public CheckInOrchestrator(PatientRepository patientRepository,
                               MessageRepository messageRepository,
                               CheckInRepository checkInRepository,
                               NotificationRepository notificationRepository,
                               GeminiService geminiService,
                               GroqService groqService,
                               TwilioService twilioService) {
        this.patientRepository = patientRepository;
        this.messageRepository = messageRepository;
        this.checkInRepository = checkInRepository;
        this.notificationRepository = notificationRepository;
        this.geminiService = geminiService;
        this.groqService = groqService;
        this.twilioService = twilioService;
    }

    /**
     * Handle one inbound WhatsApp message end-to-end:
     *   1. find/create patient with normalized phone
     *   2. persist inbound message with original body (+ voice/language metadata)
     *   3. call Gemini/Groq with expanded body (button responses expanded to full text)
     *   4. persist the CheckIn and the outbound AI reply
     *   5. send the AI reply back via Twilio
     */
    @Transactional
    public void handleInbound(String normalizedPhone,
                              String profileName,
                              String expandedBody,
                              String originalBody,
                              String inboundSid,
                              boolean isVoiceNote,
                              String mediaUrl,
                              String mediaType,
                              String detectedLanguage) {
        Patient patient = patientRepository.findByPhoneNumber(normalizedPhone)
                .orElseGet(() -> {
                    log.info("Creating new patient record for {}", normalizedPhone);
                    String patientName = profileName;
                    if (patientName == null || patientName.isBlank()) {
                        patientName = "Patient " + normalizedPhone.substring(normalizedPhone.length() - 4);
                    }
                    return patientRepository.save(Patient.builder()
                            .name(patientName)
                            .phoneNumber(normalizedPhone)
                            .build());
                });

        // Save ORIGINAL body (what patient typed: "1", "2", etc.)
        // Also save voice metadata if present
        Message inboundMessage = Message.builder()
                .patient(patient)
                .direction(Direction.IN)
                .body(originalBody)
                .twilioSid(inboundSid)
                .voiceNote(isVoiceNote)
                .mediaUrl(mediaUrl)
                .mediaType(mediaType)
                .detectedLanguage(detectedLanguage)
                .build();
        messageRepository.save(inboundMessage);

        // Special trigger: "Good morning Maya" → rich morning check-in
        if (isGoodMorningTrigger(originalBody)) {
            String morningReply = buildMorningMessage(patient.getName());
            checkInRepository.save(CheckIn.builder()
                    .patient(patient)
                    .mood(Mood.OKAY)
                    .riskLevel(RiskLevel.LOW)
                    .emergencyFlag(false)
                    .flags("")
                    .rawMessage(originalBody)
                    .aiReply(morningReply)
                    .build());
            String sid = twilioService.sendWhatsApp(normalizedPhone, morningReply);
            messageRepository.save(Message.builder()
                    .patient(patient)
                    .direction(Direction.OUT)
                    .body(morningReply)
                    .twilioSid(sid)
                    .detectedLanguage("en")
                    .build());
            log.info("Good morning trigger fired for {}", patient.getName());
            return;
        }

        List<CheckIn> recent = checkInRepository.findRecentByPatient(
                patient.getId(), PageRequest.of(0, 5));

        // Analyze using EXPANDED body
        GeminiAnalysis analysis;
        try {
            analysis = geminiService.analyze(expandedBody, patient.getName(), recent);
            log.info("AI response from: Gemini");
        } catch (Exception e) {
            log.warn("Gemini failed ({}), falling back to Groq", e.getMessage());
            try {
                analysis = groqService.analyze(expandedBody, patient.getName(), recent);
                log.info("AI response from: Groq");
            } catch (Exception e2) {
                log.error("Groq also failed ({}), using stub fallback", e2.getMessage());
                analysis = GeminiAnalysis.fallback(
                        "Thanks for your message. I'm having trouble right now. "
                                + "If urgent, please call your caregiver or 112.");
            }
        }

        String buttonType = getButtonType(analysis.reply(), originalBody);
        if (Boolean.TRUE.equals(analysis.emergencyFlag())) {
            buttonType = "NONE";
        }
        // Don't add buttons if the original message was a failed voice note
        if (originalBody != null && originalBody.contains("[Voice note received")) {
            buttonType = "NONE";
        }
        String finalReply = formatWithButtons(analysis.reply(), buttonType);

        CheckIn checkIn = CheckIn.builder()
                .patient(patient)
                .painScore(analysis.painScore())
                .mood(analysis.mood())
                .riskLevel(analysis.riskLevel() == null ? RiskLevel.LOW : analysis.riskLevel())
                .emergencyFlag(Boolean.TRUE.equals(analysis.emergencyFlag()))
                .flags(analysis.flags() == null ? "" : String.join(",", analysis.flags()))
                .caregiverTip(analysis.caregiverTip())
                .rawMessage(expandedBody)
                .aiReply(finalReply)
                .build();
        checkInRepository.save(checkIn);

        String outboundSid = twilioService.sendWhatsApp(normalizedPhone, finalReply);

        String outboundLanguage = detectedLanguage != null ? detectedLanguage : analysis.detectedLanguage();
        messageRepository.save(Message.builder()
                .patient(patient)
                .direction(Direction.OUT)
                .body(finalReply)
                .twilioSid(outboundSid)
                .detectedLanguage(outboundLanguage)
                .build());

        if (checkIn.isEmergencyFlag()) {
            log.warn("EMERGENCY flagged for patient {} ({}): flags={}",
                    patient.getId(), patient.getPhoneNumber(), checkIn.getFlags());
        }

        sendCaregiverAlertIfNeeded(patient, analysis);
    }

    private void sendCaregiverAlertIfNeeded(Patient patient, GeminiAnalysis analysis) {
        RiskLevel risk = analysis.riskLevel();
        boolean isEmergency = Boolean.TRUE.equals(analysis.emergencyFlag());
        Integer painScore = analysis.painScore();

        boolean isHigh = isEmergency
                || risk == RiskLevel.HIGH
                || (painScore != null && painScore >= 7);
        boolean isMedium = !isHigh && (risk == RiskLevel.MEDIUM
                || (painScore != null && painScore >= 5));

        // Nothing concerning → no alert, no notification
        if (!isHigh && !isMedium) return;

        // Fallback caregiver tip when the AI didn't populate one — never silently skip.
        String tip = (analysis.caregiverTip() == null || analysis.caregiverTip().isBlank())
                ? defaultCaregiverTip(patient, analysis, isHigh)
                : analysis.caregiverTip();

        String flagsStr = analysis.flags() == null || analysis.flags().isEmpty()
                ? "" : String.join(", ", analysis.flags());

        String caregiverMsg;
        String notifTitle;
        String notifLevel;
        if (isHigh) {
            caregiverMsg = "🚨 *URGENT — NeuroPulse Alert*\n"
                    + "Patient: " + patient.getName() + "\n\n"
                    + "⚠️ " + tip + "\n\n"
                    + (painScore != null ? "Pain: " + painScore + "/10\n" : "")
                    + (flagsStr.isBlank() ? "" : "Flags: " + flagsStr + "\n")
                    + "Risk: 🔴 HIGH\n\n"
                    + "Please check on " + patient.getName() + " immediately or call 112. 🏥";
            notifTitle = "🚨 HIGH risk — " + patient.getName();
            notifLevel = "CRITICAL";
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append("💛 *NeuroPulse Daily Update*\n")
                    .append("Patient: ").append(patient.getName()).append("\n\n")
                    .append("📋 ").append(tip).append("\n\n");
            if (painScore != null) sb.append("Pain: ").append(painScore).append("/10\n");
            if (analysis.mood() != null) sb.append("Mood: ").append(analysis.mood()).append("\n");
            sb.append("Risk: 🟡 MEDIUM\n\n").append("Reply if you have questions. 🙏");
            caregiverMsg = sb.toString();
            notifTitle = "💛 MEDIUM risk — " + patient.getName();
            notifLevel = "MEDIUM";
        }

        // Always create the dashboard notification, even if caregiver phone is missing —
        // the bell icon is the secondary signal so clinicians never miss a HIGH check-in.
        try {
            String notifBody = tip + (flagsStr.isBlank() ? "" : " (flags: " + flagsStr + ")");
            notificationRepository.save(Notification.builder()
                    .patient(patient)
                    .title(notifTitle)
                    .message(notifBody)
                    .level(notifLevel)
                    .notificationType("ALERT")
                    .read(false)
                    .build());
        } catch (Exception e) {
            log.warn("Failed to persist alert notification for {}: {}", patient.getName(), e.getMessage());
        }

        // WhatsApp the caregiver only if a phone is on file
        if (patient.getCaregiverPhone() == null || patient.getCaregiverPhone().isBlank()) {
            log.info("No caregiver phone on file for {} — skipping WhatsApp alert (notification still saved)",
                    patient.getName());
            return;
        }

        String cgPhone = toWhatsAppFormat(patient.getCaregiverPhone());
        try {
            twilioService.sendWhatsApp(cgPhone, caregiverMsg);
            log.info("Sent caregiver alert ({}) to {} for patient {}", notifLevel, cgPhone, patient.getName());
        } catch (Exception e) {
            log.warn("Failed to send caregiver alert to {}: {}", cgPhone, e.getMessage());
        }
    }

    private static String defaultCaregiverTip(Patient patient, GeminiAnalysis analysis, boolean isHigh) {
        Integer pain = analysis.painScore();
        String name = patient.getName();
        if (Boolean.TRUE.equals(analysis.emergencyFlag())) {
            return name + " reported a possible emergency. Reach them immediately and "
                    + "call 112 if needed.";
        }
        if (isHigh) {
            return name + " reported severe symptoms"
                    + (pain != null ? " (pain " + pain + "/10)" : "")
                    + ". Please check on them right away and consider contacting their clinician.";
        }
        return name + " has worsening signs"
                + (pain != null ? " (pain " + pain + "/10)" : "")
                + ". A short check-in call would help today.";
    }

    private static String toWhatsAppFormat(String phone) {
        if (phone == null) return null;
        String s = phone.trim().replaceAll("\\s+", "");
        if (s.startsWith("whatsapp:")) return s;
        if (s.startsWith("+")) return "whatsapp:" + s;
        return "whatsapp:+" + s;
    }

    private String getButtonType(String aiReply, String inboundBody) {
        if (aiReply == null) return "NONE";
        String lower = aiReply.toLowerCase();

        // Don't add buttons if this is a fallback/error response
        if (lower.contains("sorry") || lower.contains("voice note")) {
            return "NONE";
        }

        // The morning scheduler is the canonical place for the 1/2/3 mood-check buttons.
        // For an ad-hoc inbound (esp. a bare greeting like "Hello"), reply naturally
        // without stapling buttons onto every "How are you feeling?" — Maya should
        // sound like a person, not a form.
        if (isBareGreeting(inboundBody)) return "NONE";

        if ((lower.contains("pain") || lower.contains("headache"))
                && (lower.contains("rate") || lower.contains("scale") || lower.contains("1-10")))
            return "PAIN_SCALE";

        if (lower.contains("medication") && lower.contains("?"))
            return "MEDICATION";

        if (lower.contains("fall") && lower.contains("?"))
            return "FALLS";

        return "NONE";
    }

    private static boolean isBareGreeting(String body) {
        if (body == null) return false;
        String s = body.trim().toLowerCase();
        if (s.isEmpty() || s.length() > 40) return false;
        // Strip trailing punctuation/emoji-ish chars
        s = s.replaceAll("[!?.,…\\s]+$", "");
        return s.equals("hello") || s.equals("hi") || s.equals("hey")
                || s.equals("hii") || s.equals("hiii") || s.equals("hellooo")
                || s.startsWith("hello maya") || s.startsWith("hi maya") || s.startsWith("hey maya")
                || s.equals("good morning") || s.equals("good evening") || s.equals("good afternoon")
                || s.equals("namaste") || s.equals("namaskar") || s.equals("hola")
                || s.equals("yo") || s.equals("howdy");
    }

    private static boolean isGoodMorningTrigger(String body) {
        if (body == null) return false;
        return body.trim().equalsIgnoreCase("good morning maya");
    }

    private static String buildMorningMessage(String patientName) {
        String first = patientName != null ? patientName.split(" ")[0] : "there";
        return "Good morning " + first + "! 🌟\n\n"
                + "Hope you slept well last night.\n\n"
                + "Today's focus:\n"
                + "🧠 Memory exercise — 15 mins\n"
                + "🏃 Gentle walk — 20 mins\n"
                + "Also, don't forget to take your medicine! 💊\n\n"
                + "How are you feeling right now?\n"
                + "Reply with:\n"
                + "1️⃣ Great 😊\n"
                + "2️⃣ Okay 🙂\n"
                + "3️⃣ Not so good 😔";
    }

    private String formatWithButtons(String aiReply, String buttonType) {
        if ("NONE".equals(buttonType)) return aiReply;

        return switch (buttonType) {
            case "MOOD_CHECK" -> aiReply + "\n\n" +
                    "You can reply with:\n" +
                    "1️⃣ Feeling good\n" +
                    "2️⃣ Not great today\n" +
                    "3️⃣ Need help urgently";
            case "PAIN_SCALE" -> aiReply + "\n\n" +
                    "Rate your pain:\n" +
                    "1️⃣ Mild (1-3)\n" +
                    "2️⃣ Moderate (4-6)\n" +
                    "3️⃣ Severe (7-9)\n" +
                    "4️⃣ Worst possible (10)";
            case "MEDICATION" -> aiReply + "\n\n" +
                    "Reply:\n" +
                    "1️⃣ Yes, took all meds ✅\n" +
                    "2️⃣ Missed some ❌";
            case "FALLS" -> aiReply + "\n\n" +
                    "Reply:\n" +
                    "1️⃣ No falls today ✅\n" +
                    "2️⃣ Yes, I fell ⚠️";
            default -> aiReply;
        };
    }
}
