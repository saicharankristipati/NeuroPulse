package com.lastmile.repository;

import com.lastmile.domain.GoogleFitToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GoogleFitTokenRepository extends JpaRepository<GoogleFitToken, Long> {
    Optional<GoogleFitToken> findByPatientId(Long patientId);
    List<GoogleFitToken> findAll();
}
