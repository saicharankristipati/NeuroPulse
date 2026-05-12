package com.lastmile.repository;

import com.lastmile.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    List<Notification> findByReadFalseOrderByCreatedAtDesc();

    List<Notification> findAllByOrderByCreatedAtDesc();

    long countByReadFalse();

    long countByPatientIdAndNotificationTypeAndTierAndCreatedAtAfter(
            Long patientId,
            String notificationType,
            Integer tier,
            Instant createdAt);

    @Modifying
    @Transactional
    long deleteByPatientId(Long patientId);
}
