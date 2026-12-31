package tn.esprit.learnhub.assessment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** Événement en attente d'envoi, enregistré dans la même transaction que le certificat. */
@Entity
@Table(name = "outbox_event", indexes = @Index(name = "idx_outbox_pending", columnList = "published_at, created_at"))
public class OutboxEvent {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 60)
    private String type;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(length = 64)
    private String correlationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(length = 500)
    private String lastError;

    protected OutboxEvent() { }

    public OutboxEvent(String id, String type, String payload, String correlationId, Instant createdAt) {
        this.id = id;
        this.type = type;
        this.payload = payload;
        this.correlationId = correlationId;
        this.createdAt = createdAt;
    }

    public void markPublished() {
        this.publishedAt = Instant.now();
        this.lastError = null;
    }

    public void markFailed(String error) {
        this.lastError = error == null ? "inconnue" : error.substring(0, Math.min(error.length(), 500));
    }

    public String getId() { return id; }
    public String getType() { return type; }
    public String getPayload() { return payload; }
    public String getCorrelationId() { return correlationId; }
    public Instant getPublishedAt() { return publishedAt; }
    public String getLastError() { return lastError; }
}
