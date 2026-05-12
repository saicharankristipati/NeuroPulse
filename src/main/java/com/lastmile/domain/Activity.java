package com.lastmile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "activities",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_activity_patient_date",
                columnNames = {"patient_id", "data_date"}),
        indexes = @Index(name = "idx_activity_patient_date", columnList = "patient_id,data_date")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Activity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(name = "steps")
    private Integer steps;

    @Column(name = "heart_rate")
    private Integer heartRate;

    @Column(name = "distance_km")
    private Double distanceKm;

    @Column(name = "active_minutes")
    private Integer activeMinutes;

    @Column(name = "calories_burned")
    private Integer caloriesBurned;

    @Column(name = "google_fit_sync_token", length = 500)
    private String googleFitSyncToken;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Column(name = "data_date", nullable = false)
    private LocalDate dataDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @jakarta.persistence.PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
