package tn.esprit.learnhub.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tn.esprit.learnhub.marketplace.enums.WaitlistStatus;

import java.time.LocalDateTime;

/**
 * Liste d'attente (précommande) d'un étudiant sur un cours encore en DRAFT dans course-service.
 * Quand course-service publie l'événement RabbitMQ course.published, le Marketplace convertit
 * automatiquement chaque entrée WAITING en commande PENDING au prix réel du cours publié.
 */
@Entity
@Table(name = "waitlist_entries",
        uniqueConstraints = @UniqueConstraint(name = "uk_waitlist_student_course", columnNames = {"student_id", "course_id"}),
        indexes = @Index(name = "idx_waitlist_course_status", columnList = "course_id,status"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WaitlistEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false, length = 64)
    private String studentId;

    /** Réf. logique vers course-service. */
    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "course_title")
    private String courseTitle;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private WaitlistStatus status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    /** Commande créée automatiquement à la publication du cours. */
    @Column(name = "order_id")
    private Long orderId;

    /** Explication lisible du traitement (conversion, annulation...). */
    @Column(name = "note")
    private String note;
}
