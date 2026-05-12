package com.lastmile.repository;

import com.lastmile.domain.Activity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ActivityRepository extends JpaRepository<Activity, Long> {

    Optional<Activity> findByPatientIdAndDataDate(Long patientId, LocalDate date);

    List<Activity> findByPatientIdOrderByDataDateDesc(Long patientId);

    List<Activity> findByPatientIdAndDataDateBetweenOrderByDataDateAsc(
            Long patientId, LocalDate startDate, LocalDate endDate);
}
