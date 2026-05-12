package com.lastmile.dto;

import com.lastmile.domain.CheckIn;
import com.lastmile.domain.Mood;
import com.lastmile.domain.RiskLevel;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

public record CheckInDto(
        Long id,
        Instant createdAt,
        Integer painScore,
        Mood mood,
        RiskLevel riskLevel,
        boolean emergencyFlag,
        List<String> flags,
        String caregiverTip,
        String rawMessage,
        String aiReply
) {
    public static CheckInDto from(CheckIn c) {
        List<String> flagList = (c.getFlags() == null || c.getFlags().isBlank())
                ? List.of()
                : Arrays.stream(c.getFlags().split(",")).map(String::trim).toList();
        return new CheckInDto(
                c.getId(),
                c.getCreatedAt(),
                c.getPainScore(),
                c.getMood(),
                c.getRiskLevel(),
                c.isEmergencyFlag(),
                flagList,
                c.getCaregiverTip(),
                c.getRawMessage(),
                c.getAiReply()
        );
    }
}
