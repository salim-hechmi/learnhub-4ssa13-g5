package com.learnhub.course.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Journal d'idempotence : RabbitMQ garantit une livraison "au moins une fois", un message peut donc arriver
 * deux fois. On mémorise chaque événement traité (clé unique) pour ne jamais compter une vente deux fois.
 */
@Entity
@Table(name = "processed_event", uniqueConstraints = @UniqueConstraint(columnNames = "event_key"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcessedEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_key", nullable = false, length = 120)
    private String eventKey;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @PrePersist
    void onCreate() {
        this.processedAt = LocalDateTime.now();
    }
}
