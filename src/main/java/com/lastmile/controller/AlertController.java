package com.lastmile.controller;

import com.lastmile.domain.CheckIn;
import com.lastmile.domain.RiskLevel;
import com.lastmile.dto.CheckInDto;
import com.lastmile.repository.CheckInRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final CheckInRepository checkInRepository;

    public AlertController(CheckInRepository checkInRepository) {
        this.checkInRepository = checkInRepository;
    }

    @GetMapping
    public List<AlertDto> alerts() {
        Instant cutoff = Instant.now().minusSeconds(24 * 60 * 60);
        List<CheckIn> alerts = checkInRepository.findActiveAlerts(cutoff);

        // Filter: remove alerts where patient sent 2+ LOW risk messages after
        alerts = alerts.stream().filter(alert -> {
            long lowCountAfter = checkInRepository
                    .countByPatientIdAndRiskLevelAndCreatedAtAfter(
                            alert.getPatient().getId(),
                            RiskLevel.LOW,
                            alert.getCreatedAt());
            return lowCountAfter < 2;
        }).collect(Collectors.toList());

        // Group by patient, keep only highest severity (or latest if same severity)
        Map<Long, CheckIn> latestPerPatient = new LinkedHashMap<>();
        for (CheckIn alert : alerts) {
            Long patientId = alert.getPatient().getId();
            CheckIn existing = latestPerPatient.get(patientId);

            if (existing == null) {
                latestPerPatient.put(patientId, alert);
            } else {
                int existingPriority = riskPriority(existing.getRiskLevel());
                int newPriority = riskPriority(alert.getRiskLevel());

                if (newPriority > existingPriority) {
                    latestPerPatient.put(patientId, alert);
                }
            }
        }

        return latestPerPatient.values().stream()
                .map(c -> new AlertDto(
                        c.getId(),
                        c.getPatient().getId(),
                        c.getPatient().getName(),
                        c.getPatient().getPhoneNumber(),
                        CheckInDto.from(c)))
                .toList();
    }

    private int riskPriority(RiskLevel level) {
        if (level == null) return 0;
        return switch (level) {
            case HIGH -> 3;
            case MEDIUM -> 2;
            case LOW -> 1;
        };
    }

    @PostMapping("/{checkInId}/acknowledge")
    public ResponseEntity<?> acknowledgeAlert(@PathVariable Long checkInId) {
        CheckIn checkIn = checkInRepository.findById(checkInId)
                .orElseThrow(() -> new RuntimeException("CheckIn not found"));
        checkIn.setAcknowledged(true);
        checkInRepository.save(checkIn);
        return ResponseEntity.ok(Map.of(
                "status", "acknowledged",
                "checkInId", checkInId
        ));
    }

    public record AlertDto(
            Long checkInId,
            Long patientId,
            String patientName,
            String phoneNumber,
            CheckInDto checkIn
    ) {}
}
