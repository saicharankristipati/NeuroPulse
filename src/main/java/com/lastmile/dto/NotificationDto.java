package com.lastmile.dto;

import com.lastmile.domain.Notification;

import java.time.Instant;

public record NotificationDto(
        Long id,
        Long patientId,
        String patientName,
        String title,
        String message,
        String level,
        String notificationType,
        Integer tier,
        boolean read,
        Instant createdAt,
        Instant acknowledgedAt
) {
    public static NotificationDto from(Notification n) {
        return new NotificationDto(
                n.getId(),
                n.getPatient() != null ? n.getPatient().getId() : null,
                n.getPatient() != null ? n.getPatient().getName() : null,
                n.getTitle(),
                n.getMessage(),
                n.getLevel(),
                n.getNotificationType(),
                n.getTier(),
                n.isRead(),
                n.getCreatedAt(),
                n.getAcknowledgedAt()
        );
    }
}
