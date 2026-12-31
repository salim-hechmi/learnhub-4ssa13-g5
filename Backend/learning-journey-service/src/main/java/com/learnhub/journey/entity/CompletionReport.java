package com.learnhub.journey.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** Bilan de fin de parcours, calculé en arrière-plan (RabbitMQ) quand un cours atteint 100 %. */
@Entity
@Getter
@Setter
@Table(name = "completion_report")
public class CompletionReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "enrollment_id", unique = true)
    private Enrollment enrollment;

    private LocalDateTime completedAt;
    private int lessonsCompleted;
    private int durationDays;
    private int activeDays;
    private double lessonsPerActiveDay;
    /** null si course-service était indisponible pendant le calcul. */
    private Integer totalStudyMinutes;
    private String mention;
    private LocalDateTime generatedAt = LocalDateTime.now();
}
