package tn.esprit.learnhub.assessment.dto;

import java.time.Instant;
import tn.esprit.learnhub.assessment.domain.Certificate;

public record CertificateResponse(Long id, String code, String studentId, String studentName, Long quizId, Long courseId,
                                  String quizTitle, int score, Instant issuedAt) {

    public static CertificateResponse of(Certificate c) {
        return new CertificateResponse(c.getId(), c.getCode(), c.getStudentId(), c.getStudentName(), c.getQuizId(),
                c.getCourseId(), c.getQuizTitle(), c.getScore(), c.getIssuedAt());
    }
}
