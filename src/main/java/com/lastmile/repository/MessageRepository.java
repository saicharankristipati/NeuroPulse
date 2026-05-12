package com.lastmile.repository;

import com.lastmile.domain.Direction;
import com.lastmile.domain.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    List<Message> findByPatientIdAndCreatedAtAfterOrderByCreatedAtDesc(
            Long patientId, Instant createdAt);

    Optional<Message> findTopByPatientIdAndDirectionOrderByCreatedAtDesc(
            Long patientId, Direction direction);

    @Modifying
    @Transactional
    long deleteByPatientId(Long patientId);
}
