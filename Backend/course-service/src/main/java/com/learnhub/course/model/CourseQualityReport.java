package com.learnhub.course.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Rapport d'audit qualité du contenu d'un cours (généré en asynchrone à la publication). */
@Entity
@Table(name = "course_quality_report")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseQualityReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "course_id", nullable = false, unique = true)
    private Integer courseId;

    @Column(name = "score", nullable = false)
    private int score;

    @Column(name = "grade", length = 1)
    private String grade;

    @Column(name = "chapters_count")
    private int chaptersCount;

    @Column(name = "lessons_count")
    private int lessonsCount;

    @Column(name = "total_duration_min")
    private int totalDurationMin;

    @Column(name = "free_preview_count")
    private int freePreviewCount;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "course_quality_issue", joinColumns = @JoinColumn(name = "report_id"))
    @Column(name = "issue", length = 300)
    @Builder.Default
    private List<String> issues = new ArrayList<>();

    @Column(name = "generated_at")
    private LocalDateTime generatedAt;
}
