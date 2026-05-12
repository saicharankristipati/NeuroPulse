package com.lastmile.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.lastmile.domain.Mood;
import com.lastmile.domain.RiskLevel;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GeminiAnalysis(
        String reply,
        Integer painScore,
        Mood mood,
        RiskLevel riskLevel,
        Boolean emergencyFlag,
        List<String> flags,
        @JsonProperty("caregiver_tip")
        @JsonAlias("caregiverTip")
        String caregiverTip,
        @JsonAlias({"detected_language", "detectedLanguage"})
        String detectedLanguage
) {
    public static GeminiAnalysis fallback(String reply) {
        return new GeminiAnalysis(
                reply,
                null,
                null,
                RiskLevel.LOW,
                false,
                List.of(),
                null,
                "en"
        );
    }
}
