package com.lastmile.controller;

import com.lastmile.service.CheckInOrchestrator;
import com.lastmile.service.WhisperService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/webhook")
public class WhatsAppWebhookController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookController.class);

    private final CheckInOrchestrator orchestrator;
    private final WhisperService whisperService;

    public WhatsAppWebhookController(CheckInOrchestrator orchestrator,
                                     WhisperService whisperService) {
        this.orchestrator = orchestrator;
        this.whisperService = whisperService;
    }

    private String normalizePhone(String phone) {
        if (phone == null) return null;
        String clean = phone.replace("whatsapp:", "").trim();
        if (!clean.startsWith("+") && clean.matches("\\d{10,15}")) {
            clean = "+" + clean;
        }
        return "whatsapp:" + clean;
    }

    private String expandButtonReply(String body) {
        if (body == null) return body;
        String trimmed = body.trim();

        Map<String, String> expansions = Map.ofEntries(
                Map.entry("1", "Feeling good today"),
                Map.entry("1️⃣", "Feeling good today"),
                Map.entry("2", "Not feeling great today"),
                Map.entry("2️⃣", "Not feeling great today"),
                Map.entry("3", "I need help urgently"),
                Map.entry("3️⃣", "I need help urgently"),
                Map.entry("4", "Pain is worst possible, 10"),
                Map.entry("4️⃣", "Pain is worst possible, 10")
        );

        // Only expand if body is just 1-2 chars
        if (trimmed.length() <= 2 && expansions.containsKey(trimmed)) {
            return expansions.get(trimmed);
        }
        return body;
    }

    @PostMapping(
            value = "/whatsapp",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.APPLICATION_XML_VALUE
    )
    public ResponseEntity<String> receive(
            @RequestParam(value = "From", required = false) String from,
            @RequestParam(value = "Body", required = false) String body,
            @RequestParam(value = "MessageSid", required = false) String messageSid,
            @RequestParam(value = "ProfileName", required = false) String profileName,
            @RequestParam(value = "NumMedia", required = false) String numMedia,
            @RequestParam(value = "MediaUrl0", required = false) String mediaUrl,
            @RequestParam(value = "MediaContentType0", required = false) String mediaType) {

        log.info("Inbound WhatsApp: from={} sid={} body={} numMedia={}", from, messageSid, body, numMedia);

        if (from == null || from.isBlank()) {
            log.warn("Ignoring webhook with missing From");
            return emptyTwimlOk();
        }

        // Detect voice note
        boolean isVoiceNote = numMedia != null && !numMedia.equals("0") &&
                mediaType != null && mediaType.startsWith("audio/");

        String finalBody = body;
        String detectedLanguage = null;

        if (isVoiceNote) {
            log.info("Voice note detected: mediaType={} mediaUrl={}", mediaType, mediaUrl);

            // Attempt transcription
            WhisperService.TranscriptionResult transcription = whisperService.transcribe(mediaUrl);
            if (transcription != null && transcription.text != null && !transcription.text.isBlank()) {
                finalBody = transcription.text;
                detectedLanguage = transcription.language;
                log.info("Voice note transcribed successfully");
            } else {
                finalBody = "[Voice note received - transcription unavailable]";
                log.warn("Voice note transcription failed for sid={}", messageSid);
            }
        }

        if (finalBody == null || finalBody.isBlank()) {
            log.warn("Ignoring webhook with missing Body (and no voice note)");
            return emptyTwimlOk();
        }

        try {
            String normalizedPhone = normalizePhone(from);
            String expandedBody = expandButtonReply(finalBody);
            orchestrator.handleInbound(normalizedPhone, profileName, expandedBody, finalBody,
                    messageSid, isVoiceNote, mediaUrl, mediaType, detectedLanguage);
        } catch (Exception e) {
            log.error("Failed to process inbound message sid={}: {}", messageSid, e.getMessage(), e);
        }

        return emptyTwimlOk();
    }

    private ResponseEntity<String> emptyTwimlOk() {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body("<?xml version=\"1.0\" encoding=\"UTF-8\"?><Response/>");
    }
}
