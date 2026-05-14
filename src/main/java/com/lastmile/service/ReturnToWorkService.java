package com.lastmile.service;

import com.lastmile.domain.CheckIn;
import com.lastmile.domain.Mood;
import com.lastmile.domain.RiskLevel;
import com.lastmile.dto.ReturnToWorkScoreDto;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class ReturnToWorkService {

    public ReturnToWorkScoreDto calculateScore(List<CheckIn> checkIns) {
        if (checkIns == null || checkIns.isEmpty()) {
            return empty();
        }

        List<CheckIn> recent = checkIns.stream().limit(7).toList();

        int physical = calculatePhysicalScore(recent);
        int cognitive = calculateCognitiveScore(recent);
        int emotional = calculateEmotionalScore(recent);
        int independence = calculateIndependenceScore(recent);
        int communication = calculateCommunicationScore(recent);
        int medication = calculateMedicationScore(recent);

        // Average of six 0-10 scores → 0-10, then ×10 → 0-100
        int sum = physical + cognitive + emotional + independence + communication + medication;
        int overall = Math.round(sum * 100f / 60f);

        String recommendation;
        StringBuilder rationale = new StringBuilder();
        if (overall >= 80) {
            recommendation = "IMMEDIATE";
            rationale.append("Patient is ready for immediate return to work. All metrics are strong.");
        } else if (overall >= 60) {
            recommendation = "MODIFIED";
            rationale.append("Patient can return part-time or with modifications. Focus on weak areas:");
            if (cognitive < 6) rationale.append("\n- Avoid cognitively demanding tasks");
            if (physical < 6) rationale.append("\n- Avoid heavy physical work");
            if (emotional < 6) rationale.append("\n- Provide emotional support / lighter workload");
            if (communication < 6) rationale.append("\n- Limit speech-heavy tasks");
            if (independence < 6) rationale.append("\n- Plan for caregiver support during work hours");
            if (medication < 6) rationale.append("\n- Set medication reminders during the workday");
        } else {
            recommendation = "NOT_READY";
            rationale.append("Patient needs more recovery time. Continue with current treatment plan.");
        }

        // Rough projection: each 10 points off 100 ≈ 1 day to full readiness, capped at 30
        int daysUntilReady = Math.max(0, Math.min(30, (100 - overall) / 5));

        return new ReturnToWorkScoreDto(
                physical, cognitive, emotional, independence, communication, medication,
                overall, recommendation, rationale.toString(),
                LocalDate.now().plusDays(daysUntilReady)
        );
    }

    private int calculatePhysicalScore(List<CheckIn> recent) {
        int score = 10;
        for (CheckIn c : recent) {
            if (c.getPainScore() != null) {
                if (c.getPainScore() >= 8) score -= 4;
                else if (c.getPainScore() >= 6) score -= 2;
                else if (c.getPainScore() >= 4) score -= 1;
            }
            String flags = c.getFlags() != null ? c.getFlags().toLowerCase() : "";
            String raw = c.getRawMessage() != null ? c.getRawMessage().toLowerCase() : "";
            if (flags.contains("fall") || raw.contains("fell") || raw.contains("fall") || raw.contains("fallen")) {
                score -= 5;
            }
            if (flags.contains("headache") || raw.contains("head hurts") || raw.contains("headache") || raw.contains("head pain")) {
                score -= 3;
            }
            if (RiskLevel.HIGH == c.getRiskLevel()) {
                score -= 2;
            }
        }
        return clamp(score);
    }

    private int calculateCognitiveScore(List<CheckIn> recent) {
        int score = 10;
        if (recent.size() >= 2) {
            String oldMsg = recent.get(recent.size() - 1).getRawMessage();
            String newMsg = recent.get(0).getRawMessage();
            int oldLen = oldMsg == null ? 0 : oldMsg.length();
            int newLen = newMsg == null ? 0 : newMsg.length();
            if (oldLen > 0 && newLen < oldLen * 0.5) {
                score -= 4;
            }
        }
        for (CheckIn c : recent) {
            if (c.getFlags() == null) continue;
            String f = c.getFlags().toLowerCase();
            if (f.contains("cognitive_decline") || f.contains("confusion")) {
                score -= 3;
            }
        }
        return clamp(score);
    }

    private int calculateEmotionalScore(List<CheckIn> recent) {
        int score = 10;
        long poorMoods = recent.stream().filter(c -> c.getMood() == Mood.POOR).count();
        score -= (int) (poorMoods * 2);
        return clamp(score);
    }

    private int calculateIndependenceScore(List<CheckIn> recent) {
        int score = 10;
        long missedMeds = recent.stream()
                .filter(c -> c.getFlags() != null && c.getFlags().toLowerCase().contains("missed_meds"))
                .count();
        score -= (int) (missedMeds * 2);
        return clamp(score);
    }

    private int calculateCommunicationScore(List<CheckIn> recent) {
        int score = 10;
        for (CheckIn c : recent) {
            if (c.getFlags() != null && c.getFlags().toLowerCase().contains("slurred")) {
                score -= 5;
            }
        }
        return clamp(score);
    }

    private int calculateMedicationScore(List<CheckIn> recent) {
        long missedMeds = recent.stream()
                .filter(c -> c.getFlags() != null && c.getFlags().toLowerCase().contains("missed_meds"))
                .count();
        if (missedMeds == 0) return 10;
        if (missedMeds == 1) return 8;
        if (missedMeds == 2) return 5;
        return 0;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(10, v));
    }

    private ReturnToWorkScoreDto empty() {
        return new ReturnToWorkScoreDto(
                0, 0, 0, 0, 0, 0, 0,
                "NOT_READY",
                "Insufficient data for assessment.",
                LocalDate.now().plusDays(14)
        );
    }
}
