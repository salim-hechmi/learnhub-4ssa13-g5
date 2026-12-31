package tn.esprit.learnhub.assessment.dto;

import java.time.Instant;
import java.util.UUID;
import tn.esprit.learnhub.assessment.domain.Certificate;

/** Contrat de l'événement publié vers Community. eventId permet au consommateur d'ignorer les doublons. */
public record CertificateIssuedEvent(String eventId, String eventType, Instant occurredAt, String studentId, String studentName,
                                     Long courseId, Long quizId, String quizTitle, Long certificateId, String certificateCode,
                                     int score) {

    public static final String TYPE = "CertificateIssued";

    public static CertificateIssuedEvent of(Certificate c) {
        return new CertificateIssuedEvent(UUID.randomUUID().toString(), TYPE, Instant.now(), c.getStudentId(), c.getStudentName(),
                c.getCourseId(), c.getQuizId(), c.getQuizTitle(), c.getId(), c.getCode(), c.getScore());
    }
}
