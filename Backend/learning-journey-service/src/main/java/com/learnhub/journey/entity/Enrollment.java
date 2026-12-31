package com.learnhub.journey.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@Table(name = "enrollment",
       uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "course_id"}))
public class Enrollment {

    /** Motif posé quand le marketplace rembourse la commande qui donnait accès au cours. */
    public static final String REFUNDED = "ORDER_REFUNDED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;       // pas de clé étrangère : l'étudiant vit dans un autre service

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    private int totalLessons;
    private int progressPercent;

    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;

    private LocalDateTime enrolledAt = LocalDateTime.now();
    private String studentName;
    private String courseTitle;
    private LocalDateTime lastAccessAt = LocalDateTime.now();

    /** Commande du marketplace qui a ouvert l'accès (null : cours gratuit ou inscription manuelle). */
    private Long orderId;

    /** null = accès normal ; {@link #REFUNDED} = accès retiré (la progression est conservée). */
    private String suspensionReason;

    private LocalDateTime completedAt;

    @OneToMany(mappedBy = "enrollment", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LessonProgress> lessons = new ArrayList<>();

    public enum Status { ACTIVE, COMPLETED, PAUSED }

    public boolean isAccessRevoked() {
        return suspensionReason != null;
    }
}
