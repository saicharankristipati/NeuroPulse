package com.lastmile.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

@RestController
@RequestMapping("/api/audio")
public class AudioController {

    private static final Logger log = LoggerFactory.getLogger(AudioController.class);

    @Value("${twilio.account.sid}")
    private String twilioSid;

    @Value("${twilio.auth.token}")
    private String twilioToken;

    @GetMapping("/proxy")
    public ResponseEntity<byte[]> proxyAudio(@RequestParam String url) {
        if (url == null || url.isBlank()) {
            log.warn("Audio proxy called with blank url");
            return ResponseEntity.badRequest().build();
        }

        try {
            log.info("Proxying audio from Twilio: {}", url);

            HttpHeaders headers = new HttpHeaders();
            headers.setBasicAuth(twilioSid, twilioToken);

            HttpEntity<Void> entity = new HttpEntity<>(headers);

            RestTemplate restTemplate = new RestTemplate();
            ResponseEntity<byte[]> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    entity,
                    byte[].class
            );

            byte[] audioData = response.getBody();

            if (audioData == null || audioData.length == 0) {
                log.warn("Failed to download audio from Twilio url: {}", url);
                return ResponseEntity.notFound().build();
            }

            String contentType = "audio/ogg";
            if (response.getHeaders().getContentType() != null) {
                contentType = response.getHeaders().getContentType().toString();
            }

            log.info("Audio proxy successful, {} bytes, type: {}", audioData.length, contentType);

            return ResponseEntity.ok()
                    .header("Content-Type", contentType)
                    .header("Accept-Ranges", "bytes")
                    .header("Cache-Control", "max-age=3600")
                    .body(audioData);
        } catch (Exception e) {
            log.error("Audio proxy failed for url {}: {}", url, e.getMessage(), e);
            return ResponseEntity.status(500).build();
        }
    }
}
