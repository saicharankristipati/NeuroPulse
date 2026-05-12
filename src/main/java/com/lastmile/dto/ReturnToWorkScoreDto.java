package com.lastmile.dto;

import java.time.LocalDate;

public record ReturnToWorkScoreDto(
        Integer physicalScore,
        Integer cognitiveScore,
        Integer emotionalScore,
        Integer independenceScore,
        Integer communicationScore,
        Integer medicationScore,
        Integer overallScore,
        String recommendation,
        String rationale,
        LocalDate predictedFullyReadyDate
) {
}
