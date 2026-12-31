package tn.esprit.learnhub.assessment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/** Diplôme : un seul par étudiant et par quiz, signé pour détecter toute modification. */
@Entity
@Table(name = "certificate", uniqueConstraints = {
        @UniqueConstraint(name = "uk_certificate_code", columnNames = "code"),
        @UniqueConstraint(name = "uk_certificate_student_quiz", columnNames = {"student_id", "quiz_id"})})
public class Certificate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30, updatable = false)
    private String code;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", unique = true)
    private Attempt attempt;

    @Column(name = "student_id", nullable = false, length = 64)
    private String studentId;

    @Column(nullable = false)
    private String studentName;

    @Column(name = "quiz_id", nullable = false)
    private Long quizId;

    @Column(nullable = false)
    private Long courseId;

    @Column(nullable = false, length = 150)
    private String quizTitle;

    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    private Instant issuedAt;

    /** HMAC-SHA256 des champs ci-dessus. */
    @Column(nullable = false, length = 64)
    private String signature;

    protected Certificate() { }

    public Certificate(String code, Attempt attempt, Instant issuedAt) {
        this.code = code;
        this.attempt = attempt;
        this.studentId = attempt.getStudentId();
        this.studentName = attempt.getStudentName();
        this.quizId = attempt.getQuiz().getId();
        this.courseId = attempt.getQuiz().getCourseId();
        this.quizTitle = attempt.getQuiz().getTitle();
        this.score = attempt.getScore();
        this.issuedAt = issuedAt;
    }

    /** Texte signé : si un seul champ change en base, la signature ne correspond plus. */
    public String signedContent() {
        return String.join("|", code, studentId, studentName, String.valueOf(quizId), String.valueOf(courseId),
                quizTitle, String.valueOf(score), String.valueOf(issuedAt.getEpochSecond()));
    }

    public void sign(String signature) {
        this.signature = signature;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getStudentId() { return studentId; }
    public String getStudentName() { return studentName; }
    public Long getQuizId() { return quizId; }
    public Long getCourseId() { return courseId; }
    public String getQuizTitle() { return quizTitle; }
    public int getScore() { return score; }
    public Instant getIssuedAt() { return issuedAt; }
    public String getSignature() { return signature; }
}
