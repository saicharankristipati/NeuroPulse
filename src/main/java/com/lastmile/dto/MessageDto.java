package com.lastmile.dto;

import com.lastmile.domain.Direction;
import com.lastmile.domain.Message;

import java.time.Instant;

public record MessageDto(
        Long id,
        Direction direction,
        String body,
        String twilioSid,
        String mediaUrl,
        String mediaType,
        boolean voiceNote,
        String originalText,
        String detectedLanguage,
        Instant createdAt
) {
    public static MessageDto from(Message m) {
        return new MessageDto(
                m.getId(),
                m.getDirection(),
                m.getBody(),
                m.getTwilioSid(),
                m.getMediaUrl(),
                m.getMediaType(),
                m.isVoiceNote(),
                m.getOriginalText(),
                m.getDetectedLanguage(),
                m.getCreatedAt()
        );
    }
}
