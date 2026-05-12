package com.lastmile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "check_ins")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CheckIn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "pain_score")
    private Integer painScore;

    @Enumerated(EnumType.STRING)
    @Column(length = 8)
    private Mood mood;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 8)
    private RiskLevel riskLevel;

    @Column(name = "emergency_flag", nullable = false)
    private boolean emergencyFlag;

    // Comma-separated list of detected keywords (e.g. "seizure,worst headache")
    @Column(length = 512)
    private String flags;

    @Column(name = "raw_message", columnDefinition = "TEXT")
    private String rawMessage;

    @Column(name = "ai_reply", columnDefinition = "TEXT")
    private String aiReply;

    @Column(name = "caregiver_tip", columnDefinition = "TEXT")
    private String caregiverTip;

    @Column(name = "acknowledged", nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    private boolean acknowledged = false;

    @jakarta.persistence.PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
