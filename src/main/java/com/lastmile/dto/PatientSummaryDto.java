package com.lastmile.dto;

import com.lastmile.domain.Patient;

import java.time.Instant;
import java.time.LocalDate;

public record PatientSummaryDto(
        Long id,
        String name,
        String phoneNumber,
        String caregiverPhone,
        LocalDate dischargeDate,
        Instant createdAt,
        CheckInDto latestCheckIn
) {
    public static PatientSummaryDto from(Patient p, CheckInDto latest) {
        return new PatientSummaryDto(
                p.getId(),
                p.getName(),
                p.getPhoneNumber(),
                p.getCaregiverPhone(),
                p.getDischargeDate(),
                p.getCreatedAt(),
                latest
        );
    }
}
