package com.lastmile.controller;

import com.lastmile.domain.Patient;
import com.lastmile.dto.CheckInDto;
import com.lastmile.dto.MessageDto;
import com.lastmile.dto.PatientRegistrationRequest;
import com.lastmile.dto.PatientSummaryDto;
import com.lastmile.dto.ReturnToWorkScoreDto;
import com.lastmile.repository.CheckInRepository;
import com.lastmile.repository.MessageRepository;
import com.lastmile.repository.PatientRepository;
import com.lastmile.service.ReturnToWorkService;
import com.lastmile.service.TwilioService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/patients")
public class PatientController {

    private static final Logger log = LoggerFactory.getLogger(PatientController.class);

    private final PatientRepository patientRepository;
    private final CheckInRepository checkInRepository;
    private final MessageRepository messageRepository;
    private final TwilioService twilioService;
    private final ReturnToWorkService returnToWorkService;

    public PatientController(PatientRepository patientRepository,
                             CheckInRepository checkInRepository,
                             MessageRepository messageRepository,
                             TwilioService twilioService,
                             ReturnToWorkService returnToWorkService) {
        this.patientRepository = patientRepository;
        this.checkInRepository = checkInRepository;
        this.messageRepository = messageRepository;
        this.twilioService = twilioService;
        this.returnToWorkService = returnToWorkService;
    }

    @GetMapping
    public List<PatientSummaryDto> list() {
        return patientRepository.findAll().stream()
                .map(p -> PatientSummaryDto.from(
                        p,
                        checkInRepository.findTopByPatientIdOrderByCreatedAtDesc(p.getId())
                                .map(CheckInDto::from)
                                .orElse(null)))
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<PatientSummaryDto> get(@PathVariable Long id) {
        return patientRepository.findById(id)
                .map(p -> ResponseEntity.ok(PatientSummaryDto.from(
                        p,
                        checkInRepository.findTopByPatientIdOrderByCreatedAtDesc(p.getId())
                                .map(CheckInDto::from)
                                .orElse(null))))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/checkins")
    public ResponseEntity<List<CheckInDto>> checkins(@PathVariable Long id) {
        if (!patientRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        List<CheckInDto> dtos = checkInRepository
                .findByPatientIdOrderByCreatedAtDesc(id).stream()
                .map(CheckInDto::from)
                .toList();
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/{id}/return-to-work-score")
    public ResponseEntity<ReturnToWorkScoreDto> returnToWorkScore(@PathVariable Long id) {
        if (!patientRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        var checkIns = checkInRepository.findByPatientIdOrderByCreatedAtDesc(id);
        return ResponseEntity.ok(returnToWorkService.calculateScore(checkIns));
    }

    @GetMapping("/{id}/messages")
    public ResponseEntity<List<MessageDto>> messages(@PathVariable Long id) {
        if (!patientRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        List<MessageDto> dtos = messageRepository
                .findByPatientIdOrderByCreatedAtDesc(id).stream()
                .map(MessageDto::from)
                .toList();
        return ResponseEntity.ok(dtos);
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody PatientRegistrationRequest request) {
        String normalizedPhone = normalizeWhatsAppNumber(request.phoneNumber());

        if (patientRepository.existsByPhoneNumber(normalizedPhone)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Patient with this number already exists"));
        }

        Patient saved = patientRepository.save(Patient.builder()
                .name(request.name().trim())
                .phoneNumber(normalizedPhone)
                .caregiverPhone(blankToNull(request.caregiverPhone()))
                .dischargeDate(request.dischargeDate())
                .build());

        log.info("Registered patient id={} phone={}", saved.getId(), saved.getPhoneNumber());

        sendWelcomeMessages(saved);

        return ResponseEntity
                .created(URI.create("/api/patients/" + saved.getId()))
                .body(PatientSummaryDto.from(saved, null));
    }

    private void sendWelcomeMessages(Patient patient) {
        String patientWelcome = "👋 Hi " + patient.getName()
                + "! I'm Maya from NeuroPulse — your AI care companion after discharge. 💛\n\n"
                + "I'll check in with you daily to help with your recovery. "
                + "You can text me anytime — just tell me how you're feeling!\n\n"
                + "Let's start: How are you feeling today? 😊\n\n"
                + "You can reply with:\n"
                + "1️⃣ Feeling good\n"
                + "2️⃣ Not great today\n"
                + "3️⃣ Need help urgently";

        try {
            twilioService.sendWhatsApp(patient.getPhoneNumber(), patientWelcome);
        } catch (Exception e) {
            log.warn("Could not send patient welcome to {}: {}", patient.getPhoneNumber(), e.getMessage());
        }

        String cgPhone = patient.getCaregiverPhone();
        if (cgPhone != null && !cgPhone.isBlank()) {
            String caregiverWelcome = "👋 Hello! You've been registered as a caregiver for "
                    + patient.getName() + " on NeuroPulse — Last Mile Discharge Navigator. 💛\n\n"
                    + "You'll receive:\n"
                    + "• Daily health updates about " + patient.getName() + "\n"
                    + "• Care tips and recommendations\n"
                    + "• 🚨 Urgent alerts if anything concerning is detected\n\n"
                    + "Reply anytime if you have questions. We're here to support you both! 🙏";

            String normalizedCgPhone = toWhatsAppFormat(cgPhone);
            try {
                twilioService.sendWhatsApp(normalizedCgPhone, caregiverWelcome);
            } catch (Exception e) {
                log.warn("Could not send caregiver welcome to {}: {}", normalizedCgPhone, e.getMessage());
            }
        }
    }

    private static String toWhatsAppFormat(String phone) {
        if (phone == null) return null;
        String s = phone.trim().replaceAll("\\s+", "");
        if (s.startsWith("whatsapp:")) return s;
        if (s.startsWith("+")) return "whatsapp:" + s;
        return "whatsapp:+" + s;
    }

    @PutMapping("/{id}/caregiver")
    public ResponseEntity<?> updateCaregiver(@PathVariable Long id,
                                             @RequestBody Map<String, String> body) {
        Patient patient = patientRepository.findById(id)
                .orElse(null);
        if (patient == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Patient not found"));
        }

        String newPhone = blankToNull(body.get("caregiverPhone"));
        if (newPhone != null && !newPhone.startsWith("+") && !newPhone.startsWith("whatsapp:")) {
            newPhone = "+" + newPhone;
        }

        patient.setCaregiverPhone(newPhone);
        patientRepository.save(patient);

        log.info("Updated caregiver phone for patient id={} to {}", id, newPhone);

        return ResponseEntity.ok(Map.of(
                "status", "updated",
                "caregiverPhone", newPhone != null ? newPhone : "removed"
        ));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!patientRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        messageRepository.deleteByPatientId(id);
        checkInRepository.deleteByPatientId(id);
        patientRepository.deleteById(id);
        log.info("Deleted patient id={} and all related check-ins/messages", id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Normalize to Twilio WhatsApp format "whatsapp:+<digits>":
     *   "whatsapp:+15551234567"  -> unchanged
     *   "+15551234567"           -> "whatsapp:+15551234567"
     *   "+91 98765 43210"        -> "whatsapp:+919876543210"
     *   "15551234567"            -> "whatsapp:+15551234567"
     */
    private static String normalizeWhatsAppNumber(String raw) {
        String s = raw.trim().replaceAll("\\s+", "");
        if (s.startsWith("whatsapp:")) {
            return s;
        }
        if (s.startsWith("+")) {
            return "whatsapp:" + s;
        }
        return "whatsapp:+" + s;
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
