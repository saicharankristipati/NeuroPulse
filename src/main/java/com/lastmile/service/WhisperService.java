package com.lastmile.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

@Service
public class WhisperService {

    private static final Logger log = LoggerFactory.getLogger(WhisperService.class);

    private static final String GROQ_WHISPER_URL =
            "https://api.groq.com/openai/v1/audio/transcriptions";

    private final ObjectMapper objectMapper;
    private final String groqApiKey;
    private final String twilioSid;
    private final String twilioToken;

    public WhisperService(ObjectMapper objectMapper,
                          @Value("${groq.api.key:}") String groqApiKey,
                          @Value("${twilio.account.sid}") String twilioSid,
                          @Value("${twilio.auth.token}") String twilioToken) {
        this.objectMapper = objectMapper;
        this.groqApiKey = groqApiKey;
        this.twilioSid = twilioSid;
        this.twilioToken = twilioToken;
    }

    public TranscriptionResult transcribe(String mediaUrl) {
        if (groqApiKey == null || groqApiKey.isBlank()) {
            log.warn("groq.api.key not set, skipping transcription");
            return null;
        }

        if (mediaUrl == null || mediaUrl.isBlank()) {
            log.warn("mediaUrl is blank, cannot transcribe");
            return null;
        }

        try {
            byte[] audioData = downloadAudioFromTwilio(mediaUrl);
            if (audioData == null || audioData.length == 0) {
                log.warn("Failed to download audio from: {}", mediaUrl);
                return null;
            }
            log.info("Downloaded {} bytes of audio from Twilio", audioData.length);

            return transcribeWithGroq(audioData);
        } catch (org.springframework.web.client.HttpClientErrorException e) {
            log.warn("Transcription HTTP error for {}: {} — body: {}",
                    mediaUrl, e.getStatusCode(), e.getResponseBodyAsString());
            return null;
        } catch (Exception e) {
            log.warn("Transcription failed for {}: {}", mediaUrl, e.getMessage());
            return null;
        }
    }

    private byte[] downloadAudioFromTwilio(String mediaUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        RestTemplate restTemplate = new RestTemplate(factory);

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(twilioSid, twilioToken);

        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<byte[]> response = restTemplate.exchange(
                mediaUrl, HttpMethod.GET, entity, byte[].class);

        return response.getBody();
    }

    private TranscriptionResult transcribeWithGroq(byte[] audioData) throws Exception {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(30000);
        RestTemplate restTemplate = new RestTemplate(factory);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(groqApiKey);

        ByteArrayResource fileResource = new ByteArrayResource(audioData) {
            @Override
            public String getFilename() {
                return "audio.ogg";
            }

            @Override
            public long contentLength() {
                return audioData.length;
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", fileResource);
        body.add("model", "whisper-large-v3-turbo");
        body.add("response_format", "verbose_json");

        HttpEntity<MultiValueMap<String, Object>> requestEntity =
                new HttpEntity<>(body, headers);

        ResponseEntity<String> response = restTemplate.exchange(
                GROQ_WHISPER_URL, HttpMethod.POST, requestEntity, String.class);

        String rawResponse = response.getBody();

        if (rawResponse == null || rawResponse.isBlank()) {
            log.warn("Groq Whisper returned empty response");
            return null;
        }

        JsonNode root = objectMapper.readTree(rawResponse);
        String text = root.path("text").asText(null);
        String language = root.path("language").asText("en");

        if (text == null || text.isBlank()) {
            log.warn("Groq Whisper returned empty text");
            return null;
        }

        log.info("Whisper transcription: lang={}, text='{}'",
                language, text.substring(0, Math.min(50, text.length())));
        return new TranscriptionResult(text, language);
    }

    public static class TranscriptionResult {
        public final String text;
        public final String language;

        public TranscriptionResult(String text, String language) {
            this.text = text;
            this.language = language;
        }
    }
}
