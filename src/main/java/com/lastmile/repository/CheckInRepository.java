package com.lastmile.repository;

import com.lastmile.domain.CheckIn;
import com.lastmile.domain.RiskLevel;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface CheckInRepository extends JpaRepository<CheckIn, Long> {

    List<CheckIn> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    Optional<CheckIn> findTopByPatientIdOrderByCreatedAtDesc(Long patientId);

    @Query("SELECT c FROM CheckIn c WHERE c.patient.id = :patientId ORDER BY c.createdAt DESC")
    List<CheckIn> findRecentByPatient(@Param("patientId") Long patientId, Pageable pageable);

    @Query("SELECT c FROM CheckIn c JOIN FETCH c.patient "
            + "WHERE (c.riskLevel = 'HIGH' OR c.riskLevel = 'MEDIUM') "
            + "AND c.acknowledged = false "
            + "AND c.createdAt > :cutoff "
            + "ORDER BY c.createdAt DESC")
    List<CheckIn> findActiveAlerts(@Param("cutoff") java.time.Instant cutoff);

    long countByPatientIdAndRiskLevelAndCreatedAtAfter(
            Long patientId,
            RiskLevel riskLevel,
            java.time.Instant createdAt);

    @Modifying
    @Transactional
    long deleteByPatientId(Long patientId);
}
