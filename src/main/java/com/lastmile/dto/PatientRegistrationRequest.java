package com.lastmile.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;

public record PatientRegistrationRequest(
        @NotBlank(message = "name is required") String name,
        @NotBlank(message = "phoneNumber is required") String phoneNumber,
        String caregiverPhone,
        LocalDate dischargeDate
) {}
